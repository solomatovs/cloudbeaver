/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useEffect, useRef } from 'react';

import { Container, FieldCheckbox, Group, Loader, ToolsAction, ToolsPanel, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { NotificationService } from '@cloudbeaver/core-events';
import { GraphQLService } from '@cloudbeaver/core-sdk';

import { DmpDefaultPermissionsFormState } from './DmpDefaultPermissionsFormState.js';

export const DmpDefaultPermissionsPanel = observer(function DmpDefaultPermissionsPanel() {
  const translate = useTranslate();
  const graphQLService = useService(GraphQLService);
  const notificationService = useService(NotificationService);

  const formStateRef = useRef<DmpDefaultPermissionsFormState | null>(null);

  if (!formStateRef.current) {
    formStateRef.current = new DmpDefaultPermissionsFormState(graphQLService);
  }

  const formState = formStateRef.current;

  useEffect(() => {
    formState.load();
  }, [formState]);

  const isEdited = formState.isEdited;
  const isLoading = formState.loading || formState.saving;

  async function handleSave() {
    try {
      await formState.save();
      notificationService.logSuccess({
        title: translate('plugin_dmp_permissions_administration_default_permissions_saved'),
      });
    } catch {
      notificationService.logError({
        title: translate('plugin_dmp_permissions_administration_default_permissions_save_failed'),
      });
    }
  }

  function handleCancel() {
    formState.revertChanges();
  }

  function handleRestore() {
    formState.restoreDefaults();
  }

  return (
    <Container vertical gap parent>
      {translate('plugin_dmp_permissions_administration_default_permissions_description')}

      <Container vertical keepSize gap>
        <ToolsPanel rounded>
          <ToolsAction
            title={translate('plugin_dmp_permissions_administration_default_permissions_save')}
            icon="admin-save"
            viewBox="0 0 24 24"
            disabled={!isEdited || isLoading}
            onClick={handleSave}
          >
            {translate('plugin_dmp_permissions_administration_default_permissions_save')}
          </ToolsAction>
          <ToolsAction
            title={translate('plugin_dmp_permissions_administration_default_permissions_cancel')}
            icon="admin-cancel"
            viewBox="0 0 24 24"
            disabled={!isEdited || isLoading}
            onClick={handleCancel}
          >
            {translate('plugin_dmp_permissions_administration_default_permissions_cancel')}
          </ToolsAction>
          <ToolsAction
            title={translate('plugin_dmp_permissions_administration_default_permissions_restore')}
            icon="admin-save"
            viewBox="0 0 24 24"
            disabled={isLoading}
            onClick={handleRestore}
          >
            {translate('plugin_dmp_permissions_administration_default_permissions_restore')}
          </ToolsAction>
        </ToolsPanel>
      </Container>

      <Group vertical dense>
        <Loader state={formState} hideException={false}>
          <Container vertical gap compact>
            {formState.groups.map(group => (
              <Container key={group.id} vertical flexStart gap dense keepSize>
              {group.permissions.map(permission => (
                <FieldCheckbox
                  key={permission.id}
                  id={permission.id}
                  label={permission.displayName}
                  caption={permission.description}
                  checked={!!formState.state[permission.id]}
                  disabled={isLoading}
                  keepSize
                  onChange={(value: boolean) => formState.setPermission(permission.id, value)}
                />
              ))}
              </Container>
            ))}
          </Container>
        </Loader>
      </Group>
    </Container>
  );
});
