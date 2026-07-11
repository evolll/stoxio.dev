package com.lamprism.stoxio.network.http

import java.net.InetAddress
import java.net.URI

data class ExternalUrlTarget(
    val uri: URI,
    val addresses: List<InetAddress>,
)
