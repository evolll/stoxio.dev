package com.lamprism.stoxio.network.health

data class SourceHealthKey(
    val scope: String,
    val name: String,
    val channelId: String? = null,
) {
    init {
        require(scope.isNotBlank()) { "scope must not be blank" }
        require(name.isNotBlank()) { "name must not be blank" }
        require(channelId == null || channelId.isNotBlank()) { "channelId must not be blank" }
    }

    fun withChannel(channelId: String?): SourceHealthKey = copy(channelId = channelId)
}
