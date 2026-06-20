package com.lamprism.stoxio.agent.memory

import org.springframework.stereotype.Service

/**
 * @author RollW
 */
@Service
class UserMemoryProviderImpl(
    private val userMemoryRepository: UserMemoryRepository,
) : UserMemoryProvider {

    override fun listForUser(userId: Long): List<UserMemory> =
        userMemoryRepository.listForUser(userId).map { it.toUserMemory() }
}
