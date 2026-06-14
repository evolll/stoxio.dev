/*
 * Copyright (C) 2023-2025 RollW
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

package com.lamprism.stoxio.config

import org.springframework.cache.Cache
import com.lamprism.stoxio.config.ConfigSpecification.Companion.keyName

/**
 * @author RollW
 */
class CacheSupportConfigProvider(
    private val delegate: ConfigProvider,
    private val cache: Cache
) : ConfigProvider by delegate {
    override val metadata: ConfigReader.Metadata
        get() = delegate.metadata

    private fun rawKeyOf(key: String) = "R$key"

    private fun specKeyOf(spec: ConfigSpecification<*, *>) = "S${spec.keyName}"

    override fun get(key: String): String? {
        val valueWrapper = cache.get(rawKeyOf(key))
        return if (valueWrapper != null) {
            valueWrapper.get() as String
        } else {
            val value = delegate[key]
            cache.put(rawKeyOf(key), value)
            value
        }
    }

    override fun get(key: String, defaultValue: String?): String? {
        val valueWrapper = cache.get(rawKeyOf(key))
        return if (valueWrapper != null) {
            valueWrapper.get() as String
        } else {
            val value = delegate[key, defaultValue]
            cache.put(rawKeyOf(key), value)
            value
        }
    }

    override fun <T, V> get(specification: ConfigSpecification<T, V>): T? {
        val valueWrapper = cache.get(specKeyOf(specification))
        return if (valueWrapper != null) {
            (valueWrapper.get() as ConfigValue<T, V>).value as T?
        } else {
            val configValue = delegate.getValue(specification)
            cache.put(specKeyOf(specification), configValue)
            configValue.value as T?
        }
    }

    override fun <T, V> get(
        specification: ConfigSpecification<T, V>,
        defaultValue: T
    ): T {
        val valueWrapper = cache.get(specKeyOf(specification))
        return if (valueWrapper != null) {
            (valueWrapper.get() as ConfigValue<T, V>).value as T
        } else {
            val configValue = delegate.getValue(specification)
            cache.put(specKeyOf(specification), configValue)
            configValue.value as T
        }
    }

    override fun <T, V> getValue(specification: ConfigSpecification<T, V>): ConfigValue<T, V> {
        val valueWrapper = cache.get(specKeyOf(specification))
        return if (valueWrapper != null) {
            valueWrapper.get() as ConfigValue<T, V>
        } else {
            val configValue = delegate.getValue(specification)
            cache.put(specKeyOf(specification), configValue)
            configValue
        }
    }

    override fun set(key: String, value: String?): ConfigSource {
        return delegate.set(key, value).also { source ->
            if (source == ConfigSource.NONE) {
                return@also
            }
            cache.put(rawKeyOf(key), value)
        }
    }

    override fun <T, V> set(spec: ConfigSpecification<T, V>, value: T?): ConfigSource {
        return delegate.set(spec, value).also { source ->
            if (source == ConfigSource.NONE) {
                return@also
            }
            // If set is successful, evict the cache entry. The new value will be cached on next get.
            // Why evict instead of put? Because the conversion from T to ConfigValue<T, V> may be complex,
            // and it's better to let the child ConfigProvider handle it.
            cache.evictIfPresent(specKeyOf(spec))
        }
    }

    override fun <T, V> set(configValue: ConfigValue<T, V>): ConfigSource {
        return delegate.set(configValue).also { source ->
            if (source == ConfigSource.NONE) {
                return@also
            }
            cache.evictIfPresent(specKeyOf(configValue.specification))
        }
    }

    override fun <T, V> reset(spec: ConfigSpecification<T, V>): ConfigSource {
        return delegate.reset(spec).also { source ->
            if (source == ConfigSource.NONE) {
                return@also
            }
            cache.evictIfPresent(specKeyOf(spec))
        }
    }
}
