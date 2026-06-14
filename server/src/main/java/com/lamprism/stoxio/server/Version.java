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

package com.lamprism.stoxio.server;

/**
 * @author RollW
 */
public class Version {
    public static final String VERSION = "2.0.0-dev";
    public static final String GIT = "https://github.com/";
    public static final String JAVA_VERSION = System.getProperty("java.version");
    public static final String JAVA_RUNTIME_NAME = System.getProperty("java.runtime.name");
    public static final String JAVA_RUNTIME_VERSION = System.getProperty("java.runtime.version");
    public static final String JAVA_VM_NAME = System.getProperty("java.vm.name");
    public static final String JAVA_VM_VERSION = System.getProperty("java.vm.version");

    private Version() {
    }

    public static String formatVersion() {
        return "Stoxio version " + VERSION + "\n"
                + GIT + "\n"
                + "=======================\n"
                + "Running on    : java version \"" + JAVA_VERSION + "\"\n"
                + "                " + JAVA_RUNTIME_NAME + " (build " + JAVA_RUNTIME_VERSION + ")\n"
                + "                " + JAVA_VM_NAME + " (build " + JAVA_VM_VERSION + ")\n"
                + "=======================\n"
                + "Powered by Stoxio";
    }
}
