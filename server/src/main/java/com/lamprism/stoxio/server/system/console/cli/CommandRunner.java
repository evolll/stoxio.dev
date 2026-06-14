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

/**
 * Interface for command runners that execute CLI commands.
 *
 * @author RollW
 */
public interface CommandRunner {
    int runCommand(CommandRunContext context);

    CommandSpecification getCommandSpecification();
}
