package com.lamprism.stoxio.user.service

import com.lamprism.stoxio.user.UserDataRevision
import com.lamprism.stoxio.user.repository.UserRepository
import java.time.Instant
import java.time.temporal.ChronoUnit
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * Uses the existing user timestamp as a monotonic revision for user-owned derived data.
 *
 * @author RollW
 */
@Service
class UserDataRevisionImpl(
    private val userRepository: UserRepository,
) : UserDataRevision {

    @Transactional(readOnly = true)
    override fun currentVersion(userId: Long): Instant = requireUser(userId).updatedAt

    @Transactional(propagation = Propagation.MANDATORY)
    override fun lockIfCurrent(userId: Long, expectedVersion: Instant): Boolean {
        val user = requireLockedUser(userId)
        return user.updatedAt == expectedVersion
    }

    @Transactional(propagation = Propagation.MANDATORY)
    override fun advanceLocked(userId: Long): Instant {
        val user = requireLockedUser(userId)
        val nextVersion = nextVersion(user.updatedAt)
        user.setUpdateTime(nextVersion)
        return nextVersion
    }

    private fun requireUser(userId: Long) = userRepository.findById(userId).orElseThrow {
        IllegalArgumentException("User $userId does not exist.")
    }

    private fun requireLockedUser(userId: Long) = userRepository.findByIdForUpdate(userId)
        ?: throw IllegalArgumentException("User $userId does not exist.")

    private fun nextVersion(previous: Instant): Instant {
        val now = Instant.now().truncatedTo(ChronoUnit.MICROS)
        return if (now.isAfter(previous)) now else previous.plus(1, ChronoUnit.MICROS)
    }
}
