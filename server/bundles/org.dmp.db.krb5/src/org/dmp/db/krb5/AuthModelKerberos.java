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
package org.dmp.db.krb5;

import com.sun.security.auth.module.Krb5LoginModule;
import org.apache.kerby.kerberos.kerb.KrbException;
import org.apache.kerby.kerberos.kerb.client.KrbClient;
import org.apache.kerby.kerberos.kerb.client.KrbConfig;
import org.apache.kerby.kerberos.kerb.type.ticket.TgtTicket;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.connection.DBPConnectionConfiguration;
import org.jkiss.dbeaver.model.exec.DBCException;
import org.jkiss.dbeaver.model.impl.auth.AuthModelDatabaseNative;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.runtime.DBWorkbench;
import org.jkiss.utils.CommonUtils;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.security.PrivilegedActionException;
import java.security.PrivilegedExceptionAction;
import java.util.HashMap;
import java.util.Properties;
import javax.security.auth.Subject;
import javax.security.auth.login.Configuration;
import javax.security.auth.login.LoginException;
import org.ietf.jgss.GSSCredential;
import org.ietf.jgss.GSSManager;
import org.ietf.jgss.GSSName;
import org.ietf.jgss.Oid;

/**
 * Base Kerberos auth model: obtains the TGT into a per-connection ccache and binds the
 * connection's identity according to {@link IdentityBinding}.
 * <p>
 * As the UNIVERSAL model (auth model id {@code krb5}, any driver with the {@code krb5.enabled}
 * parameter) it stays in {@link IdentityBinding#GLOBAL_JAAS} — arbitrary drivers cannot be
 * assumed to take a Subject or a credential. KNOWN LIMITATION: concurrent Kerberos connections
 * of such drivers race on the JVM-global JAAS configuration (multiuser scenarios S1/S2,
 * docs/dmp/kerberos-multiuser/analysis.md); every driver-specific model in this bundle has
 * moved to an isolated binding. Before wiring a new driver through the universal model, check
 * whether the driver can take {@code Subject.doAs} (then override {@code isUseAuthSubject}) or
 * an explicit credential (then override {@code getIdentityBinding}).
 */
