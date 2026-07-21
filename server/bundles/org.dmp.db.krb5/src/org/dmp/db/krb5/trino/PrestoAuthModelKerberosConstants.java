/*
 * Copyright 2025 DBeaver Corp.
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
package org.dmp.db.krb5.trino;

/**
 * Settings only the Presto/Trino family understands. The key names are the ones EE used, so
 * connections stay readable across both products.
 */
public interface PrestoAuthModelKerberosConstants {

    String SERVICE_NAME = "SERVICE_NAME";
    String USE_SSL_JKS = "USE_SSL_JKS";
    String SSL_JKS_PATH = "SSL_JKS_PATH";
    String SSL_JKS_PASSWORD = "SSL_JKS_PASSWORD";

    /** Trino's own default for {@code http-server.authentication.krb5.service-name}. */
    String DEFAULT_SERVICE_NAME = "trino";
}
