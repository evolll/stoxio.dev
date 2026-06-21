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

package com.lamprism.stoxio.gradle.container

import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Optional

/**
 * Container image build settings.
 *
 * @author RollW
 */
abstract class ContainerExtension {
    @get:Input
    abstract val version: Property<String>

    @get:Input
    @get:Optional
    abstract val supportedArchitectures: ListProperty<String>

    @get:Input
    abstract val imageName: Property<String>

    @get:InputFile
    @get:Optional
    abstract val containerFile: RegularFileProperty

    @get:Input
    @get:Optional
    abstract val customTools: ListProperty<ContainerTool>

    @get:Input
    @get:Optional
    abstract val preferredTool: Property<String>

    init {
        supportedArchitectures.convention(listOf("amd64", "arm64"))
        customTools.convention(emptyList())
    }
}
