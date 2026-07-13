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

import org.jkiss.dbeaver.model.access.DBAAuthCredentials;
import org.jkiss.dbeaver.model.access.DBAAuthSubjectCredentials;
import org.jkiss.dbeaver.model.meta.Property;
import org.jkiss.utils.CommonUtils;

import javax.security.auth.Subject;

/**
 * Kerberos/GSSAPI credentials.
 * The JDBC connection is opened under {@link #getAuthSubject()} via Subject.doAs
 * (see JDBCConnectionOpener in dbeaver core).
 */
public class KerberosCredentials implements DBAAuthCredentials, DBAAuthSubjectCredentials {

    private String userName;
    private String userPassword;
    // true  -> S4U constrained delegation: connect as the logged-in CloudBeaver user;
    // false -> connect directly as the account below (no impersonation).
    private boolean delegate = true;

    // Filled at connect time, never persisted
    private transient Subject authSubject;

    @Property(order = 1)
    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }

    @Property(order = 2, password = true)
    public String getUserPassword() {
        return userPassword;
    }

    public void setUserPassword(String userPassword) {
        this.userPassword = userPassword;
    }

    @Property(order = 3)
    public boolean isDelegate() {
        return delegate;
    }

    public void setDelegate(boolean delegate) {
        this.delegate = delegate;
    }

    @Override
    public Subject getAuthSubject() {
        return authSubject;
    }

    public void setAuthSubject(Subject authSubject) {
        this.authSubject = authSubject;
    }

    @Override
    public boolean isComplete() {
        // Service account principal + its password.
        return !CommonUtils.isEmpty(userName) && !CommonUtils.isEmpty(userPassword);
    }
}
