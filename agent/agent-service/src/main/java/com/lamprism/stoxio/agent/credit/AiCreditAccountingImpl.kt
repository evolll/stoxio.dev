package com.lamprism.stoxio.agent.credit

import com.lamprism.stoxio.agent.credit.order.AiCreditOrder
import com.lamprism.stoxio.agent.credit.order.AiCreditOrderCreator
import com.lamprism.stoxio.agent.credit.order.AiCreditOrderStatus
import com.lamprism.stoxio.agent.credit.order.AiCreditPaymentSettler
import com.lamprism.stoxio.agent.credit.order.AiCreditRefundSettler
import com.lamprism.stoxio.agent.credit.persistence.AiCreditAccountCreator
import com.lamprism.stoxio.agent.credit.persistence.AiCreditAccountEntity
import com.lamprism.stoxio.agent.credit.persistence.AiCreditAccountRepository
import com.lamprism.stoxio.agent.credit.persistence.AiCreditLedgerEntity
import com.lamprism.stoxio.agent.credit.persistence.AiCreditLedgerRepository
import com.lamprism.stoxio.agent.credit.persistence.AiCreditOrderEntity
import com.lamprism.stoxio.agent.credit.persistence.AiCreditOrderRepository
import com.lamprism.stoxio.agent.credit.persistence.AiCreditReservationEntity
import com.lamprism.stoxio.agent.credit.persistence.AiCreditReservationRepository
import com.lamprism.stoxio.agent.credit.persistence.AiCreditReservationState
import com.lamprism.stoxio.agent.credit.strategy.AiCreditOfferQuote
import com.lamprism.stoxio.agent.credit.strategy.AiCreditOfferType
import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.id.IdentifierGenerator
import java.math.RoundingMode
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.time.Instant
import java.util.Base64
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Owns the local AI credit balance, reservation, and immutable ledger transitions.
 *
 * Provider network calls never pass through this class while a transaction is open. Each method
 * performs only short database work and uses the account row as the single per-user lock.
 *
 * @author RollW
 */
