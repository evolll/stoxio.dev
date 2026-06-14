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

package com.lamprism.stoxio.server.system.console.cli;

import com.lamprism.stoxio.server.system.console.CommandSpecification;
import com.lamprism.stoxio.server.system.console.HelpRenderer;
import com.lamprism.stoxio.server.system.console.SimpleCommandOption;

/**
 * Utility class providing commonly used command-line options across different commands.
 *
 * @author RollW
 */
public final class CommonOptions {
    private CommonOptions() {
    }

    public static final CommandSpecification.Option HELP = SimpleCommandOption.builder()
            .setNames("--help", "-h")
            .setDescription("Display detailed help information for this command, including usage examples and option descriptions")
            
            .setLabel(HelpRenderer.NO_PARAM)
            .build();

    public static final CommandSpecification.Option CONFIG = SimpleCommandOption.builder()
            .setNames("--config", "-c")
            .setDescription("Path to custom configuration file (absolute or relative to current directory)")
            
            .setType(String.class)
            .build();

    public static final CommandSpecification.Option VERSION = SimpleCommandOption.builder()
            .setNames("--version", "-v")
            .setDescription("Display application version, build information, and exit")
            
            .setLabel(HelpRenderer.NO_PARAM)
            .build();

    public static final CommandSpecification.Option VERBOSE = SimpleCommandOption.builder()
            .setNames("--verbose")
            .setDescription("Enable verbose output with detailed progress information and debug messages")
            
            .setType(Boolean.class)
            .build();

    public static final CommandSpecification.Option QUIET = SimpleCommandOption.builder()
            .setNames("--quiet", "-q")
            .setDescription("Suppress non-essential output, showing only errors and final results")
            
            .setType(Boolean.class)
            .build();
}
