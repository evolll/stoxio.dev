package com.lamprism.stoxio.agent.credit

import com.lamprism.stoxio.agent.credit.persistence.AiCreditAccountCreator
import com.lamprism.stoxio.agent.credit.persistence.AiCreditAccountRepository
import com.lamprism.stoxio.agent.credit.persistence.AiCreditLedgerEntity
import com.lamprism.stoxio.agent.credit.persistence.AiCreditLedgerRepository
import com.lamprism.stoxio.agent.credit.persistence.AiCreditOrderRepository
import com.lamprism.stoxio.agent.credit.persistence.AiCreditReservationEntity
import com.lamprism.stoxio.agent.credit.persistence.AiCreditReservationRepository
import com.lamprism.stoxio.agent.credit.persistence.AiCreditReservationState
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.mockito.ArgumentCaptor
import org.mockito.Mockito

/**
 * Guards shadow accounting and recovery behavior for the observe-only policy.
 *
 * @author RollW
 */
class AiCreditAccountingImplTest {

    @org.junit.jupiter.api.Test
    fun `observe reservations do not require an account and record actual usage`() {
        val reservationRepository = Mockito.mock(AiCreditReservationRepository::class.java)
        val reservationEntity = reservationEntity(id = 17L, reservedMicros = 0L)
        Mockito.`when`(
            reservationRepository.findByInvocationAndSequence("invocation-1", 1),
        ).thenReturn(null)
        Mockito.`when`(
            reservationRepository.save(
                Mockito.any(AiCreditReservationEntity::class.java) ?: AiCreditReservationEntity(),
            ),
        ).thenReturn(reservationEntity)
        Mockito.`when`(reservationRepository.findByIdOrNull(17L)).thenReturn(reservationEntity)
        Mockito.`when`(reservationRepository.findByIdForUpdate(17L)).thenReturn(reservationEntity)

        val ledgerRepository = Mockito.mock(AiCreditLedgerRepository::class.java)
        val identifierGenerator = Mockito.mock(com.lamprism.stoxio.common.id.IdentifierGenerator::class.java)
        Mockito.`when`(identifierGenerator.nextId()).thenReturn("ledger-1")

        val accountRepository = Mockito.mock(AiCreditAccountRepository::class.java)
        val accounting = accounting(
            accountRepository = accountRepository,
            reservationRepository = reservationRepository,
            ledgerRepository = ledgerRepository,
            identifierGenerator = identifierGenerator,
        )

        val reservation = assertNotNull(
            accounting.reserve(
                AiCreditRequest(
                    userId = 42L,
                    invocationId = "invocation-1",
                    requestSequence = 1,
                    source = AiCreditInvocationSource.CHAT,
                    modelResourceId = "model-1",
                    maximumInputTokens = 1_000,
                    maximumOutputTokens = 1_000,
                    inputCreditMicrosPer1k = 1_000L,
                    outputCreditMicrosPer1k = 2_000L,
                ),
            ),
        )

        assertEquals(0L, reservation.reservedMicros)
        val savedReservation = ArgumentCaptor.forClass(AiCreditReservationEntity::class.java)
        Mockito.verify(reservationRepository).save(savedReservation.capture() ?: reservationEntity)
        assertEquals(0L, savedReservation.value.reservedMicros)
        Mockito.verify(accountRepository, Mockito.never()).findByUserIdForUpdate(42L)

        accounting.settle(reservation, inputTokens = 1_000L, outputTokens = 500L)

        val savedLedger = ArgumentCaptor.forClass(AiCreditLedgerEntity::class.java)
        Mockito.verify(ledgerRepository).save(savedLedger.capture() ?: AiCreditLedgerEntity())
        assertEquals(AiCreditLedgerEntryType.MODEL_USAGE, savedLedger.value.entryType)
        assertEquals(-2_000L, savedLedger.value.amountMicros)
        assertEquals("reservation:17", savedLedger.value.operationReference)
        assertEquals(AiCreditReservationState.SETTLED, reservationEntity.state)
        assertEquals(1_000L, reservationEntity.actualInputTokens)
        assertEquals(500L, reservationEntity.actualOutputTokens)
        Mockito.verifyNoInteractions(accountRepository)
    }

    @org.junit.jupiter.api.Test
    fun `expired reservation without an account is finalized once`() {
        val reservationRepository = Mockito.mock(AiCreditReservationRepository::class.java)
        val reservationEntity = reservationEntity(id = 23L, reservedMicros = 100L).apply {
            expiresAt = NOW.minusSeconds(1)
        }
        Mockito.`when`(reservationRepository.findHeldExpired(NOW, 100)).thenReturn(listOf(reservationEntity))
        Mockito.`when`(reservationRepository.findByIdOrNull(23L)).thenReturn(reservationEntity)
        Mockito.`when`(reservationRepository.findByIdForUpdate(23L)).thenReturn(reservationEntity)

        val accountRepository = Mockito.mock(AiCreditAccountRepository::class.java)
        val accounting = accounting(
            accountRepository = accountRepository,
            reservationRepository = reservationRepository,
        )

        assertEquals(1, accounting.releaseExpired(100))
        assertEquals(AiCreditReservationState.EXPIRED, reservationEntity.state)
        Mockito.verify(accountRepository).findByUserIdForUpdate(42L)
    }

    private fun accounting(
        accountRepository: AiCreditAccountRepository,
        reservationRepository: AiCreditReservationRepository,
        ledgerRepository: AiCreditLedgerRepository = Mockito.mock(AiCreditLedgerRepository::class.java),
        identifierGenerator: com.lamprism.stoxio.common.id.IdentifierGenerator =
            Mockito.mock(com.lamprism.stoxio.common.id.IdentifierGenerator::class.java),
    ): AiCreditAccountingImpl = AiCreditAccountingImpl(
        accountRepository = accountRepository,
        accountCreator = Mockito.mock(AiCreditAccountCreator::class.java),
        reservationRepository = reservationRepository,
        ledgerRepository = ledgerRepository,
        orderRepository = Mockito.mock(AiCreditOrderRepository::class.java),
        policyManager = Mockito.mock(AiCreditPolicyManager::class.java).apply {
            Mockito.`when`(policy()).thenReturn(POLICY)
        },
        identifierGenerator = identifierGenerator,
        clock = Clock.fixed(NOW, ZoneOffset.UTC),
    )

    private fun reservationEntity(id: Long, reservedMicros: Long): AiCreditReservationEntity =
        AiCreditReservationEntity().apply {
            this.id = id
            userId = 42L
            invocationId = "invocation-1"
            requestSequence = 1
            source = AiCreditInvocationSource.CHAT
            modelResourceId = "model-1"
            inputCreditMicrosPer1k = 1_000L
            outputCreditMicrosPer1k = 2_000L
            this.reservedMicros = reservedMicros
            state = AiCreditReservationState.HELD
        }

    private companion object {
        private val NOW: Instant = Instant.parse("2026-08-23T10:00:00Z")
        private val POLICY = AiCreditPolicy(
            accountingMode = AiCreditAccountingMode.OBSERVE,
            purchaseEnabled = false,
            refundEnabled = false,
            manualGrantEnabled = false,
            scheduledTaskChargingEnabled = true,
            reservationExpirySeconds = 180L,
            lowBalanceThresholdMicros = 0L,
        )
    }
}
