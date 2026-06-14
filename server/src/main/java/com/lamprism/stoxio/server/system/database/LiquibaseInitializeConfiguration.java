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

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.Scope;
import liquibase.changelog.ChangeLogHistoryService;
import liquibase.changelog.ChangeLogHistoryServiceFactory;
import liquibase.changelog.ChangeSet;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.integration.spring.SpringLiquibase;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;

/**
 * Liquibase initialization configuration for database migration management.
 *
 * @author RollW
 */
@Configuration
public class LiquibaseInitializeConfiguration {
    private static final Logger logger = LoggerFactory.getLogger(LiquibaseInitializeConfiguration.class);

    private static final String CHANGELOG_PATH = "classpath:db/changelog.yaml";
    private static final String BASELINE_CHANGELOG_PATH_PREFIX = "db/baseline/";

    private static final String BASELINE_CONTEXT = "baseline";
    private static final String INCREMENTAL_CONTEXT = "incremental";

    /**
     * Business tables to check for legacy migration detection.
     * Use lowercase names for cross-database compatibility.
     */
    private static final List<String> BUSINESS_TABLES = List.of("user");

    @Bean
    public SpringLiquibase springLiquibase(DataSource dataSource) throws Exception {
        logger.info("Initializing Liquibase database migration...");

        DatabaseStatus status = detectDatabaseStatus(dataSource);
        logger.info("Detected database status: {}", status);

        if (status == DatabaseStatus.LEGACY_MIGRATION) {
            handleLegacyMigrationSync(dataSource);
            throw new IllegalStateException(
                    "Legacy database detected without Liquibase tracking. Auto marked all changeSets as executed. " +
                            "You need to manually check the database schemas and ensure everything is correct, then restart the application."
            );
        }

        SpringLiquibase liquibase = createSpringLiquibase(dataSource);
        configureLiquibaseByStatus(liquibase, status);

        switch (status) {
            case NEW_INSTALL -> handleNewInstallationSync(dataSource, liquibase);
            case NORMAL_UPGRADE -> handleNormalUpgradeSync(dataSource);
        }

        return liquibase;
    }

    private SpringLiquibase createSpringLiquibase(DataSource dataSource) {
        SpringLiquibase liquibase = new SpringLiquibase();
        liquibase.setDataSource(dataSource);
        liquibase.setChangeLog(CHANGELOG_PATH);
        liquibase.setShouldRun(true);
        // Use lowercase table names to avoid cross-database case sensitivity issues
        liquibase.setDatabaseChangeLogTable("databasechangelog");
        liquibase.setDatabaseChangeLogLockTable("databasechangeloglock");
        return liquibase;
    }

    private void configureLiquibaseByStatus(SpringLiquibase liquibase, DatabaseStatus status) {
        switch (status) {
            case NEW_INSTALL -> configureForNewInstallation(liquibase);
            case NORMAL_UPGRADE -> configureForNormalUpgrade(liquibase);
        }
    }

    private void configureForNewInstallation(SpringLiquibase liquibase) {
        logger.info("Configuring for NEW INSTALLATION: will execute baseline schema only.");
        liquibase.setContexts(BASELINE_CONTEXT);
    }

    private void configureForNormalUpgrade(SpringLiquibase liquibase) {
        logger.info("Configuring for NORMAL UPGRADE: will execute incremental changesets.");
        liquibase.setContexts(INCREMENTAL_CONTEXT);
    }

    private void handleNewInstallationSync(DataSource dataSource, SpringLiquibase springLiquibase) throws Exception {
        logger.info("New installation detected: syncing incremental changeSets after baseline execution...");

        springLiquibase.afterPropertiesSet();

        try (Connection connection = dataSource.getConnection()) {
            Database database = DatabaseFactory.getInstance()
                    .findCorrectDatabaseImplementation(new JdbcConnection(connection));

            Liquibase liquibase = new Liquibase(
                    CHANGELOG_PATH.replace("classpath:", ""),
                    new ClassLoaderResourceAccessor(),
                    database
            );

            syncChangeSetsByContext(liquibase, INCREMENTAL_CONTEXT);

            logger.info("New installation sync completed: incremental changeSets marked as executed, " +
                    "only future incremental changeSets will be applied on upgrades.");
        }
    }

    private void handleNormalUpgradeSync(DataSource dataSource) throws Exception {
        logger.info("Normal upgrade detected: refreshing mutable baseline checksums and syncing baseline changeSets...");

        try (Connection connection = dataSource.getConnection()) {
            Database database = DatabaseFactory.getInstance()
                    .findCorrectDatabaseImplementation(new JdbcConnection(connection));

            Liquibase liquibase = new Liquibase(
                    CHANGELOG_PATH.replace("classpath:", ""),
                    new ClassLoaderResourceAccessor(),
                    database
            );

            refreshMutableBaselineChecksums(liquibase, database);
            syncChangeSetsByContext(liquibase, BASELINE_CONTEXT);
            logger.info("Normal upgrade sync completed: baseline changeSets marked as executed, " +
                    "future incremental changeSets will be applied on upgrades.");
        }
    }

