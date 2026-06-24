/*
 * Copyright (C) 2023-2026 RollW
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.lamprism.stoxio.server.system.server

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import com.lamprism.stoxio.server.system.server.ServerConfigKeys.HTTP_EXTERNAL_ADDRESS_INHERITED
import org.springframework.stereotype.Component

/**
 * Server-facing configuration: the bind address and the externally reachable endpoints used when
 * building links that point back at this server (for example the activation link in mail).
 *
 * The external address keys accept the [HTTP_EXTERNAL_ADDRESS_INHERITED] sentinel, which tells the
 * resolver to infer the address from the current request instead of using a fixed value.
 *
 * @author RollW
 */
@Component
object ServerConfigKeys : ConfigSpecificationSupplier {

    const val HTTP_EXTERNAL_ADDRESS_INHERITED = "inherited"

    @JvmField
    val HTTP_HOST: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("server.http.host"))
            .defaultValue("localhost")
            .description("Hostname used to build a fallback external address when none can be inferred.")
            .build()

    @JvmField
    val HTTP_PORT: AttributedConfigSpecification<Int, String> =
        ConfigSpecificationBuilder(ConfigKey.ofInt("server.http.port"))
            .defaultValue(6800)
            .description("Port used to build a fallback external address when none can be inferred.")
            .build()

    @JvmField
    val HTTP_EXTERNAL_API_ADDRESS: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("server.http.external.api-address"))
            .defaultValue(HTTP_EXTERNAL_ADDRESS_INHERITED)
            .description(
                "Externally reachable API base address. When set to '$HTTP_EXTERNAL_ADDRESS_INHERITED', " +
                        "the address is inferred from the incoming request."
            )
            .build()

    @JvmField
    val HTTP_EXTERNAL_WEB_ADDRESS: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("server.http.external.web-address"))
            .defaultValue(HTTP_EXTERNAL_ADDRESS_INHERITED)
            .description(
                "Externally reachable web base address. When set to '$HTTP_EXTERNAL_ADDRESS_INHERITED', " +
                        "the API address is reused."
            )
            .build()

    override val specifications: List<AttributedConfigSpecification<*, *>> =
        listOf(HTTP_HOST, HTTP_PORT, HTTP_EXTERNAL_API_ADDRESS, HTTP_EXTERNAL_WEB_ADDRESS)
}
