/*
 * DBeaver - Universal Database Manager
 * Copyright (C) 2010-2026 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.dmp.sm.permissions;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Port of EE CB_GLOBAL_PERMISSIONS_DEFAULTS / CB_GLOBAL_PERMISSIONS DDL (schema CB_EE).
 * <p>
 * Uses {@code Connection.prepareStatement()} deliberately — only {@code PreparedStatement}
 * is intercepted by {@code InternalProxyConnection} to substitute {@code {table_prefix}}.
 * Plain {@code Statement.execute()} would bypass the proxy and create tables with the
 * literal string "{table_prefix}" as part of the table name.
 */
public class DmpGlobalPermissionsSchema {

    public static void ensureSchema(Connection dbCon) throws SQLException {
        try (var stmt = dbCon.prepareStatement(
            "CREATE TABLE IF NOT EXISTS {table_prefix}CB_GLOBAL_PERMISSIONS_DEFAULTS (\n" +
            "    PERMISSION_ID      VARCHAR(64)  NOT NULL,\n" +
            "    ENABLED_BY_DEFAULT CHAR(1)      NOT NULL,\n" +
            "    GRANTED_BY         VARCHAR(128) NOT NULL,\n" +
            "    GRANT_TIME         TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL,\n" +
            "    DELETED            CHAR(1)      DEFAULT 'N' NOT NULL,\n" +
            "    PRIMARY KEY (PERMISSION_ID) )"
        )) { stmt.execute(); }
        try (var stmt = dbCon.prepareStatement(
            "CREATE TABLE IF NOT EXISTS {table_prefix}CB_GLOBAL_PERMISSIONS (\n" +
            "    SUBJECT_ID    VARCHAR(128) NOT NULL,\n" +
            "    PERMISSION_ID VARCHAR(64)  NOT NULL,\n" +
            "    IS_ENABLED    CHAR(1)      NOT NULL,\n" +
            "    GRANTED_BY    VARCHAR(128) NOT NULL,\n" +
            "    GRANT_TIME    TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL,\n" +
            "    PRIMARY KEY (SUBJECT_ID, PERMISSION_ID),\n" +
            "    FOREIGN KEY (SUBJECT_ID) REFERENCES {table_prefix}CB_AUTH_SUBJECT (SUBJECT_ID) ON DELETE CASCADE )"
        )) { stmt.execute(); }
    }
}
