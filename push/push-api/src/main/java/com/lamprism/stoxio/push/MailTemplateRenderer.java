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

package com.lamprism.stoxio.push;

import space.lingu.NonNull;
import space.lingu.Nullable;

import java.util.Map;

/**
 * Fills the named tokens in an email template or subject. Templates carry readable placeholders like
 * {@code __SITE_NAME__} and {@code __USERNAME__} which are replaced by a plain string scan. Unlike
 * {@link java.text.MessageFormat}, this needs no brace escaping, so the CSS braces in an HTML email
 * body stay intact, and the placeholders read as their meaning rather than positional indices.
 *
 * @author RollW
 */
public final class MailTemplateRenderer {
    private MailTemplateRenderer() {
    }

    /**
     * Replaces every {@code __KEY__} occurrence in [template] with its mapped value. A null value is
     * treated as the empty string. Keys absent from [tokens] are left untouched.
     *
     * @param template the template text containing {@code __KEY__} placeholders.
     * @param tokens   placeholder name (without the surrounding underscores) to replacement value.
     * @return the rendered text.
     */
    @NonNull
    public static String render(@NonNull String template, @NonNull Map<String, String> tokens) {
        String result = template;
        for (Map.Entry<String, String> entry : tokens.entrySet()) {
            String placeholder = "__" + entry.getKey() + "__";
            String value = entry.getValue() == null ? "" : entry.getValue();
            result = result.replace(placeholder, value);
        }
        return result;
    }
}
