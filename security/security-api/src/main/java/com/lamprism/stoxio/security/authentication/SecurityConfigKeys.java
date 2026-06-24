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

package com.lamprism.stoxio.security.authentication;

import com.lamprism.stoxio.config.AttributedConfigSpecification;
import com.lamprism.stoxio.config.ConfigKey;
import com.lamprism.stoxio.config.ConfigSource;
import com.lamprism.stoxio.config.ConfigSpecificationBuilder;
import com.lamprism.stoxio.config.ConfigSpecificationSupplier;
import org.jspecify.annotations.NonNull;

import java.util.List;
import java.util.Set;

/**
 * @author RollW
 */
public class SecurityConfigKeys implements ConfigSpecificationSupplier {

    public static final String PREFIX = "security.";

    public static final AttributedConfigSpecification<Boolean, String> CORS_ALLOW_ALL_ORIGINS =
            new ConfigSpecificationBuilder<>(ConfigKey.ofBoolean(PREFIX + "cors.allow-all-origins"))
                    .description("Whether to allow cross-origin requests from any origin.")
                    .defaultValue(true)
                    .supportedSources(ConfigSource.VALUES)
                    .build();

    public static final AttributedConfigSpecification<Set<String>, String> CORS_ALLOWED_ORIGINS =
            new ConfigSpecificationBuilder<>(ConfigKey.ofStringSet(PREFIX + "cors.allowed-origins"))
                    .description("Allowed CORS origins when allow-all-origins is disabled.")
                    .defaultValue(Set.of("*"))
                    .supportedSources(ConfigSource.VALUES)
                    .build();

    private static final List<AttributedConfigSpecification<?, ?>> KEYS = List.of(
            CORS_ALLOW_ALL_ORIGINS,
            CORS_ALLOWED_ORIGINS
    );

    public static final SecurityConfigKeys INSTANCE = new SecurityConfigKeys();

    @NonNull
    @Override
    public List<AttributedConfigSpecification<?, ?>> getSpecifications() {
        return KEYS;
    }

    private SecurityConfigKeys() {
    }
}
