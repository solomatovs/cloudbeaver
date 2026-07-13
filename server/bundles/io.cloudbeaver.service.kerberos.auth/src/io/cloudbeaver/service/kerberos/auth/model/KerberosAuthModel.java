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

    /** Connection auth property: whether to use S4U delegation (true) or connect as the account. */
    public static final String PROP_DELEGATE = "krb.delegate";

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
        credentials.setUserPassword(configuration.getUserPassword());
        credentials.setDelegate(CommonUtils.getBoolean(configuration.getAuthProperty(PROP_DELEGATE), true));
        return credentials;
    }

    @Override
    public void saveCredentials(
        @NotNull DBPDataSourceContainer dataSource,
        @NotNull DBPConnectionConfiguration configuration,
        @NotNull KerberosCredentials credentials
    ) {
        configuration.setUserName(credentials.getUserName());
        configuration.setUserPassword(credentials.getUserPassword());
        configuration.setAuthProperty(PROP_DELEGATE, String.valueOf(credentials.isDelegate()));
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
        if (delegation != null && delegation.error != null) {
            // Delegation was requested but S4U failed (e.g. the connection's account is not
            // trusted for constrained delegation in AD). Surface the real reason instead of a
            // downstream driver/SCRAM error (the exception from provideAuthParameters was
            // swallowed by WebSession).
            throw new DBException("Kerberos delegation failed for account '" + delegation.principal
                + "': " + delegation.error + ". Check the account's password, and that it is trusted "
                + "for constrained delegation (S4U2Self/S4U2Proxy) to the database SPN in AD.");
        }
        if (delegation != null) {
            // Delegated identity supplied by the Kerberos web session (the normal open path
            // and Test on session-owned connections).
            subject = delegation.subject;
            principal = delegation.principal;
            log.debug("Kerberos: using DELEGATED subject for '" + principal + "'");
        } else {
            // No delegated identity — delegation is off, or this is a Test / non-Kerberos
            // session where the logged-in identity isn't available. Log in directly as the
            // configured account and connect as it; whatever the database returns (including a
            // GSS/SCRAM rejection when that account has no DB access) surfaces to the user as-is.
            principal = credentials.getUserName();
            if (CommonUtils.isEmpty(principal)) {
                throw new DBException("Kerberos principal (user name) is not specified");
            }
            String password = credentials.getUserPassword();
            if (CommonUtils.isEmpty(password)) {
                throw new DBException("Kerberos password is not specified");
            }
            log.debug("Kerberos: no delegated identity, connecting as account '" + principal + "'");
            subject = KerberosLogin.loginFromPassword(principal, password, true);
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
