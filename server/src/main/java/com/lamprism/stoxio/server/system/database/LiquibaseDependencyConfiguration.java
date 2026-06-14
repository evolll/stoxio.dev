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

package com.lamprism.stoxio.server.system.database;

import org.springframework.boot.jpa.autoconfigure.EntityManagerFactoryDependsOnPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Forces every {@code EntityManagerFactory} to be created after the custom {@code springLiquibase}
 * bean has run its migrations.
 *
 * <p>Spring Boot's own {@code LiquibaseAutoConfiguration} normally registers this dependency, but
 * the application replaces it with a custom {@link LiquibaseInitializeConfiguration#springLiquibase}
 * bean, which bypasses that wiring. Without this, a JPA repository (e.g. the config system's
 * SystemConfigRepository) can be initialized and queried before the schema exists, failing with
 * "relation does not exist" on a fresh database.
 *
 * @author RollW
 */
@Configuration
public class LiquibaseDependencyConfiguration {

    /**
     * Must be {@code static}: it is a {@code BeanFactoryPostProcessor}, which has to be instantiated
     * early, before regular bean configuration, to influence dependency ordering.
     */
    @Bean
    public static EntityManagerFactoryDependsOnPostProcessor liquibaseEntityManagerFactoryDependsOnPostProcessor() {
        return new EntityManagerFactoryDependsOnPostProcessor("springLiquibase");
    }
}
