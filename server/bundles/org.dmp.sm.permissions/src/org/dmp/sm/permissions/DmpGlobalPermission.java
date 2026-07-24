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

import java.util.Objects;

/**
 * Port of EE com.dbeaver.model.sm.permissions.SMGlobalPermission.
 */
public class DmpGlobalPermission {
    private final String id;
    private boolean enabled;

    public DmpGlobalPermission(String id, boolean enabled) {
        this.id = id;
        this.enabled = enabled;
    }

    @Property
    public String getId() {
        return this.id;
    }

    @Property
    public boolean isEnabled() {
        return this.enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (object == null || this.getClass() != object.getClass()) {
            return false;
        }
        DmpGlobalPermission that = (DmpGlobalPermission) object;
        return this.enabled == that.enabled && Objects.equals(this.id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.id, this.enabled);
    }
}
