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

import org.eclipse.core.runtime.IConfigurationElement;
import org.eclipse.core.runtime.IExtensionRegistry;
import org.eclipse.core.runtime.Platform;
import org.jkiss.dbeaver.model.impl.PropertyDescriptor;
import org.jkiss.dbeaver.model.impl.PropertyGroupDescriptor;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Port of EE com.dbeaver.model.sm.permissions.SMGlobalPermissionsRegistry.
 */
public class DmpGlobalPermissionsRegistry {
    private static final String EXTENSION_ID = "org.dmp.sm.permission";
    private static final String PERMISSION_TAG = "permission";
    private static DmpGlobalPermissionsRegistry instance = null;
    private final Map<String, PropertyGroupDescriptor<DmpGlobalPermissionDescriptor>> permissions = new LinkedHashMap<>();

    private DmpGlobalPermissionsRegistry() {
    }

    public static synchronized DmpGlobalPermissionsRegistry getInstance() {
        if (instance == null) {
            instance = new DmpGlobalPermissionsRegistry();
            instance.loadExtensions(Platform.getExtensionRegistry());
        }
        return instance;
    }

    private void loadExtensions(IExtensionRegistry registry) {
        for (IConfigurationElement ext : registry.getConfigurationElementsFor(EXTENSION_ID)) {
            if (!"propertyGroup".equals(ext.getName())) continue;
            this.parsePermissionsGroup(ext, null);
        }
    }

    private void parsePermissionsGroup(IConfigurationElement ext, PropertyGroupDescriptor<DmpGlobalPermissionDescriptor> parentGroup) {
        PropertyGroupDescriptor<DmpGlobalPermissionDescriptor> permissionsGroup = new PropertyGroupDescriptor<>(ext);
        if (this.permissions.containsKey(permissionsGroup.getId())) {
            permissionsGroup = this.permissions.get(permissionsGroup.getId());
        } else {
            this.permissions.put(permissionsGroup.getId(), permissionsGroup);
        }
        if (parentGroup != null) {
            permissionsGroup.setParentGroup(parentGroup);
            parentGroup.addSubGroup(permissionsGroup);
        }
        for (IConfigurationElement childExt : ext.getChildren()) {
            if ("propertyGroup".equals(childExt.getName())) {
                this.parsePermissionsGroup(childExt, permissionsGroup);
                continue;
            }
            if (!PERMISSION_TAG.equals(childExt.getName())) continue;
            DmpGlobalPermissionDescriptor productSettingDescriptor = new DmpGlobalPermissionDescriptor(permissionsGroup.getFullId(), childExt);
            permissionsGroup.addProperty(productSettingDescriptor);
        }
    }

    public DmpGlobalPermissionDescriptor getPermissionDescriptor(String id) {
        return this.getPermissionsMap().get(id);
    }

    public Collection<DmpGlobalPermissionDescriptor> getPermissions() {
        return this.permissions.values().stream().flatMap(group -> group.getSettings().stream()).toList();
    }

    public Map<String, DmpGlobalPermissionDescriptor> getPermissionsMap() {
        return this.getPermissions().stream().collect(Collectors.toMap(PropertyDescriptor::getId, Function.identity()));
    }

    public Collection<PropertyGroupDescriptor<DmpGlobalPermissionDescriptor>> getPermissionsGroups() {
        return this.permissions.values();
    }
}
