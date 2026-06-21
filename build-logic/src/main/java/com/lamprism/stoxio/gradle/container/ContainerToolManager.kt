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

/**
 * Detects an available OCI-compatible container tool.
 *
 * @author RollW
 */
class ContainerToolManager(private val customTools: List<ContainerTool> = emptyList()) {
    private var detectedTool: ContainerTool? = null

    fun detectAvailableTool(preferredTool: String? = null): ContainerTool {
        detectedTool?.let { return it }

        val tools = customTools + ContainerTool.getDefaultTools()
        if (preferredTool != null) {
            val preferred = tools.find { it.executable == preferredTool || it.displayName == preferredTool }
            if (preferred != null && preferred.validateTool()) {
                detectedTool = preferred
                return preferred
            }
        }

        for (tool in tools) {
            if (tool.validateTool()) {
                detectedTool = tool
                return tool
            }
        }

        throw ContainerPluginException(
            "No container build tool found. Please install one of: " +
                tools.joinToString(", ") { it.displayName }
        )
    }

    fun getToolInfo(tool: ContainerTool): String {
        val version = tool.getToolVersion() ?: "unknown"
        return "${tool.displayName} - version: $version"
    }
}
