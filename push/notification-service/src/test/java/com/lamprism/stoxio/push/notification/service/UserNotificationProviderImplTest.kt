package com.lamprism.stoxio.push.notification.service

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.push.notification.UserNotificationParams
import com.lamprism.stoxio.push.notification.UserNotificationType
import com.lamprism.stoxio.push.notification.persistence.UserNotificationEntity
import com.lamprism.stoxio.push.notification.persistence.UserNotificationRepository
import kotlin.test.Test
import kotlin.test.assertSame
import org.mockito.Mockito

/**
 * Verifies stable notification identity across at-least-once job delivery.
 *
 * @author RollW
 */
class UserNotificationProviderImplTest {
    @Test
    fun `returns existing notification for the same resource id`() {
        val repository = Mockito.mock(UserNotificationRepository::class.java)
        val identifierGenerator = Mockito.mock(IdentifierGenerator::class.java)
        val existing = UserNotificationEntity().apply {
            resourceId = "execution-1"
            userId = 42L
        }
        Mockito.`when`(repository.findByResourceId("execution-1")).thenReturn(existing)
        val provider = UserNotificationProviderImpl(repository, identifierGenerator)

        val notification = provider.create(
            UserNotificationParams(
                resourceId = "execution-1",
                userId = 42L,
                type = UserNotificationType.ALERT,
                title = "Price alert",
                content = "Target reached.",
            ),
        )

        assertSame(existing, notification)
        Mockito.verify(repository).findByResourceId("execution-1")
        Mockito.verifyNoMoreInteractions(repository)
        Mockito.verifyNoInteractions(identifierGenerator)
    }
}
