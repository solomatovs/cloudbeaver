/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { importLazyComponent } from '@cloudbeaver/core-blocks';
import { Bootstrap, injectable } from '@cloudbeaver/core-di';
import { AiAdministrationService, EAiAdministrationSubTab } from '@cloudbeaver/dmp-ai-administration';

const ToolsAndMcpAdministration = importLazyComponent(() =>
  import('./ToolsAndMcpAdministration.js').then(module => module.ToolsAndMcpAdministration),
);

/**
 * Registers the "tools-and-mcp" sub-tab of the AI administration item (next to "settings"),
 * mirroring the Enterprise layout where Tools & MCP is a tab of the AI settings page.
 */
@injectable(() => [AiAdministrationService])
export class ToolsAndMcpAdministrationBootstrap extends Bootstrap {
  constructor(private readonly aiAdministrationService: AiAdministrationService) {
    super();
  }

  override register(): void {
    this.aiAdministrationService.addSubItem({
      key: EAiAdministrationSubTab.ToolsAndMcp,
      name: 'plugin_tools_and_mcp_tab_title',
      order: 2,
      panel: () => ToolsAndMcpAdministration,
    });
  }
}
