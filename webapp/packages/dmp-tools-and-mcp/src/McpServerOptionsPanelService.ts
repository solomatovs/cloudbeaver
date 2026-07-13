/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { importLazyComponent } from '@cloudbeaver/core-blocks';
import { injectable } from '@cloudbeaver/core-di';
import { BaseOptionsPanelService, OptionsPanelService } from '@cloudbeaver/core-ui';

const McpServerOptionsPanel = importLazyComponent(() => import('./McpServerOptionsPanel.js').then(m => m.McpServerOptionsPanel));
const panelGetter = () => McpServerOptionsPanel;

/** Sentinel itemId used to open the panel in "create new server" mode. */
export const MCP_SERVER_CREATE_ITEM = '@create';

@injectable(() => [OptionsPanelService])
export class McpServerOptionsPanelService extends BaseOptionsPanelService<string> {
  constructor(optionsPanelService: OptionsPanelService) {
    super(optionsPanelService, panelGetter);
  }
}
