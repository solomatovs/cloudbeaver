/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import type { AdministrationItemContentProps } from '@cloudbeaver/core-administration';
import { ColoredContainer, Container, FieldCheckbox, Group, Loader, ToolsAction, ToolsPanel, useResource, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { NotificationService } from '@cloudbeaver/core-events';
import type { TabContainerPanelComponent } from '@cloudbeaver/core-ui';
import { TableSelectionContext, useTableSelection } from '@cloudbeaver/plugin-data-grid';

import { AIToolboxSettingsResource } from './AIToolboxSettingsResource.js';
import { McpServerOptionsPanelService, MCP_SERVER_CREATE_ITEM } from './McpServerOptionsPanelService.js';
import { McpServersGrid } from './McpServersGrid.js';
import { McpServersResource } from './McpServersResource.js';

export const ToolsAndMcpAdministration: TabContainerPanelComponent<AdministrationItemContentProps> = observer(function ToolsAndMcpAdministration() {
  const translate = useTranslate();
  const notificationService = useService(NotificationService);
  const mcpServerOptionsPanelService = useService(McpServerOptionsPanelService);

  const toolboxSettings = useResource(ToolsAndMcpAdministration, AIToolboxSettingsResource, undefined);
  const mcpServers = useResource(ToolsAndMcpAdministration, McpServersResource, undefined);

  const servers = mcpServers.resource.data;
  const selection = useTableSelection(servers.map(server => server.id));
  const deletableSelected = selection.list.filter(id => !mcpServers.resource.getServer(id)?.internal);

  async function handleFunctionsEnabledChange(value: boolean) {
    try {
      await toolboxSettings.resource.setFunctionsEnabled(value);
    } catch (exception: any) {
      notificationService.logException(exception, 'plugin_tools_and_mcp_list_update_fail');
    }
  }

  async function handleToggleEnabled(id: string, enabled: boolean) {
    try {
      await mcpServers.resource.update({ id, enabled });
    } catch (exception: any) {
      notificationService.logException(exception, 'plugin_tools_and_mcp_list_update_fail');
    }
  }

  async function handleDeleteSelected() {
    try {
      await mcpServers.resource.deleteServers(deletableSelected);
      selection.clear();
      notificationService.logSuccess({ title: translate('plugin_tools_and_mcp_delete_success') });
    } catch (exception: any) {
      notificationService.logException(exception, 'plugin_tools_and_mcp_delete_fail');
    }
  }

  return (
    <ColoredContainer vertical wrap gap parent maximum>
      <Loader state={[toolboxSettings, mcpServers]}>
        <Group secondary dense keepSize>
          <FieldCheckbox
            checked={toolboxSettings.resource.functionsEnabled}
            title={translate('plugin_tools_and_mcp_enable_tooltip')}
            onChange={handleFunctionsEnabledChange}
          >
            {translate('plugin_tools_and_mcp_enable_label')}
          </FieldCheckbox>
        </Group>

        <Group box keepSize>
          <ToolsPanel rounded>
            <ToolsAction
              title={translate('plugin_tools_and_mcp_add_tooltip')}
              icon="add"
              viewBox="0 0 24 24"
              onClick={() => mcpServerOptionsPanelService.open(MCP_SERVER_CREATE_ITEM)}
            >
              {translate('ui_add')}
            </ToolsAction>
            <ToolsAction title={translate('ui_refresh')} icon="refresh" viewBox="0 0 24 24" onClick={() => mcpServers.reload()}>
              {translate('ui_refresh')}
            </ToolsAction>
            <ToolsAction
              title={translate('plugin_tools_and_mcp_delete_tooltip')}
              icon="trash"
              viewBox="0 0 24 24"
              disabled={!deletableSelected.length}
              onClick={handleDeleteSelected}
            >
              {translate('ui_delete')}
            </ToolsAction>
          </ToolsPanel>
        </Group>

        <Container overflow gap maximum>
          <TableSelectionContext value={selection}>
            <McpServersGrid servers={servers} onEdit={id => mcpServerOptionsPanelService.open(id)} onToggleEnabled={handleToggleEnabled} />
          </TableSelectionContext>
        </Container>
      </Loader>
    </ColoredContainer>
  );
});
