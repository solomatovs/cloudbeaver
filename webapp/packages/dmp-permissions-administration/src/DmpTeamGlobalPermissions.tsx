/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { Container, FieldCheckbox, Group, Link, Loader, ToolsAction, ToolsPanel, useAutoLoad, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { ServerConfigResource } from '@cloudbeaver/core-root';
import { type TabContainerPanelComponent, useTab } from '@cloudbeaver/core-ui';
import type { TeamFormProps } from '@cloudbeaver/plugin-authentication-administration';

import { getDmpTeamPermissionsFormPart } from './getDmpTeamPermissionsFormPart.js';

/**
 * "Permissions" tab of the Team form — per-team global permission grants.
 *
 * Mirrors EE:
 *  - admin team: the tab is not registered at all (see the bootstrap);
 *  - default user team: only a hint linking to the Global Permissions screen,
 *    since its effective permissions always are the global defaults;
 *  - any other team: a full editor (Cancel + Restore to Global Defaults + checkboxes),
 *    saved together with the form.
 */
export const DmpTeamGlobalPermissions: TabContainerPanelComponent<TeamFormProps> = observer(function DmpTeamGlobalPermissions({
  formState,
  tabId,
}) {
  const translate = useTranslate();
  const serverConfigResource = useService(ServerConfigResource);
  const tab = useTab(tabId);
  const part = getDmpTeamPermissionsFormPart(formState);

  const teamId = formState.state.teamId;
  const isDefaultTeam = !!teamId && teamId === serverConfigResource.data?.defaultUserTeam;

  useAutoLoad(DmpTeamGlobalPermissions, part, tab.selected && !isDefaultTeam && !part.isLoaded());

  if (isDefaultTeam) {
    return (
      <Container vertical gap parent>
        <span>
          {translate('plugin_dmp_permissions_administration_team_permissions_hint')}{' '}
          <Link href="#/admin/users/defaultPermissions">
            {translate('plugin_dmp_permissions_administration_default_permissions_title')}
          </Link>
        </span>
      </Container>
    );
  }

  const disabled = formState.isDisabled;

  return (
    <Container vertical gap parent>
      <Container vertical keepSize gap>
        <ToolsPanel rounded>
          <ToolsAction
            title={translate('plugin_dmp_permissions_administration_team_permissions_cancel')}
            icon="admin-cancel"
            viewBox="0 0 24 24"
            disabled={!part.isChanged || disabled}
            onClick={() => part.reset()}
          >
            {translate('plugin_dmp_permissions_administration_team_permissions_cancel')}
          </ToolsAction>
          <ToolsAction
            title={translate('plugin_dmp_permissions_administration_team_permissions_restore_global')}
            icon="admin-save"
            viewBox="0 0 24 24"
            disabled={part.isGlobalDefaults || disabled}
            onClick={() => part.restoreToGlobalDefaults()}
          >
            {translate('plugin_dmp_permissions_administration_team_permissions_restore_global')}
          </ToolsAction>
        </ToolsPanel>
      </Container>

      <Group vertical dense>
        <Loader state={part}>
          <Container vertical gap compact>
            {part.groups.map(group => (
              <Container key={group.id} vertical flexStart gap dense keepSize>
                {group.permissions.map(permission => (
                  <FieldCheckbox
                    key={permission.id}
                    id={`team-${permission.id}`}
                    label={permission.displayName}
                    caption={permission.description}
                    checked={!!part.state.permissions[permission.id]}
                    disabled={disabled}
                    keepSize
                    onChange={(value: boolean) => part.setPermission(permission.id, value)}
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
