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

import com.lamprism.stoxio.Version;
import com.lamprism.stoxio.server.system.console.CommandGroups;
import com.lamprism.stoxio.server.system.console.CommandSpecification;
import com.lamprism.stoxio.server.system.console.CommandTree;
import com.lamprism.stoxio.server.system.console.HelpRenderer;
import com.lamprism.stoxio.server.system.console.SimpleCommandSpecification;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.jline.utils.AttributedString;
import picocli.CommandLine;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Model.OptionSpec;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Command line manager for Stoxio CLI operations.
 *
 * @author RollW
 */
public class StoxioCommandLineManager implements CommandManager {

    private final List<CommandRunner> commandRunners;
    private final Map<String, CommandRunner> commandRunnerMap;
    private final String commandPrefix;
    private final String headerText;

    public StoxioCommandLineManager(List<CommandRunner> commandRunners) {
        this(commandRunners, "stoxio", "Stoxio Command Line Interface");
    }

    public StoxioCommandLineManager(List<CommandRunner> commandRunners, String commandPrefix, String headerText) {
        this.commandRunners = commandRunners;
        this.commandPrefix = StringUtils.defaultIfEmpty(commandPrefix, "");
        this.headerText = StringUtils.defaultIfEmpty(headerText, "");
        this.commandRunnerMap = commandRunners.stream().collect(Collectors.toMap(
                commandRunner -> commandRunner.getCommandSpecification().getFullName(),
                commandRunner -> commandRunner,
                (existing, replacement) -> {
                    throw new IllegalArgumentException("Duplicate command name: " + existing.getCommandSpecification().getFullName());
                }
        ));
    }

    private CommandSpec root;
    private CommandLine commandLine;
    private CommandTree commandTree;

    private void init() {
        root = CommandSpec.create();
        root.usageMessage()
                .header(headerText)
                .description("Stoxio command line interface provides a set of commands to manage and interact with Stoxio application.");

        CommandSpec helpCommand = CommandSpec.create()
                .helpCommand(true);
        PicocliHelper.appendHelpOption(helpCommand);
        PicocliHelper.setCommandGroup(helpCommand, CommandGroups.COMMON);
        helpCommand.usageMessage()
                .header("Display help information for commands")
                .description(CommonOptions.HELP.getDescription());
        root.addSubcommand("help", helpCommand);

        CommandSpec versionCommand = CommandSpec.create();
        PicocliHelper.appendHelpOption(versionCommand);
        PicocliHelper.setCommandGroup(versionCommand, CommandGroups.COMMON);
        versionCommand.usageMessage()
                .header("Display version and build information")
                .description(CommonOptions.VERSION.getDescription());
        root.addSubcommand("version", versionCommand);

        registerCommands(root);

        CommandSpec standardOptions = CommandSpec.create()
                .addOption(OptionSpec.builder("-v", "--version")
                        .description(CommonOptions.VERSION.getDescription())
                        .versionHelp(true)
                        .paramLabel(HelpRenderer.NO_PARAM)
                        .defaultValue(null)
                        .build()
                );
        PicocliHelper.appendHelpOption(standardOptions);
        root.name("").addMixin("standardOptions", standardOptions);
        commandLine = new CommandLine(root)
                .setCaseInsensitiveEnumValuesAllowed(true)
                .setUnmatchedArgumentsAllowed(true);

        commandTree = PicocliCommandTree.of(root);
        commandRunnerMap.put("", helpCommandRunner);
    }

    @Override
    public int execute(String[] args) {
        init();
        commandLine.setUnmatchedArgumentsAllowed(true);
        CommandLine.ParseResult parseResult = commandLine.parseArgs(args);
        CommandRunner commandRunner = findCommandRunner(parseResult);
        ParsedCommandRunContext context = buildParsedCommandRunContext(parseResult);
        try {
            return commandRunner.runCommand(context);
        } catch (CommandLineRuntimeException e) {
            context.getPrintStream().println(e.getMessage());
            return -1;
        }
    }

    private ParsedCommandRunContext buildParsedCommandRunContext(CommandLine.ParseResult parseResult) {
        String[] rawArgs = parseResult.originalArgs().toArray(new String[0]);
        Map<String, Object> arguments = new HashMap<>();
        CommandLine.ParseResult current = parseResult;
        String command = null;
        while (current != null) {
            for (OptionSpec matchedOption : current.matchedOptions()) {
                Object value = matchedOption.getValue();
                for (String name : matchedOption.names()) {
                    arguments.put(name, value);
                }
            }
            command = current.commandSpec().qualifiedName().trim();
            current = current.subcommand();
        }
        return new ParsedCommandRunContext(command.split(" "), rawArgs, arguments);
    }

    private CommandRunner findCommandRunner(CommandLine.ParseResult parseResult) {
        if (isVersionRequested(parseResult) || isCommandOf(parseResult, "version", false)) {
            return new VersionCommandRunner();
        }
        if (isHelpRequested(parseResult) || isCommandOf(parseResult, "help", true)) {
            return helpCommandRunner;
        }

        return getCommandRunner(parseResult);
    }

