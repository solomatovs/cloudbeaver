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
package io.cloudbeaver.service.kerberos.auth.model;

import io.cloudbeaver.service.kerberos.auth.KerberosDelegationContext;
import io.cloudbeaver.service.kerberos.auth.KerberosLogin;
import org.jkiss.code.NotNull;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBConstants;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.access.DBAAuthModel;
import org.jkiss.dbeaver.model.connection.DBPConnectionConfiguration;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.utils.CommonUtils;

import javax.security.auth.Subject;
import java.util.Properties;

/**
 * Kerberos/GSSAPI DB auth model.
 * Phase 1: logs in from a keytab as a fixed principal and opens the JDBC
 * connection under that Subject (JDBCConnectionOpener does Subject.doAs because
 * KerberosCredentials implements DBAAuthSubjectCredentials).
 * Phase 3 injects a delegated (S4U) subject instead — see the kerberos-delegation dossier.
 */
public class KerberosAuthModel implements DBAAuthModel<KerberosCredentials> {

    public static final String ID = "kerberos_gssapi";

    /** Connection auth property: path to the keytab (fixed-principal mode). */
    public static final String PROP_KEYTAB = "krb.keytab";

    /** Runtime attribute carrying a delegated Subject from the web session (phase 3). */
    public static final String ATTR_DELEGATED_SUBJECT = "kerberos.delegated-subject";

    private static final Log log = Log.getLog(KerberosAuthModel.class);

    @NotNull
    @Override
    public KerberosCredentials createCredentials() {
        return new KerberosCredentials();
    }

    @NotNull
    @Override
    public KerberosCredentials loadCredentials(
        @NotNull DBPDataSourceContainer dataSource,
        @NotNull DBPConnectionConfiguration configuration
    ) {
        KerberosCredentials credentials = createCredentials();
        credentials.setUserName(configuration.getUserName());
        credentials.setKeytabPath(configuration.getAuthProperty(PROP_KEYTAB));
        return credentials;
    }

    @Override
    public void saveCredentials(
        @NotNull DBPDataSourceContainer dataSource,
        @NotNull DBPConnectionConfiguration configuration,
        @NotNull KerberosCredentials credentials
    ) {
        configuration.setUserName(credentials.getUserName());
        configuration.setAuthProperty(PROP_KEYTAB, credentials.getKeytabPath());
    }

    @Override
    public Object initAuthentication(
        @NotNull DBRProgressMonitor monitor,
        @NotNull DBPDataSource dataSource,
        @NotNull KerberosCredentials credentials,
        @NotNull DBPConnectionConfiguration configuration,
        @NotNull Properties connProperties
    ) throws DBException {
        Subject subject;
        String principal;
        KerberosDelegationContext.Delegation delegation =
            KerberosDelegationContext.get(dataSource.getContainer().getId());
        if (delegation != null) {
            // Delegated identity supplied by the Kerberos web session (phase 3)
            subject = delegation.subject;
            principal = delegation.principal;
            log.debug("Kerberos: using DELEGATED subject for '" + principal + "'");
        } else {
            // Fixed-principal mode: log in from the configured keytab
            principal = credentials.getUserName();
            if (CommonUtils.isEmpty(principal)) {
                throw new DBException("Kerberos principal (user name) is not specified");
            }
            String keytab = credentials.getKeytabPath();
            if (CommonUtils.isEmpty(keytab)) {
                throw new DBException("Kerberos keytab path is not specified (auth property '" + PROP_KEYTAB + "')");
            }
            subject = KerberosLogin.loginFromKeytab(principal, keytab, true);
        }
        credentials.setUserName(principal);
        credentials.setAuthSubject(subject);

        collectConnectionProperties(dataSource.getContainer(), credentials, configuration, connProperties, true);
        return credentials;
    }

    @Override
    public void collectConnectionProperties(
        @NotNull DBPDataSourceContainer dataSourceContainer,
        @NotNull KerberosCredentials credentials,
        @NotNull DBPConnectionConfiguration configuration,
        @NotNull Properties connProps,
        boolean collectSecuredProps
    ) {
        String principal = credentials.getUserName();
        if (!CommonUtils.isEmpty(principal)) {
            connProps.put(DBConstants.DATA_SOURCE_PROPERTY_USER, KerberosLogin.shortName(principal));
        }
        String providerId = dataSourceContainer.getDriver().getProviderId();
        if ("postgresql".equals(providerId)) {
            // Force GSSAPI and make pgjdbc use the ambient Subject from Subject.doAs
            // instead of running its own JAAS login
            connProps.putIfAbsent("gsslib", "gssapi");
            connProps.putIfAbsent("jaasLogin", "false");
        }
    }

    @Override
    public void endAuthentication(
        @NotNull DBPDataSourceContainer dataSource,
        @NotNull DBPConnectionConfiguration configuration,
        @NotNull Properties connProperties
    ) {
    }

    @Override
    public void refreshCredentials(
        @NotNull DBRProgressMonitor monitor,
        @NotNull DBPDataSourceContainer dataSource,
        @NotNull DBPConnectionConfiguration configuration,
        @NotNull KerberosCredentials credentials
    ) throws DBException {
    }
}
