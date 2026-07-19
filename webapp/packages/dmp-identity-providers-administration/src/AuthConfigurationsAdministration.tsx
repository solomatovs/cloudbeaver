/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { observer } from 'mobx-react-lite';

import type { AdministrationItemContentComponent } from '@cloudbeaver/core-administration';
import { AuthConfigurationsResource, AuthProvidersResource } from '@cloudbeaver/core-authentication';
import { ColoredContainer, Container, Group, Loader, StatusMessage, ToolsAction, ToolsPanel, useResource, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { ENotificationType } from '@cloudbeaver/core-events';
import { CachedMapAllKey } from '@cloudbeaver/core-resource';
import { TableSelectionContext, useTableSelection } from '@cloudbeaver/plugin-data-grid';

import { AuthConfigurationsNavigationService } from './AuthConfigurationsNavigationService.js';
import { AuthConfigurationsTable } from './AuthConfigurationsTable.js';
import { CreateAuthConfiguration } from './CreateAuthConfiguration.js';
import { useAuthConfigurationsTable } from './useAuthConfigurationsTable.js';

export const AuthConfigurationsAdministration: AdministrationItemContentComponent = observer(function AuthConfigurationsAdministration({ sub }) {
  const translate = useTranslate();
  const authConfigurationsLoader = useResource(AuthConfigurationsAdministration, AuthConfigurationsResource, CachedMapAllKey);
  const authProvidersLoader = useResource(AuthConfigurationsAdministration, AuthProvidersResource, CachedMapAllKey);
  const navigationService = useService(AuthConfigurationsNavigationService);

  const hasConfigurableProviders = authProvidersLoader.resource.enabledConfigurableAuthProviders.length > 0;
  const configurations = authConfigurationsLoader.resource.values.slice().sort((a, b) => a.id.localeCompare(b.id));

  const selection = useTableSelection(configurations.map(configuration => configuration.id));
  const table = useAuthConfigurationsTable(selection);

  const create = sub?.name === AuthConfigurationsNavigationService.CREATE_SUB;

  return (
    <ColoredContainer vertical wrap gap parent maximum>
      {!hasConfigurableProviders && (
        <Group keepSize>
          <StatusMessage
            type={ENotificationType.Info}
            message={translate('plugin_identity_providers_administration_form_no_available_providers_message')}
          />
        </Group>
      )}

      <Group box keepSize>
        <ToolsPanel rounded>
          <ToolsAction
            title={translate('administration_identity_providers_add_tooltip')}
            icon="add"
            viewBox="0 0 24 24"
            disabled={!!sub || table.processing || !hasConfigurableProviders}
            onClick={navigationService.navToCreate}
          >
            {translate('ui_add')}
          </ToolsAction>
          <ToolsAction
            title={translate('administration_identity_providers_refresh_tooltip')}
            icon="refresh"
            viewBox="0 0 24 24"
            disabled={table.processing}
            onClick={table.update}
          >
            {translate('ui_refresh')}
          </ToolsAction>
          <ToolsAction
            title={translate('administration_identity_providers_delete_tooltip')}
            icon="trash"
            viewBox="0 0 24 24"
            disabled={!selection.list.length || table.processing}
            onClick={table.delete}
          >
            {translate('ui_delete')}
          </ToolsAction>
        </ToolsPanel>
      </Group>

      <Container overflow gap maximum>
        {create && (
          <Group box>
            <CreateAuthConfiguration />
          </Group>
        )}

        <Loader state={authConfigurationsLoader}>
          <TableSelectionContext value={selection}>
            <AuthConfigurationsTable configurations={configurations} />
          </TableSelectionContext>
        </Loader>
      </Container>
    </ColoredContainer>
  );
});
