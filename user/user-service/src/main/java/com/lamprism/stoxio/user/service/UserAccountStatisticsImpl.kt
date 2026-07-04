package com.lamprism.stoxio.user.service

import com.lamprism.stoxio.user.UserAccountStatistics
import com.lamprism.stoxio.user.repository.UserRepository
import org.springframework.stereotype.Service

/**
 * Repository-backed user account statistics.
 *
 * @author RollW
 */
@Service
class UserAccountStatisticsImpl(
    private val userRepository: UserRepository,
) : UserAccountStatistics {

    override fun userCount(): Long {
        return userRepository.count()
    }
}
