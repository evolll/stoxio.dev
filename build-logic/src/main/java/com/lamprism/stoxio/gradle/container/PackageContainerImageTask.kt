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

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.GZIPOutputStream
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction

/**
 * Packages container images as compressed archives.
 *
 * @author RollW
 */
abstract class PackageContainerImageTask : BaseContainerTask() {
    @get:Input
    abstract val outputFile: Property<String>

    init {
        description = "Package container image as archive"
    }

    @TaskAction
    fun packageImage() {
        val toolManager = getContainerToolManager()
        val tool = toolManager.detectAvailableTool(getPreferredTool())
        val extension = containerExtension.get()
        val outputPath = outputFile.get()
        val compressed = outputPath.endsWith(".gz")
        val actualOutputPath = if (compressed) outputPath.removeSuffix(".gz") else outputPath
        val context = ContainerBuildContext(
            platform = platform.get(),
            version = version.get(),
            architecture = architecture.get(),
            baseImageName = extension.imageName.get(),
            outputFile = actualOutputPath,
            workingDirectory = buildContext.get().asFile
        )

        logger.lifecycle("Packaging container image with tool: ${toolManager.getToolInfo(tool)}")
        logger.lifecycle("Image: ${context.imageName}")
        logger.lifecycle("Output: $outputPath")
        if (!tool.executeSave(context, execOperations)) {
            throw ContainerPluginException("Failed to package container image to: $actualOutputPath")
        }

        val tempFile = File(actualOutputPath)
        if (!tempFile.exists()) {
            throw ContainerPluginException("Container tool did not create expected output file: $actualOutputPath")
        }
        if (compressed) {
            compressWithGzip(tempFile, File(outputPath))
            if (!tempFile.delete()) {
                logger.warn("Failed to clean up temporary file: $actualOutputPath")
            }
        }

        val finalFile = File(outputPath)
        if (finalFile.exists()) {
            logger.lifecycle("Successfully packaged container image to: $outputPath")
            logger.lifecycle("Package size: ${finalFile.length() / (1024 * 1024)} MB")
        }
    }

    private fun compressWithGzip(inputFile: File, outputFile: File) {
        try {
            FileInputStream(inputFile).use { input ->
                FileOutputStream(outputFile).use { output ->
                    GZIPOutputStream(output).use { gzip ->
                        input.copyTo(gzip)
                    }
                }
            }
        } catch (e: Exception) {
            throw ContainerPluginException("Failed to compress image archive: ${e.message}", e)
        }
    }
}
