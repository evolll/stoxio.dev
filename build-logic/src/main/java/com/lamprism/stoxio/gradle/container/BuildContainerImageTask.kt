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

import org.gradle.api.tasks.TaskAction

/**
 * Builds OCI-compatible container images.
 *
 * @author RollW
 */
abstract class BuildContainerImageTask : BaseContainerTask() {
    init {
        description = "Build OCI-compatible container image"
    }

    @TaskAction
    fun buildImage() {
        val toolManager = getContainerToolManager()
        val tool = toolManager.detectAvailableTool(getPreferredTool())
        val extension = containerExtension.get()
        val context = ContainerBuildContext(
            platform = platform.get(),
            version = version.get(),
            architecture = architecture.get(),
            baseImageName = extension.imageName.get(),
            workingDirectory = buildContext.get().asFile,
            environment = mapOf(
                "STOXIO_VERSION" to version.get(),
                "TARGET_ARCH" to architecture.get(),
                "TARGET_PLATFORM" to platform.get()
            )
        )

        logger.lifecycle("Building container image with tool: ${toolManager.getToolInfo(tool)}")
        logger.lifecycle("Target platform: ${context.platform}")
        logger.lifecycle("Target architecture: ${context.architecture}")
        prepareBuildContext()

        if (tool.executeBuild(context, execOperations)) {
            logger.lifecycle("Successfully built container image: ${context.imageName}")
            return
        }
        throw ContainerPluginException("Failed to build container image: ${context.imageName}")
    }

    private fun prepareBuildContext() {
        val contextDirectory = buildContext.get().asFile
        if (!contextDirectory.exists()) {
            contextDirectory.mkdirs()
        }

        val containerFile = containerExtension.get().containerFile.get().asFile
        if (!containerFile.exists()) {
            throw IllegalStateException("Containerfile not found at ${containerFile.absolutePath}")
        }
        containerFile.copyTo(contextDirectory.resolve("Containerfile"), overwrite = true)
    }
}
