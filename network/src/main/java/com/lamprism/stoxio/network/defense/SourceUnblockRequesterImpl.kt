package com.lamprism.stoxio.network.defense

import org.springframework.stereotype.Component

/**
 * Default [SourceUnblockRequester] backed by the shared unblock coordinator.
 *
 * @author RollW
 */
@Component
class SourceUnblockRequesterImpl(
    private val coordinator: SiteUnblockCoordinator,
) : SourceUnblockRequester {

    override fun requestUnblock(scope: String, sourceName: String, channelId: String): Boolean =
        coordinator.requestUnblock(scope, sourceName, channelId)
}