@Service
class AiCreditAccountingImpl(
    private val accountRepository: AiCreditAccountRepository,
    private val accountCreator: AiCreditAccountCreator,
    private val reservationRepository: AiCreditReservationRepository,
    private val ledgerRepository: AiCreditLedgerRepository,
    private val orderRepository: AiCreditOrderRepository,
    private val policyManager: AiCreditPolicyManager,
    private val identifierGenerator: IdentifierGenerator,
    private val clock: Clock,
) : AiCreditRequestAccounting,
    AiCreditProvider,
    AiCreditGrantor,
    AiCreditOrderCreator,
    AiCreditPaymentSettler,
    AiCreditRefundSettler,
    AiCreditReservationRecovery {

    private val logger = LoggerFactory.getLogger(AiCreditAccountingImpl::class.java)

    override fun policy(): AiCreditPolicy = policyManager.policy()

    override fun balance(userId: Long): AiCreditBalance =
        accountRepository.findByUserId(userId)?.toBalance() ?: AiCreditBalance(0L, 0L, 0L)

    override fun ledger(userId: Long, cursor: String?, limit: Int): AiCreditLedgerPage {
        val pageSize = limit.coerceIn(MIN_PAGE_SIZE, MAX_PAGE_SIZE)
        val position = decodeCursor(cursor)
        val rows = ledgerRepository.listForUser(
            userId = userId,
            beforeCreatedAt = position?.createdAt,
            beforeId = position?.id,
            limit = pageSize + 1,
        )
        val hasMore = rows.size > pageSize
        val visibleRows = if (hasMore) rows.take(pageSize) else rows
        val nextCursor = if (hasMore) {
            visibleRows.lastOrNull()?.let { row ->
                encodeCursor(row.createdAt, row.id ?: error("AI credit ledger row has no ID."))
            }
        } else {
            null
        }
        return AiCreditLedgerPage(
            entries = visibleRows.map { it.toEntry() },
            nextCursor = nextCursor,
        )
    }

    @Transactional
    override fun grant(
        userId: Long,
        amountMicros: Long,
        reason: String,
        operatorUserId: Long,
    ): AiCreditBalance {
        require(userId > 0) { "User ID must be positive." }
        require(operatorUserId > 0) { "Operator user ID must be positive." }
        require(amountMicros > 0) { "Granted AI credit must be positive." }
        val description = reason.trim()
        require(description.isNotBlank()) { "A reason is required for an AI credit grant." }
        require(description.length <= MAX_DESCRIPTION_LENGTH) { "AI credit grant reason is too long." }
        check(policyManager.policy().manualGrantEnabled) { "Manual AI credit grants are disabled." }

        val account = requireLockedAccount(userId)
        account.availableMicros = Math.addExact(account.availableMicros, amountMicros)
        validateBalance(account)
        appendLedger(
            userId = userId,
            type = AiCreditLedgerEntryType.MANUAL_GRANT,
            amountMicros = amountMicros,
            operationReference = "manual-grant:${identifierGenerator.nextId()}",
            description = description,
        )
        return account.toBalance()
    }

    @Transactional
    override fun create(userId: Long, quote: AiCreditOfferQuote): AiCreditOrder {
        require(userId > 0) { "User ID must be positive." }
        check(policyManager.policy().purchaseEnabled) { "AI credit purchases are disabled." }
        validateQuote(quote)
        val price = quote.price
        val order = AiCreditOrderEntity().apply {
            resourceId = identifierGenerator.nextId()
            this.userId = userId
            offerResourceId = quote.offerResourceId
            offerType = quote.offerType
            priceAmount = price.amount.setScale(MAX_MONETARY_SCALE, RoundingMode.UNNECESSARY)
            priceCurrency = price.currency
            grantedMicros = quote.totalCreditsMicros
            refundableMicros = quote.refundableCreditsMicros
        }
        return orderRepository.saveAndFlush(order).toOrder()
    }

    @Transactional
    override fun settleVerifiedPayment(
        orderResourceId: String,
        paymentReference: String,
        paidAmount: Money,
    ): AiCreditOrder {
        val orderId = requireOrderResourceId(orderResourceId)
        val reference = requirePaymentReference(paymentReference)
        validatePaymentAmount(paidAmount)
        val existingPayment = orderRepository.findByPaymentReference(reference)
        if (existingPayment != null) {
            return verifiedPaymentOrder(existingPayment, orderId, reference, paidAmount)
        }
        val currentOrder = orderRepository.findByResourceId(orderId)
            ?: throw NoSuchElementException("AI credit order '$orderId' does not exist.")
        val account = requireLockedAccount(currentOrder.userId)
        val order = orderRepository.findByResourceIdForUpdate(orderId)
            ?: throw NoSuchElementException("AI credit order '$orderId' does not exist.")
        if (order.status != AiCreditOrderStatus.PENDING_PAYMENT) {
            return verifiedPaymentOrder(order, orderId, reference, paidAmount)
        }
        val duplicatePayment = orderRepository.findByPaymentReference(reference)
        if (duplicatePayment != null) {
            return verifiedPaymentOrder(duplicatePayment, orderId, reference, paidAmount)
        }
        requirePaymentAmountMatches(order, paidAmount)

        account.availableMicros = Math.addExact(account.availableMicros, order.grantedMicros)
        account.refundableAvailableMicros = Math.addExact(
            account.refundableAvailableMicros,
            order.refundableMicros,
        )
        validateBalance(account)
        order.status = AiCreditOrderStatus.PAID
        order.paymentReference = reference
        order.paidAt = now()
        appendLedger(
            userId = order.userId,
            type = AiCreditLedgerEntryType.PURCHASE_GRANT,
            amountMicros = order.grantedMicros,
            operationReference = "purchase:$orderId",
            description = "Verified AI credit purchase",
        )
        return order.toOrder()
    }

    @Transactional
    override fun settleVerifiedRefund(
        orderResourceId: String,
        refundReference: String,
        refundedMicros: Long,
    ): AiCreditOrder {
        val orderId = requireOrderResourceId(orderResourceId)
        val reference = requirePaymentReference(refundReference)
        require(refundedMicros > 0L) { "Refunded AI credit must be positive." }
        val operationReference = "refund:$orderId:$reference"
        val currentOrder = orderRepository.findByResourceId(orderId)
            ?: throw NoSuchElementException("AI credit order '$orderId' does not exist.")
        existingRefund(operationReference, currentOrder.userId, refundedMicros)?.let {
            return currentOrder.toOrder()
        }
        val account = accountRepository.findByUserIdForUpdate(currentOrder.userId)
            ?: throw IllegalStateException("AI credit account disappeared before refund settlement.")
        val order = orderRepository.findByResourceIdForUpdate(orderId)
            ?: throw NoSuchElementException("AI credit order '$orderId' does not exist.")
        existingRefund(operationReference, order.userId, refundedMicros)?.let {
            return order.toOrder()
        }
        require(order.status == AiCreditOrderStatus.PAID ||
            order.status == AiCreditOrderStatus.PARTIALLY_REFUNDED) {
            "AI credit order is not eligible for a refund."
        }
        val remainingRefundableMicros = order.refundableMicros - order.refundedMicros
        require(refundedMicros <= remainingRefundableMicros) {
            "AI credit refund exceeds the order's remaining refundable credit."
        }
        require(refundedMicros <= account.refundableAvailableMicros) {
            "AI credit refund exceeds the user's unused refundable credit."
        }

        account.availableMicros -= refundedMicros
        account.refundableAvailableMicros -= refundedMicros
        order.refundedMicros = Math.addExact(order.refundedMicros, refundedMicros)
        order.status = if (order.refundedMicros == order.refundableMicros) {
            AiCreditOrderStatus.REFUNDED
        } else {
            AiCreditOrderStatus.PARTIALLY_REFUNDED
        }
        validateBalance(account)
        appendLedger(
            userId = order.userId,
            type = AiCreditLedgerEntryType.REFUND,
            amountMicros = -refundedMicros,
            operationReference = operationReference,
            description = "Verified AI credit refund",
        )
        return order.toOrder()
    }

    @Transactional
    override fun reserve(request: AiCreditRequest): AiCreditReservation? {
        val policy = policyManager.policy()
        if (policy.accountingMode == AiCreditAccountingMode.DISABLED ||
            request.source == AiCreditInvocationSource.SCHEDULED_TASK && !policy.scheduledTaskChargingEnabled) {
            return null
        }
        val maximumChargeMicros = request.maximumChargeMicros()
        if (maximumChargeMicros == 0L) {
            return null
        }
        val existing = reservationRepository.findByInvocationAndSequence(
            request.invocationId,
            request.requestSequence,
        )
        if (existing != null) {
            check(existing.state == AiCreditReservationState.HELD) {
                "AI credit request authorization has already completed."
            }
            return existing.toReservation()
        }
        if (policy.accountingMode == AiCreditAccountingMode.OBSERVE) {
            return saveReservation(request, 0L, 0L)
        }

        val account = accountRepository.findByUserIdForUpdate(request.userId)
            ?: throw AiCreditInsufficientException(0L, maximumChargeMicros)
        val lockedExisting = reservationRepository.findByInvocationAndSequence(
            request.invocationId,
            request.requestSequence,
        )
        if (lockedExisting != null) {
            check(lockedExisting.state == AiCreditReservationState.HELD) {
                "AI credit request authorization has already completed."
            }
            return lockedExisting.toReservation()
        }
        validateBalance(account)
        if (account.availableMicros < maximumChargeMicros) {
            throw AiCreditInsufficientException(account.availableMicros, maximumChargeMicros)
        }
        val nonRefundableAvailable = account.availableMicros - account.refundableAvailableMicros
        val refundableReserved = (maximumChargeMicros - nonRefundableAvailable).coerceAtLeast(0L)
        account.availableMicros -= maximumChargeMicros
        account.reservedMicros = Math.addExact(account.reservedMicros, maximumChargeMicros)
        account.refundableAvailableMicros -= refundableReserved
        validateBalance(account)
        return saveReservation(request, maximumChargeMicros, refundableReserved)
    }

    @Transactional
    override fun settle(reservation: AiCreditReservation, inputTokens: Long, outputTokens: Long) {
        require(inputTokens >= 0) { "Input token count must not be negative." }
        require(outputTokens >= 0) { "Output token count must not be negative." }
        val current = reservationRepository.findByIdOrNull(reservation.id) ?: return
        if (current.state != AiCreditReservationState.HELD) {
            return
        }
        if (current.reservedMicros == 0L) {
            val locked = reservationRepository.findByIdForUpdate(reservation.id) ?: return
            if (locked.state != AiCreditReservationState.HELD) {
                return
            }
            val actualCharge = actualCharge(locked, inputTokens, outputTokens)
            locked.actualInputTokens = inputTokens
            locked.actualOutputTokens = outputTokens
            locked.state = AiCreditReservationState.SETTLED
            locked.settledAt = now()
            if (actualCharge > 0L) {
                appendLedger(
                    userId = locked.userId,
                    type = AiCreditLedgerEntryType.MODEL_USAGE,
                    amountMicros = -actualCharge,
                    operationReference = "reservation:${locked.id}",
                    description = "AI model usage",
                    source = locked.source,
                    modelResourceId = locked.modelResourceId,
                    inputCreditMicrosPer1k = locked.inputCreditMicrosPer1k,
                    outputCreditMicrosPer1k = locked.outputCreditMicrosPer1k,
                    inputTokens = inputTokens,
                    outputTokens = outputTokens,
                )
            }
            return
        }

        val account = accountRepository.findByUserIdForUpdate(current.userId)
            ?: throw IllegalStateException("AI credit account disappeared during settlement.")
        val locked = reservationRepository.findByIdForUpdate(reservation.id) ?: return
        if (locked.state != AiCreditReservationState.HELD) {
            return
        }
        val actualCharge = actualCharge(locked, inputTokens, outputTokens)
        val charged = minOf(actualCharge, locked.reservedMicros)
        if (actualCharge > locked.reservedMicros) {
            logger.error(
                "AI model usage exceeded its credit reservation: reservationId={}, actualMicros={}, reservedMicros={}",
                locked.id,
                actualCharge,
                locked.reservedMicros,
            )
        }
        val nonRefundableReserved = locked.reservedMicros - locked.refundableReservedMicros
        val refundableCharged = minOf(
            locked.refundableReservedMicros,
            (charged - nonRefundableReserved).coerceAtLeast(0L),
        )
        account.reservedMicros -= locked.reservedMicros
        account.availableMicros = Math.addExact(account.availableMicros, locked.reservedMicros - charged)
        account.refundableAvailableMicros = Math.addExact(
            account.refundableAvailableMicros,
            locked.refundableReservedMicros - refundableCharged,
        )
        validateBalance(account)
        locked.actualInputTokens = inputTokens
        locked.actualOutputTokens = outputTokens
        locked.state = AiCreditReservationState.SETTLED
        locked.settledAt = now()
        if (charged > 0L) {
            appendLedger(
                userId = locked.userId,
                type = AiCreditLedgerEntryType.MODEL_USAGE,
                amountMicros = -charged,
                operationReference = "reservation:${locked.id}",
                description = "AI model usage",
                source = locked.source,
                modelResourceId = locked.modelResourceId,
                inputCreditMicrosPer1k = locked.inputCreditMicrosPer1k,
                outputCreditMicrosPer1k = locked.outputCreditMicrosPer1k,
                inputTokens = inputTokens,
                outputTokens = outputTokens,
            )
        }
    }

    @Transactional
    override fun release(reservation: AiCreditReservation) {
        releaseReservation(reservation.id, AiCreditReservationState.RELEASED)
    }

    @Transactional
    override fun releaseExpired(limit: Int): Int {
        val expired = reservationRepository.findHeldExpired(now(), limit)
        var released = 0
        for (candidate in expired) {
            val candidateId = candidate.id ?: continue
            if (expireReservation(candidateId)) {
                released += 1
            }
        }
        return released
    }

    private fun releaseReservation(id: Long, terminalState: AiCreditReservationState) {
        val current = reservationRepository.findByIdOrNull(id) ?: return
        if (current.state != AiCreditReservationState.HELD) {
            return
        }
        if (current.reservedMicros == 0L) {
            val locked = reservationRepository.findByIdForUpdate(id) ?: return
            if (locked.state == AiCreditReservationState.HELD) {
                locked.state = terminalState
                locked.settledAt = now()
            }
            return
        }
        val account = accountRepository.findByUserIdForUpdate(current.userId)
        if (account == null) {
            finalizeReservationWithoutAccount(current, id, terminalState)
            return
        }
        val locked = reservationRepository.findByIdForUpdate(id) ?: return
        if (locked.state != AiCreditReservationState.HELD) {
            return
        }
        account.reservedMicros -= locked.reservedMicros
        account.availableMicros = Math.addExact(account.availableMicros, locked.reservedMicros)
        account.refundableAvailableMicros = Math.addExact(
            account.refundableAvailableMicros,
            locked.refundableReservedMicros,
        )
        validateBalance(account)
        locked.state = terminalState
        locked.settledAt = now()
    }

    private fun finalizeReservationWithoutAccount(
        current: AiCreditReservationEntity,
        id: Long,
        terminalState: AiCreditReservationState,
    ) {
        val locked = reservationRepository.findByIdForUpdate(id) ?: return
        if (locked.state != AiCreditReservationState.HELD) {
            return
        }
        logger.error(
            "AI credit account missing; finalized reservation without balance restoration: " +
                "reservationId={}, userId={}, reservedMicros={}, terminalState={}",
            current.id,
            current.userId,
            current.reservedMicros,
            terminalState,
        )
        locked.state = terminalState
        locked.settledAt = now()
    }

    private fun expireReservation(id: Long): Boolean {
        val current = reservationRepository.findByIdOrNull(id) ?: return false
        if (current.state != AiCreditReservationState.HELD) {
            return false
        }
        releaseReservation(id, AiCreditReservationState.EXPIRED)
        return true
    }

    private fun saveReservation(
        request: AiCreditRequest,
        reservedMicros: Long,
        refundableReservedMicros: Long,
    ): AiCreditReservation {
        val entity = AiCreditReservationEntity().apply {
            userId = request.userId
            invocationId = request.invocationId
            requestSequence = request.requestSequence
            source = request.source
            modelResourceId = request.modelResourceId
            inputCreditMicrosPer1k = request.inputCreditMicrosPer1k
            outputCreditMicrosPer1k = request.outputCreditMicrosPer1k
            this.reservedMicros = reservedMicros
            this.refundableReservedMicros = refundableReservedMicros
            expiresAt = now().plusSeconds(policyManager.policy().reservationExpirySeconds)
        }
        val saved = reservationRepository.save(entity)
        return saved.toReservation()
    }

    private fun actualCharge(
        reservation: AiCreditReservationEntity,
        inputTokens: Long,
        outputTokens: Long,
    ): Long = AiCreditAmount.calculateChargeMicros(
        inputTokens,
        outputTokens,
        reservation.inputCreditMicrosPer1k,
        reservation.outputCreditMicrosPer1k,
    )

    private fun validateQuote(quote: AiCreditOfferQuote) {
        require(quote.offerResourceId.isNotBlank() && quote.offerResourceId.length <= MAX_RESOURCE_ID_LENGTH) {
            "AI credit offer resource ID is invalid."
        }
        require(quote.price.isPositive()) { "AI credit order price must be positive." }
        require(quote.price.amount.scale() <= MAX_MONETARY_SCALE) {
            "AI credit order price must use at most six fractional digits."
        }
        require(quote.price.amount.precision() <= MAX_MONETARY_PRECISION) {
            "AI credit order price is too large."
        }
        require(quote.totalCreditsMicros > 0L) { "AI credit order grant must be positive." }
        AiCreditAmount.requireNonNegative(quote.refundableCreditsMicros, "Refundable AI credit")
        require(quote.refundableCreditsMicros <= quote.totalCreditsMicros) {
            "Refundable AI credit cannot exceed granted credit."
        }
        require(quote.offerType == AiCreditOfferType.TOP_UP) {
            "AI credit subscriptions require a dedicated subscription lifecycle."
        }
    }

    private fun requireOrderResourceId(value: String): String {
        val resourceId = value.trim()
        require(resourceId.isNotBlank() && resourceId.length <= MAX_RESOURCE_ID_LENGTH) {
            "AI credit order resource ID is invalid."
        }
        return resourceId
    }

    private fun requirePaymentReference(value: String): String {
        val reference = value.trim()
        require(reference.isNotBlank() && reference.length <= MAX_PAYMENT_REFERENCE_LENGTH) {
            "Payment reference is invalid."
        }
        return reference
    }

    private fun validatePaymentAmount(amount: Money) {
        require(amount.isPositive()) { "Paid amount must be positive." }
        require(amount.amount.scale() <= MAX_MONETARY_SCALE) {
            "Paid amount must use at most six fractional digits."
        }
        require(amount.amount.precision() <= MAX_MONETARY_PRECISION) { "Paid amount is too large." }
    }

    private fun verifiedPaymentOrder(
        order: AiCreditOrderEntity,
        orderResourceId: String,
        paymentReference: String,
        paidAmount: Money,
    ): AiCreditOrder {
        require(order.resourceId == orderResourceId) { "Payment reference belongs to another AI credit order." }
        require(order.paymentReference == paymentReference) { "AI credit payment reference is inconsistent." }
        require(order.status != AiCreditOrderStatus.PENDING_PAYMENT && order.status != AiCreditOrderStatus.CANCELLED) {
            "AI credit order payment has not been settled."
        }
        requirePaymentAmountMatches(order, paidAmount)
        return order.toOrder()
    }

    private fun requirePaymentAmountMatches(order: AiCreditOrderEntity, paidAmount: Money) {
        require(order.priceCurrency == paidAmount.currency && order.priceAmount.compareTo(paidAmount.amount) == 0) {
            "Verified payment amount does not match the AI credit order."
        }
    }

    private fun existingRefund(
        operationReference: String,
        userId: Long,
        refundedMicros: Long,
    ): AiCreditLedgerEntity? {
        val entry = ledgerRepository.findByOperationReference(operationReference) ?: return null
        require(entry.userId == userId && entry.entryType == AiCreditLedgerEntryType.REFUND &&
            entry.amountMicros == -refundedMicros) {
            "AI credit refund reference is inconsistent."
        }
        return entry
    }

    private fun requireLockedAccount(userId: Long): AiCreditAccountEntity {
        accountRepository.findByUserIdForUpdate(userId)?.let { return it }
        try {
            accountCreator.create(userId)
        } catch (cause: DataIntegrityViolationException) {
            logger.debug("AI credit account was created concurrently for user {}", userId, cause)
        }
        return accountRepository.findByUserIdForUpdate(userId)
            ?: throw IllegalStateException("AI credit account could not be initialized.")
    }

    private fun appendLedger(
        userId: Long,
        type: AiCreditLedgerEntryType,
        amountMicros: Long,
        operationReference: String,
        description: String,
        source: AiCreditInvocationSource? = null,
        modelResourceId: String? = null,
        inputCreditMicrosPer1k: Long? = null,
        outputCreditMicrosPer1k: Long? = null,
        inputTokens: Long? = null,
        outputTokens: Long? = null,
    ) {
        require(amountMicros != 0L) { "AI credit ledger amount must not be zero." }
        require(operationReference.isNotBlank() && operationReference.length <= MAX_OPERATION_REFERENCE_LENGTH) {
            "AI credit ledger operation reference is invalid."
        }
        require(description.isNotBlank() && description.length <= MAX_DESCRIPTION_LENGTH) {
            "AI credit ledger description is invalid."
        }
        ledgerRepository.save(AiCreditLedgerEntity().apply {
            resourceId = identifierGenerator.nextId()
            this.userId = userId
            entryType = type
            this.amountMicros = amountMicros
            this.operationReference = operationReference
            this.description = description
            this.source = source
            this.modelResourceId = modelResourceId
            this.inputCreditMicrosPer1k = inputCreditMicrosPer1k
            this.outputCreditMicrosPer1k = outputCreditMicrosPer1k
            this.inputTokens = inputTokens
            this.outputTokens = outputTokens
        })
    }

    private fun validateBalance(account: AiCreditAccountEntity) {
        require(account.availableMicros >= 0L) { "AI credit available balance cannot be negative." }
        require(account.reservedMicros >= 0L) { "AI credit reserved balance cannot be negative." }
        require(account.refundableAvailableMicros >= 0L) {
            "AI credit refundable available balance cannot be negative."
        }
        require(account.refundableAvailableMicros <= account.availableMicros) {
            "AI credit refundable available balance cannot exceed available balance."
        }
    }

    private fun now(): Instant = Instant.now(clock)

    private fun AiCreditAccountEntity.toBalance(): AiCreditBalance = AiCreditBalance(
        availableMicros = availableMicros,
        reservedMicros = reservedMicros,
        refundableMicros = refundableAvailableMicros,
    )

    private fun AiCreditReservationEntity.toReservation(): AiCreditReservation = AiCreditReservation(
        id = id ?: error("AI credit reservation has no ID."),
        userId = userId,
        reservedMicros = reservedMicros,
    )

    private fun AiCreditLedgerEntity.toEntry(): AiCreditLedgerEntry = AiCreditLedgerEntry(
        resourceId = resourceId,
        type = entryType,
        amountMicros = amountMicros,
        description = description,
        modelResourceId = modelResourceId,
        inputTokens = inputTokens,
        outputTokens = outputTokens,
        createdAt = createdAt,
    )

    private fun encodeCursor(createdAt: Instant, id: Long): String {
        val raw = "$createdAt|$id"
        return Base64.getUrlEncoder().withoutPadding()
            .encodeToString(raw.toByteArray(StandardCharsets.UTF_8))
    }

    private fun decodeCursor(cursor: String?): LedgerCursor? {
        if (cursor.isNullOrBlank()) {
            return null
        }
        return try {
            val raw = String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8)
            val separator = raw.lastIndexOf('|')
            require(separator > 0 && separator < raw.lastIndex) { "Invalid AI credit ledger cursor." }
            val createdAt = Instant.parse(raw.substring(0, separator))
            val id = raw.substring(separator + 1).toLong()
            require(id > 0) { "Invalid AI credit ledger cursor." }
            LedgerCursor(createdAt, id)
        } catch (cause: RuntimeException) {
            throw IllegalArgumentException("Invalid AI credit ledger cursor.", cause)
        }
    }

    private data class LedgerCursor(
        val createdAt: Instant,
        val id: Long,
    )

    companion object {
        private const val MIN_PAGE_SIZE = 1
        private const val MAX_PAGE_SIZE = 100
        private const val MAX_DESCRIPTION_LENGTH = 512
        private const val MAX_RESOURCE_ID_LENGTH = 64
        private const val MAX_PAYMENT_REFERENCE_LENGTH = 48
        private const val MAX_OPERATION_REFERENCE_LENGTH = 128
        private const val MAX_MONETARY_SCALE = 6
        private const val MAX_MONETARY_PRECISION = 20
    }
}