public class AuthModelKerberos
    extends AuthModelDatabaseNative<AuthModelKerberosCredentials>
    implements AuthModelKerberosConstants {

    private static final String JAVA_SECURITY_KRB5_CONF = "java.security.krb5.conf";
    private static final String JAVA_SECURITY_AUTH_LOGIN_CONFIG = "java.security.auth.login.config";
    private static final String JAVA_SECURITY_KRB5_DEBUG = "sun.security.krb5.debug";
    private static final String JAVA_SECURITY_JGSS_DEBUG = "sun.security.jgss.debug";
    private static final String JAVA_SECURITY_AUTH_USESUBJECTCREDSONLY = "javax.security.auth.useSubjectCredsOnly";
    private static final Log log = Log.getLog(AuthModelKerberos.class);

    /**
     * How a connection's Kerberos identity is bound to the connection.
     * <p>
     * {@link #GLOBAL_JAAS} resolves the identity at USE time through the JVM-wide
     * {@link Configuration} singleton — whichever Kerberos connection authenticated last wins,
     * across ALL web users of the server. It exists only for drivers that cannot take a Subject
     * or a credential; every model that can must opt into one of the two isolated modes
     * (docs/dmp/kerberos-multiuser/analysis.md, scenarios S1/S2).
     */
    protected enum IdentityBinding {
        /** Generated JAAS file + {@code Configuration.refresh()}; identity is JVM-global. */
        GLOBAL_JAAS,
        /** Per-connection Subject; the driver connects inside {@code Subject.doAs}. */
        AUTH_SUBJECT,
        /**
         * Per-connection {@link GSSCredential} extracted from a per-connection Subject; the
         * global JAAS machinery is not touched at all. For consumers that generate tokens
         * themselves (ClickHouse SPNEGO) or accept a credential object (mssql-jdbc).
         */
        EXPLICIT_CREDENTIAL,
        /**
         * The driver handles Kerberos itself from per-connection properties (Trino:
         * {@code KerberosCredentialCachePath} + a PRIVATE JAAS {@code Configuration} built in
         * driver code — the 4-arg {@code LoginContext} constructor, verified by bytecode of
         * trino-jdbc 351 {@code SpnegoHandler}). The core model only obtains the TGT into the
         * per-connection ccache; no global state of any kind is written.
         */
        DRIVER_MANAGED
    }

    /** Kerberos 5 mechanism followed by SPNEGO: the initiator credential serves both. */
    private static final Oid[] INITIATOR_MECHS;

    static {
        try {
            INITIATOR_MECHS = new Oid[]{new Oid("1.2.840.113554.1.2.2"), new Oid("1.3.6.1.5.5.2")};
        } catch (Exception e) {
            throw new IllegalStateException("Invalid built-in GSS OID", e);
        }
    }

    @Override
    public AuthModelKerberosCredentials createCredentials() {
        AuthModelKerberosCredentials credentials = new AuthModelKerberosCredentials();
        credentials.setKrb5ConfPath(DEFAULT_KRB5_CONF);
        return credentials;
    }

    @Override
    public AuthModelKerberosCredentials loadCredentials(DBPDataSourceContainer dataSource, DBPConnectionConfiguration configuration) {
        AuthModelKerberosCredentials credentials = (AuthModelKerberosCredentials) super.loadCredentials(dataSource, configuration);
        credentials.setPrincipal(CommonUtils.toString(configuration.getAuthProperty(PRINCIPAL)));
        credentials.setKrbRealmName(parseRealm(credentials.getPrincipal()));
        // The database user name is deliberately NOT derived here: the form shows what is stored,
        // so clearing the field leaves it cleared instead of silently filling itself back in.
        credentials.setKrb5ConfPath(CommonUtils.toString(configuration.getAuthProperty(KRB5_CONF_PATH), DEFAULT_KRB5_CONF));
        credentials.setShowDebugInfo(CommonUtils.getBoolean(configuration.getAuthProperty(DEBUG), false));
        return credentials;
    }

    @Override
    public void saveCredentials(DBPDataSourceContainer dataSource, DBPConnectionConfiguration configuration, AuthModelKerberosCredentials credentials) {
        configuration.setAuthProperty(PRINCIPAL, credentials.getPrincipal());
        // Kept for readability of the stored configuration and for tooling that looks at it;
        // the realm always comes from the principal, it is never an input of its own.
        configuration.setAuthProperty(REALM, parseRealm(credentials.getPrincipal()));
        configuration.setAuthProperty(KRB5_CONF_PATH, credentials.getKrb5ConfPath());
        configuration.setAuthProperty(DEBUG, String.valueOf(credentials.isShowDebugInfo()));
        super.saveCredentials(dataSource, configuration, credentials);
    }

    @Override
    public Object initAuthentication(DBRProgressMonitor monitor, DBPDataSource dataSource, AuthModelKerberosCredentials credentials, DBPConnectionConfiguration configuration, Properties connProperties) throws DBException {
        try {
            initKerberos(monitor, dataSource, credentials);
        } catch (IOException e) {
            throw new DBCException("IO error", e);
        }
        return super.initAuthentication(monitor, dataSource, credentials, configuration, connProperties);
    }

    @Override
    protected boolean isUserNameNeeded(DBPDataSourceContainer dataSourceContainer) {
        return CommonUtils.getBoolean(dataSourceContainer.getDriver().getDriverParameter(PARAM_SEND_USER_TO_DATABASE), true);
    }

    @Override
    protected boolean isUserPasswordNeeded(DBPDataSourceContainer dataSourceContainer) {
        return CommonUtils.getBoolean(dataSourceContainer.getDriver().getDriverParameter(PARAM_SEND_PASSWORD_TO_DATABASE), true);
    }

    @Override
    public void endAuthentication(DBPDataSourceContainer dataSource, DBPConnectionConfiguration configuration, Properties connProperties) {
        System.clearProperty(JAVA_SECURITY_AUTH_LOGIN_CONFIG);
        // java.security.krb5.conf is left in place: drivers that re-authenticate per request
        // (Trino, ClickHouse) still need it long after the connection is open, and it now always
        // points at a file the user configured rather than at something generated per connect.
        super.endAuthentication(dataSource, configuration, connProperties);
    }

    private void initKerberos(DBRProgressMonitor monitor, DBPDataSource dataSource, AuthModelKerberosCredentials credentials) throws IOException, DBCException {
        IdentityBinding binding = getIdentityBinding(dataSource.getContainer());
        // The principal is the single source of both the Kerberos identity and the realm.
        String krb5User = credentials.getPrincipal();
        if (CommonUtils.isEmpty(krb5User)) {
            throw new DBCException("Principal must be specified as user@REALM");
        }
        String realm = parseRealm(krb5User);
        if (CommonUtils.isEmpty(realm)) {
            throw new DBCException("Principal must be specified as user@REALM, got '" + krb5User + "'");
        }
        credentials.setKrbRealmName(realm);
        applyDbUserName(credentials);
        monitor.subTask("Initialize Kerberos configuration");
        Path tempDir = DBWorkbench.getPlatform().getTempFolder(monitor, "krb5");
        Path credentialCacheFile = Files.createTempFile(tempDir, "krb5-", ".ccache", new FileAttribute[0]);
        credentialCacheFile.toFile().deleteOnExit();
        File ticketCacheFile = credentialCacheFile.toFile();
        credentials.setResolvedTicketCachePath(ticketCacheFile.getAbsolutePath());
        String krb5ConfPath = credentials.getKrb5ConfPath();
        if (CommonUtils.isEmpty(krb5ConfPath)) {
            throw new DBCException("Kerberos config path must be specified");
        }
        if (!Files.exists(Path.of(krb5ConfPath))) {
            throw new DBCException("Kerberos config file not found: " + krb5ConfPath);
        }
        validateKrb5ConfPath(krb5ConfPath);
        System.setProperty(JAVA_SECURITY_KRB5_CONF, krb5ConfPath);
        if (credentials.isShowDebugInfo()) {
            // JVM-wide by nature: one user turning this on floods the log for everyone.
            // Kept because it is the only way to diagnose a failing handshake over the web.
            System.setProperty(JAVA_SECURITY_KRB5_DEBUG, "true");
            System.setProperty(JAVA_SECURITY_JGSS_DEBUG, "true");
            log.debug("KRB5: Setting kerberos properties");
        }
        requestTgt(credentials, ticketCacheFile);
        switch (binding) {
            case GLOBAL_JAAS -> {
                // Legacy resolution for drivers that can take neither a Subject nor a
                // credential: the JGSS fallback (useSubjectCredsOnly=false) reads the JVM-global
                // JAAS Configuration, so concurrent Kerberos connections race on it (multiuser
                // scenarios S1/S2). Every model that can has moved off this mode; the flag is
                // set ONLY here so that on a server without GLOBAL_JAAS connections it keeps
                // its JDK default (true) and the whole fallback channel stays disabled.
                System.setProperty(JAVA_SECURITY_AUTH_USESUBJECTCREDSONLY, String.valueOf(false));
                Path jaasFile = createJaasFile(tempDir, dataSource, credentials, ticketCacheFile, krb5User, realm);
                jaasFile.toFile().deleteOnExit();
                String jaasConfigPath = jaasFile.toAbsolutePath().toString();
                System.setProperty(JAVA_SECURITY_AUTH_LOGIN_CONFIG, jaasConfigPath);
                Configuration config = Configuration.getConfiguration();
                config.refresh();
            }
            case AUTH_SUBJECT -> {
                Subject subject = authenticateSubject(dataSource, credentials, ticketCacheFile, krb5User, realm);
                credentials.setAuthSubject(subject);
                discardTicketCache(ticketCacheFile);
            }
            case EXPLICIT_CREDENTIAL -> {
                // The Subject is only scaffolding to extract the credential from; it is
                // deliberately NOT placed into the credentials — Subject.doAs around
                // Driver.connect is neither needed nor wanted for these consumers.
                Subject subject = authenticateSubject(dataSource, credentials, ticketCacheFile, krb5User, realm);
                credentials.setInitiatorCredential(createInitiatorCredential(subject, krb5User));
                discardTicketCache(ticketCacheFile);
            }
            case DRIVER_MANAGED -> {
                // The TGT is in the per-connection ccache and the driver takes it from there
                // via its own connection properties; nothing else to set up.
            }
        }
    }

    /**
     * Once the identity lives in a Subject or a GSSCredential, the on-disk ticket cache is dead
     * weight: {@code Krb5LoginModule} has already loaded the TGT into the Subject and nothing
     * re-reads the file. Deleting it immediately shrinks the window in which an
     * arbitrary-file-read primitive inside the container could steal another user's ticket
     * (scenario S4) from "until JVM exit" to seconds. GLOBAL_JAAS and DRIVER_MANAGED
     * connections still need the file for their whole lifetime — those keep it.
     */
    private static void discardTicketCache(File ticketCacheFile) {
        if (ticketCacheFile != null && !ticketCacheFile.delete()) {
            log.debug("KRB5: could not delete ticket cache " + ticketCacheFile);
        }
    }

    /**
     * Closes multiuser scenario S3: {@code java.security.krb5.conf} is JVM-wide and last-wins,
     * so a per-connection krb5.conf entered by one web user would silently redirect ticket
     * resolution for everyone (and the existence check doubles as a file-probing primitive).
     * Only server-approved paths are accepted; extend the list with
     * {@code -Ddmp.krb5.conf.allowed=/path/one:/path/two} when a stand really needs more than
     * one realm configuration.
     */
    private static void validateKrb5ConfPath(String krb5ConfPath) throws DBCException {
        String allowed = System.getProperty("dmp.krb5.conf.allowed", DEFAULT_KRB5_CONF);
        Path requested = Path.of(krb5ConfPath).toAbsolutePath().normalize();
        for (String candidate : allowed.split(File.pathSeparator)) {
            if (!candidate.isBlank() && Path.of(candidate).toAbsolutePath().normalize().equals(requested)) {
                return;
            }
        }
        throw new DBCException("Kerberos config path '" + krb5ConfPath + "' is not allowed on this server."
            + " Allowed: " + allowed + " (administrators can extend the list with the"
            + " dmp.krb5.conf.allowed JVM property, " + File.pathSeparator + "-separated)");
    }

    protected boolean isUseAuthSubject(DBPDataSourceContainer dataSource) {
        return false;
    }

    /**
     * Driver-specific models override this outright; for the universal model a driver plugin can
     * opt into a stronger binding declaratively via the {@code krb5.identityBinding} parameter
     * (SAP HANA does — its driver reads the ambient Subject). The default stays GLOBAL_JAAS:
     * an arbitrary driver cannot be assumed to take anything else.
     */
    protected IdentityBinding getIdentityBinding(DBPDataSourceContainer dataSource) {
        if (isUseAuthSubject(dataSource)) {
            return IdentityBinding.AUTH_SUBJECT;
        }
        String declared = CommonUtils.toString(dataSource.getDriver().getDriverParameter(PARAM_KRB5_IDENTITY_BINDING), null);
        if (declared != null) {
            switch (declared.trim().toLowerCase()) {
                case "auth-subject":
                    return IdentityBinding.AUTH_SUBJECT;
                case "driver-managed":
                    return IdentityBinding.DRIVER_MANAGED;
                case "explicit-credential":
                    return IdentityBinding.EXPLICIT_CREDENTIAL;
                case "global-jaas":
                    return IdentityBinding.GLOBAL_JAAS;
                default:
                    log.warn("KRB5: unknown " + PARAM_KRB5_IDENTITY_BINDING + " value '" + declared
                        + "' on driver " + dataSource.getDriver().getId() + ", falling back to global-jaas");
            }
        }
        return IdentityBinding.GLOBAL_JAAS;
    }

    /**
     * INITIATE-only {@link GSSCredential} of {@code principal}, extracted from a freshly
     * authenticated per-connection Subject. The credential is the connection's identity from
     * here on: token generation passes it to {@code GSSManager.createContext(...)} explicitly,
     * so neither the global JAAS {@link Configuration} nor the thread's ambient Subject is ever
     * consulted (verified: probe runs green with {@code useSubjectCredsOnly=true} and no
     * {@code login.config} — docs/dmp/clickhouse-kerberos-v2/CredentialSpnegoProbe.java).
     */
    protected static GSSCredential createInitiatorCredential(Subject subject, String principal) throws DBCException {
        try {
            return Subject.doAs(subject, (PrivilegedExceptionAction<GSSCredential>) () -> {
                GSSManager manager = GSSManager.getInstance();
                GSSName name = manager.createName(principal, GSSName.NT_USER_NAME);
                return manager.createCredential(
                    name, GSSCredential.DEFAULT_LIFETIME, INITIATOR_MECHS, GSSCredential.INITIATE_ONLY);
            });
        } catch (Exception e) {
            Throwable cause = e instanceof PrivilegedActionException pae && pae.getException() != null
                ? pae.getException() : e;
            throw new DBCException("Cannot obtain a Kerberos initiator credential for '" + principal
                + "': " + cause.getMessage(), cause);
        }
    }

    /** Obtains the TGT from the KDC with the principal and its domain password, into a temporary cache. */
    /** Obtains the TGT from the KDC with the principal and its domain password, into a temporary cache. */
    private void requestTgt(AuthModelKerberosCredentials credentials, File ticketCacheFile) throws DBCException {
        KrbClient client;
        try {
            KrbConfig config = new KrbConfig();
            config.addKrb5Config(new File(credentials.getKrb5ConfPath()));
            client = new KrbClient(config);
        } catch (Exception e) {
            throw new DBCException("Error reading Kerberos config " + credentials.getKrb5ConfPath(), e);
        }
        try {
            // Realm comes from the principal; every other setting — KDC hosts, UDP/TCP
            // preference, encryption types — is left to the config file.
            client.setKdcRealm(credentials.getKrbRealmName());
            client.init();
            TgtTicket tgt = client.requestTgt(credentials.getPrincipal(), CommonUtils.notEmpty(credentials.getUserPassword()));
            client.storeTicket(tgt, ticketCacheFile);
        } catch (KrbException e) {
            throw new DBCException("KerberosException", e);
        }
    }

    private Path createJaasFile(Path tempDir, DBPDataSource dataSource, AuthModelKerberosCredentials credentials, File ticketCacheFile, String krb5User, String realm) throws IOException {
        boolean krb5Debug = credentials.isShowDebugInfo();
        String loginModuleName = getLoginModuleName(dataSource, credentials);
        Path jaasFile = Files.createTempFile(tempDir, "jaas-", ".conf", new FileAttribute[0]);
        try (BufferedWriter fw = Files.newBufferedWriter(jaasFile, new OpenOption[0])) {
            fw.write(loginModuleName);
            fw.write(" {\n");
            fw.write("  com.sun.security.auth.module.Krb5LoginModule required\n");
            fw.write("  doNotPrompt=true\n");
            fw.write("  useTicketCache=true\n");
            fw.write("  refreshKrb5Config=true\n");
            fw.write("  renewTGT=true\n");
            if (!CommonUtils.isEmpty(krb5User)) {
                fw.write(String.format("  principal=\"%s\"\n", krb5User));
            }
            if (!CommonUtils.isEmpty(realm)) {
                fw.write(String.format("  realm=\"%s\"\n", realm));
            }
            if (ticketCacheFile != null) {
                fw.write(String.format("  ticketCache=\"%s\"\n", ticketCacheFile.getAbsolutePath().replace("\\", "/")));
            }
            fw.write("  debug=" + krb5Debug + ";\n");
            fw.write("};\n");
            fw.flush();
        }
        return jaasFile;
    }

    protected Subject authenticateSubject(DBPDataSource dataSource, AuthModelKerberosCredentials credentials, File ticketCacheFile, String krb5User, String realm) throws IOException {
        boolean retLogin;
        Krb5LoginModule krb5Module = new Krb5LoginModule();
        HashMap sharedState = new HashMap();
        HashMap<String, Object> options = new HashMap<String, Object>();
        if (credentials.isShowDebugInfo()) {
            options.put("debug", "true");
        }
        options.put("doNotPrompt", "true");
        options.put("useTicketCache", "true");
        options.put("refreshKrb5Config", "true");
        if (ticketCacheFile != null) {
            options.put("ticketCache", ticketCacheFile.getAbsolutePath().replace("\\", "/"));
        }
        if (!CommonUtils.isEmpty(krb5User)) {
            options.put("principal", krb5User);
        }
        Subject specificSubject = new Subject();
        krb5Module.initialize(specificSubject, null, sharedState, options);
        try {
            retLogin = krb5Module.login();
            krb5Module.commit();
        } catch (LoginException e) {
            throw new IOException("Kerberos adaptor couldn't retrieve credentials (TGT) from the cache");
        }
        if (!retLogin) {
            throw new IOException("Kerberos adaptor couldn't retrieve credentials (TGT) from the cache");
        }
        return specificSubject;
    }

    /**
     * Realm of a {@code user@REALM} principal, or null if the principal is empty or carries no
     * realm. The realm is never taken from anywhere else — no other field, no default — so that a
     * connection cannot end up with an identity and a realm that disagree.
     */
    protected static String parseRealm(String principal) {
        if (CommonUtils.isEmpty(principal)) {
            return null;
        }
        int idx = principal.lastIndexOf('@');
        if (idx <= 0 || idx == principal.length() - 1) {
            return null;
        }
        return principal.substring(idx + 1);
    }

    /**
     * An empty database user name means "the principal without its realm". Applied only at connect
     * time — the value is computed, never stored, so an empty field stays empty in the form and in
     * the saved configuration.
     */
    protected static void applyDbUserName(AuthModelKerberosCredentials credentials) {
        if (!CommonUtils.isEmpty(credentials.getUserName())) {
            return;
        }
        String principal = credentials.getPrincipal();
        if (CommonUtils.isEmpty(principal)) {
            return;
        }
        int idx = principal.lastIndexOf('@');
        credentials.setUserName(idx <= 0 ? principal : principal.substring(0, idx));
    }

    protected String getLoginModuleName(DBPDataSource dataSource, AuthModelKerberosCredentials credentials) {
        return CommonUtils.toString(dataSource.getContainer().getDriver().getDriverParameter(PARAM_KRB5_LOGIN_MODULE), DEFAULT_LOGIN_MODULE_NAME);
    }
}
