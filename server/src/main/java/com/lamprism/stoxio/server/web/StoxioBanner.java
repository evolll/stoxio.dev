/*
 * Copyright (C) 2023 RollW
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

package com.lamprism.stoxio.server.web;

import com.lamprism.stoxio.server.Version;
import org.springframework.boot.Banner;
import org.springframework.boot.ansi.AnsiColor;
import org.springframework.boot.ansi.AnsiOutput;
import org.springframework.boot.ansi.AnsiStyle;
import org.springframework.core.env.Environment;

import java.io.PrintStream;

/**
 * @author RollW
 */
public class StoxioBanner implements Banner {

    private static final String BANNER = """
            
            
             ░▒▓███████▓▒░▒▓████████▓▒░▒▓██████▓▒░░▒▓█▓▒░░▒▓█▓▒░▒▓█▓▒░░▒▓██████▓▒░ \s
            ░▒▓█▓▒░         ░▒▓█▓▒░  ░▒▓█▓▒░░▒▓█▓▒░▒▓█▓▒░░▒▓█▓▒░▒▓█▓▒░▒▓█▓▒░░▒▓█▓▒░\s
            ░▒▓█▓▒░         ░▒▓█▓▒░  ░▒▓█▓▒░░▒▓█▓▒░▒▓█▓▒░░▒▓█▓▒░▒▓█▓▒░▒▓█▓▒░░▒▓█▓▒░\s
             ░▒▓██████▓▒░   ░▒▓█▓▒░  ░▒▓█▓▒░░▒▓█▓▒░░▒▓██████▓▒░░▒▓█▓▒░▒▓█▓▒░░▒▓█▓▒░\s
                   ░▒▓█▓▒░  ░▒▓█▓▒░  ░▒▓█▓▒░░▒▓█▓▒░▒▓█▓▒░░▒▓█▓▒░▒▓█▓▒░▒▓█▓▒░░▒▓█▓▒░\s
                   ░▒▓█▓▒░  ░▒▓█▓▒░  ░▒▓█▓▒░░▒▓█▓▒░▒▓█▓▒░░▒▓█▓▒░▒▓█▓▒░▒▓█▓▒░░▒▓█▓▒░\s
            ░▒▓███████▓▒░   ░▒▓█▓▒░   ░▒▓██████▓▒░░▒▓█▓▒░░▒▓█▓▒░▒▓█▓▒░░▒▓██████▓▒░ \s
            
            """;

    private static final String STOXIO = "Stoxio";
    private static final String LICENSE = "Release under the Apache License, Version 2.0 (Apache-2.0)";
    private static final int STRAP_LINE_SIZE = LICENSE.length();

    @Override
    public void printBanner(Environment environment, Class<?> sourceClass, PrintStream printStream) {
        printCenteredBanner(printStream);
        String version = " (v" + Version.VERSION + ")";
        StringBuilder padding = new StringBuilder();
        while (padding.length() < STRAP_LINE_SIZE - (version.length() + STOXIO.length())) {
            padding.append(" ");
        }
        printStream.println(
                AnsiOutput.toString(
                        AnsiColor.YELLOW, STOXIO, AnsiColor.DEFAULT, padding.toString(),
                        AnsiStyle.FAINT, AnsiColor.GREEN, version, AnsiColor.DEFAULT
                )
        );
        printStream.println(LICENSE);
        printStream.println();
        printStream.print(Version.formatVersion());
    }

    private void printCenteredBanner(PrintStream printStream) {
        String[] lines = BANNER.split("\n");
        int maxLine = 0;
        for (String line : lines) {
            maxLine = Math.max(maxLine, line.length());
        }
        if (maxLine > STRAP_LINE_SIZE) {
            printStream.println(BANNER);
            return;
        }
        int padding = (STRAP_LINE_SIZE - maxLine) / 2;
        for (String line : lines) {
            for (int i = 0; i < padding; i++) {
                printStream.print(" ");
            }
            printStream.println(line);
        }
    }
}
