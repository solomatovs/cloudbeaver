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

import org.jkiss.dbeaver.model.meta.Property;
import org.jkiss.dbeaver.model.security.SMSubjectType;

/**
 * Port of EE com.dbeaver.model.sm.permissions.SMGlobalPermissionGrant.
 */
public class DmpGlobalPermissionGrant {
    private final DmpGlobalPermission permission;
    private final String subjectId;
    private final SMSubjectType subjectType;

    public DmpGlobalPermissionGrant(DmpGlobalPermission permission, String subjectId, SMSubjectType subjectType) {
        this.permission = permission;
        this.subjectId = subjectId;
        this.subjectType = subjectType;
    }

    @Property
    public String getPermissionId() {
        return this.permission.getId();
    }

    @Property
    public boolean isEnabled() {
        return this.permission.isEnabled();
    }

    @Property
    public String getSubjectId() {
        return this.subjectId;
    }

    @Property
    public SMSubjectType getSubjectType() {
        return this.subjectType;
    }
}
