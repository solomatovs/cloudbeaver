/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { TextPlaceholder, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';

import { McpServerEdit } from './McpServerEdit.js';
import { MCP_SERVER_CREATE_ITEM, McpServerOptionsPanelService } from './McpServerOptionsPanelService.js';

export const McpServerOptionsPanel = observer(function McpServerOptionsPanel() {
  const translate = useTranslate();
  const mcpServerOptionsPanelService = useService(McpServerOptionsPanelService);

  if (!mcpServerOptionsPanelService.itemId) {
    return <TextPlaceholder>{translate('ui_not_found')}</TextPlaceholder>;
  }

  const serverId = mcpServerOptionsPanelService.itemId === MCP_SERVER_CREATE_ITEM ? null : mcpServerOptionsPanelService.itemId;

  return <McpServerEdit serverId={serverId} onClose={mcpServerOptionsPanelService.close} />;
});
