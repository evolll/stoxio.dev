package com.lamprism.stoxio.network.health

data class SourceHealthKey(
    val scope: String,
    val name: String,
) {
    init {
        require(scope.isNotBlank()) { "scope must not be blank" }
        require(name.isNotBlank()) { "name must not be blank" }
    }
}
