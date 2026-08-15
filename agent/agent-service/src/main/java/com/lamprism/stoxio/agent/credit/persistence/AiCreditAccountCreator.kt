package com.lamprism.stoxio.agent.credit.persistence

import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * Creates an account in an isolated transaction so a concurrent first grant can safely retry the read.
 *
 * @author RollW
 */
@Component
class AiCreditAccountCreator(
    private val accountRepository: AiCreditAccountRepository,
) {

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun create(userId: Long) {
        if (accountRepository.findByUserId(userId) != null) {
            return
        }
        accountRepository.saveAndFlush(AiCreditAccountEntity().apply { this.userId = userId })
    }
}