    private boolean isVersionRequested(CommandLine.ParseResult parseResult) {
        if (parseResult.isVersionHelpRequested()) {
            return true;
        }
        if (parseResult.hasSubcommand()) {
            return isVersionRequested(parseResult.subcommand());
        }
        return false;
    }

    private boolean isHelpRequested(CommandLine.ParseResult parseResult) {
        if (parseResult.isUsageHelpRequested()) {
            return true;
        }
        if (parseResult.hasSubcommand()) {
            return isHelpRequested(parseResult.subcommand());
        }
        return false;
    }

    private boolean isCommandOf(CommandLine.ParseResult parseResult, String commandName, boolean startWith) {
        if (startWith) {
            if (Strings.CI.startsWith(parseResult.commandSpec().qualifiedName().trim(), commandName)) {
                return true;
            }
        } else {
            if (Strings.CI.equals(parseResult.commandSpec().qualifiedName().trim(), commandName)) {
                return true;
            }
        }
        if (parseResult.hasSubcommand()) {
            return isCommandOf(parseResult.subcommand(), commandName, startWith);
        }
        return false;
    }

    private void registerCommands(CommandSpec root) {
        List<CommandRunner> sortByName = commandRunners
                .stream()
                .sorted(Comparator.comparing(commandRunner -> commandRunner.getCommandSpecification().getFullName()))
                .toList();
        for (CommandRunner commandRunner : sortByName) {
            addChildCommands(root, commandRunner);
        }
    }

    private void addChildCommands(CommandSpec root, CommandRunner child) {
        String[] parts = child.getCommandSpecification().getFullName().split(" ");
        CommandSpec current = root;

        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (StringUtils.isBlank(part)) {
                throw new IllegalArgumentException("Command part cannot be blank: " + String.join(" ", parts));
            }
            if (i == parts.length - 1) {
                if (current.name().equals(part)) {
                    return;
                }
                CommandSpecification commandSpecification = child.getCommandSpecification();
                CommandSpec commandSpec = PicocliHelper.from(commandSpecification);
                current.addSubcommand(commandSpec.name(), commandSpec);
                return;
            }
            CommandSpec prev = current;
            current = current.subcommandsCaseInsensitive(false)
                    .subcommands()
                    .values()
                    .stream()
                    .filter(c -> c.getCommandName().equals(part))
                    .findFirst()
                    .map(CommandLine::getCommandSpec)
                    .orElse(null);
            if (current == null) {
                CommandSpec newChild = CommandSpec.create().name(part);
                String commandToThisPart = StringUtils.join(parts, " ", 0, i + 1);
                newChild.usageMessage()
                        .header("Command Group: " + commandToThisPart)
                        .description("Manage " + commandToThisPart + " operations. " +
                                "Use this command to see available subcommands and their descriptions.");
                PicocliHelper.appendHelpOption(newChild);
                String group = Character.toUpperCase(part.charAt(0)) + part.substring(1) + " Commands";
                PicocliHelper.setCommandGroup(newChild, group);
                commandRunnerMap.put(commandToThisPart, helpCommandRunner);
                prev.addSubcommand(newChild.name(), newChild);
                current = newChild;
            }
        }
    }

    private CommandRunner getCommandRunner(CommandLine.ParseResult parseResult) {
        if (!parseResult.hasSubcommand()) {
            return getCommandRunner(parseResult.commandSpec()
                    .qualifiedName().trim());
        }
        return getCommandRunner(parseResult.subcommand());
    }

    private CommandRunner getCommandRunner(String commandName) {
        CommandRunner commandRunner = commandRunnerMap.get(commandName);
        if (commandRunner == null) {
            throw new CommandLineRuntimeException("Unknown command: " + commandName);
        }
        return commandRunner;
    }

    private static class VersionCommandRunner implements CommandRunner {
        @Override
        public int runCommand(CommandRunContext context) {
            context.getPrintStream().print(Version.formatVersion());
            return 0;
        }

        @Override
        public CommandSpecification getCommandSpecification() {
            return SimpleCommandSpecification.builder()
                    .build();
        }
    }

    private final HelpCommandRunner helpCommandRunner = new HelpCommandRunner();

    private class HelpCommandRunner implements CommandRunner {
        @Override
        public int runCommand(CommandRunContext context) {
            HelpRenderer helpRenderer = new HelpRenderer(commandTree, commandPrefix, headerText);
            AttributedString help = helpRenderer.getHelp(processCommand(context));
            context.getPrintStream().println(help);
            return 0;
        }

        private String[] processCommand(CommandRunContext context) {
            String[] command = context.getCommand();
            if (command == null || command.length == 0) {
                return new String[]{};
            }
            List<String> arguments = new ArrayList<>();
            String[] rawArgs = context.getRawArgs();
            for (int i = 0; i < rawArgs.length; i++) {
                String arg = rawArgs[i].trim();
                if (i == 0 && arg.equals("help")) {
                    continue;
                }
                if (arg.startsWith("-")) {
                    break;
                }
                arguments.add(arg);
            }
            return arguments.toArray(new String[0]);
        }

        @Override
        public CommandSpecification getCommandSpecification() {
            return SimpleCommandSpecification.builder()
                    .build();
        }
    }
}
