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

package com.lamprism.stoxio.server;

import com.lamprism.stoxio.server.system.console.cli.CommandManager;
import com.lamprism.stoxio.server.system.console.cli.CommandRunner;
import com.lamprism.stoxio.server.system.console.cli.StoxioCommandLineManager;
import com.lamprism.stoxio.server.system.console.cli.runner.ResourcesExportCommandRunner;
import com.lamprism.stoxio.server.system.console.cli.runner.StartApplicationCommandRunner;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.List;

/**
 * @author RollW
 */
@SpringBootApplication(scanBasePackages = "com.lamprism.stoxio")
public class StoxioApplication {

    static {
        System.setProperty("com.sun.security.enableAIAcaIssuers", "true");
        System.setProperty("com.sun.security.allowedAIALocations", "https://*.com/,https://*.net/");
    }

    private static final List<CommandRunner> COMMAND_RUNNERS = List.of(
            new StartApplicationCommandRunner(),
            new ResourcesExportCommandRunner()
    );

    public static void main(String[] args) {
        CommandManager commandManager = new StoxioCommandLineManager(COMMAND_RUNNERS);
        int exitCode = commandManager.execute(args);

        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }
}