    private void refreshMutableBaselineChecksums(Liquibase liquibase, Database database) throws Exception {
        ChangeLogHistoryService changeLogHistoryService = Scope.getCurrentScope()
                .getSingleton(ChangeLogHistoryServiceFactory.class)
                .getChangeLogService(database);
        int refreshedChecksums = 0;

        for (ChangeSet changeSet : liquibase.getDatabaseChangeLog().getChangeSets()) {
            if (!isMutableBaselineChangeSet(changeSet)) {
                continue;
            }

            ChangeSet.RunStatus runStatus = database.getRunStatus(changeSet);
            if (runStatus == ChangeSet.RunStatus.INVALID_MD5SUM || runStatus == ChangeSet.RunStatus.RUN_AGAIN) {
                changeLogHistoryService.replaceChecksum(changeSet);
                refreshedChecksums++;
                logger.info("Refreshed checksum for mutable baseline changeset {}::{}::{}",
                        changeSet.getFilePath(), changeSet.getId(), changeSet.getAuthor());
            }
        }

        if (refreshedChecksums > 0) {
            logger.info("Refreshed {} mutable baseline checksum(s) before Liquibase validation.", refreshedChecksums);
        }
    }

    private boolean isMutableBaselineChangeSet(ChangeSet changeSet) {
        return hasBaselinePath(changeSet.getFilePath())
                || hasBaselinePath(changeSet.getStoredFilePath())
                || hasBaselineContext(changeSet);
    }

    private boolean hasBaselinePath(String filePath) {
        if (filePath == null) {
            return false;
        }

        String normalizedPath = filePath.replace('\\', '/');
        if (normalizedPath.startsWith("classpath:")) {
            normalizedPath = normalizedPath.substring("classpath:".length());
        }

        return normalizedPath.startsWith(BASELINE_CHANGELOG_PATH_PREFIX)
                || normalizedPath.contains("/" + BASELINE_CHANGELOG_PATH_PREFIX);
    }

    private boolean hasBaselineContext(ChangeSet changeSet) {
        if (changeSet.getContextFilter() == null) {
            return false;
        }

        return changeSet.getContextFilter().toString().toLowerCase(Locale.ROOT).contains(BASELINE_CONTEXT);
    }

    private void handleLegacyMigrationSync(DataSource dataSource) throws Exception {
        logger.info("Legacy migration detected: syncing baseline changeSets...");

        try (Connection connection = dataSource.getConnection()) {
            Database database = DatabaseFactory.getInstance()
                    .findCorrectDatabaseImplementation(new JdbcConnection(connection));

            Liquibase liquibase = new Liquibase(
                    CHANGELOG_PATH.replace("classpath:", ""),
                    new ClassLoaderResourceAccessor(),
                    database
            );

            syncChangeSetsByContext(liquibase, BASELINE_CONTEXT);
            syncChangeSetsByContext(liquibase, INCREMENTAL_CONTEXT);

            logger.info("Legacy migration sync completed: baseline changeSets marked as executed, " +
                    "future incremental changeSets will be applied on upgrades.");
        }
    }

    private void syncChangeSetsByContext(Liquibase liquibase, String context) throws Exception {
        Contexts contexts = new Contexts(context);
        LabelExpression labelExpression = new LabelExpression();
        liquibase.changeLogSync(contexts, labelExpression);
        logger.debug("Synced changeSets for context: {}", context);
    }

    private DatabaseStatus detectDatabaseStatus(DataSource dataSource) throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            boolean hasLiquibaseTable = tableExists(conn, "databasechangelog");
            boolean hasBusinessTables = hasAnyBusinessTable(conn);

            if (!hasLiquibaseTable && !hasBusinessTables) {
                return DatabaseStatus.NEW_INSTALL;
            }
            if (hasBusinessTables && !hasLiquibaseTable) {
                return DatabaseStatus.LEGACY_MIGRATION;
            }
            return DatabaseStatus.NORMAL_UPGRADE;
        }
    }

    private boolean tableExists(Connection connection, String tableName) throws SQLException {
        DatabaseMetaData metaData = connection.getMetaData();
        String catalog = connection.getCatalog();
        try (ResultSet rs = metaData.getTables(catalog, null, tableName, new String[]{"TABLE"})) {
            return rs.next();
        }
    }

    private boolean hasAnyBusinessTable(Connection connection) throws SQLException {
        for (String table : BUSINESS_TABLES) {
            if (tableExists(connection, table)) {
                logger.debug("Found existing business table: {}", table);
                return true;
            }
        }
        return false;
    }

    enum DatabaseStatus {
        NEW_INSTALL,
        NORMAL_UPGRADE,
        LEGACY_MIGRATION
    }
}
