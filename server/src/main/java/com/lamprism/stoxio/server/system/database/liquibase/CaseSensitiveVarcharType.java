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

package com.lamprism.stoxio.server.system.database.liquibase;

import liquibase.database.Database;
import liquibase.database.core.MSSQLDatabase;
import liquibase.database.core.MySQLDatabase;
import liquibase.database.core.OracleDatabase;
import liquibase.database.core.PostgresDatabase;
import liquibase.database.core.SQLiteDatabase;
import liquibase.datatype.DataTypeInfo;
import liquibase.datatype.DatabaseDataType;
import liquibase.datatype.LiquibaseDataType;
import liquibase.datatype.core.VarcharType;

/**
 * Liquibase data type for case-sensitive VARCHAR columns.
 *
 * @author RollW
 */
@DataTypeInfo(
        name = "CSVARCHAR",
        aliases = {"csvarchar", "varchar_cs", "string_cs"},
        minParameters = 0,
        maxParameters = 1,
        priority = LiquibaseDataType.PRIORITY_DATABASE
)
public class CaseSensitiveVarcharType extends VarcharType {
    private static final String DEFAULT_LENGTH = "255";

    @Override
    public DatabaseDataType toDatabaseDataType(Database database) {
        String lengthDefinition = "(" + resolveLength() + ")";

        if (database instanceof PostgresDatabase) {
            return new DatabaseDataType("VARCHAR" + lengthDefinition + " COLLATE \"C\"");
        }
        if (database instanceof MySQLDatabase) {
            return new DatabaseDataType("VARCHAR" + lengthDefinition +
                    " CHARACTER SET utf8mb4 COLLATE utf8mb4_bin");
        }
        if (database instanceof MSSQLDatabase) {
            return new DatabaseDataType("NVARCHAR" + lengthDefinition + " COLLATE Latin1_General_100_BIN2");
        }
        if (database instanceof SQLiteDatabase) {
            return new DatabaseDataType("VARCHAR" + lengthDefinition + " COLLATE BINARY");
        }
        if (database instanceof OracleDatabase) {
            return new DatabaseDataType("VARCHAR2" + lengthDefinition + " COLLATE BINARY");
        }

        return super.toDatabaseDataType(database);
    }

    private String resolveLength() {
        Object[] parameters = getParameters();
        if (parameters == null || parameters.length == 0 || parameters[0] == null) {
            return DEFAULT_LENGTH;
        }

        String length = parameters[0].toString().trim();
        if (length.isEmpty()) {
            return DEFAULT_LENGTH;
        }

        return length;
    }
}
