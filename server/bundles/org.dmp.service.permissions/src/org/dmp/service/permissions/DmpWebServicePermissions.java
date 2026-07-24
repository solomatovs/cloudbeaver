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
package org.dmp.service.permissions;

import io.cloudbeaver.DBWebException;
import io.cloudbeaver.model.WebGroupPropertiesInfo;
import io.cloudbeaver.model.session.WebSession;
import io.cloudbeaver.service.DBWService;
import org.dmp.sm.permissions.DmpGlobalPermission;
import org.dmp.sm.permissions.DmpGlobalPermissionDescriptor;
import org.dmp.service.permissions.model.DmpWebGlobalPermissionInfo;

import java.util.List;

/**
 * Port of EE io.cloudbeaver.service.permissions.DBWServiceGlobalPermissions.
 */
public interface DmpWebServicePermissions extends DBWService {
    List<DmpWebGlobalPermissionInfo> getGlobalPermissionsDefaultsState(WebSession webSession) throws DBWebException;

    WebGroupPropertiesInfo<DmpGlobalPermissionDescriptor> getGlobalPermissionsDefaultsDescriptors(WebSession webSession) throws DBWebException;

    List<DmpWebGlobalPermissionInfo> getSubjectGrantedPermissions(WebSession webSession, String subjectId) throws DBWebException;

    List<DmpWebGlobalPermissionInfo> setGlobalPermissionsDefault(WebSession webSession, List<DmpGlobalPermission> permissions) throws DBWebException;

    List<DmpWebGlobalPermissionInfo> setSubjectGlobalPermissions(WebSession webSession, String subjectId, List<DmpGlobalPermission> permissions) throws DBWebException;
}
