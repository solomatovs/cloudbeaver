/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { Bootstrap, ModuleRegistry } from '@cloudbeaver/core-di';

import { AIToolboxSettingsResource } from './AIToolboxSettingsResource.js';
import { LocaleService } from './LocaleService.js';
import { McpServerOptionsPanelService } from './McpServerOptionsPanelService.js';
import { McpServersResource } from './McpServersResource.js';
import { ToolsAndMcpAdministrationBootstrap } from './ToolsAndMcpAdministrationBootstrap.js';

export default ModuleRegistry.add({
  name: '@cloudbeaver/dmp-tools-and-mcp',

  configure: serviceCollection => {
    serviceCollection
      .addSingleton(Bootstrap, LocaleService)
      .addSingleton(Bootstrap, ToolsAndMcpAdministrationBootstrap)
      .addSingleton(AIToolboxSettingsResource)
      .addSingleton(McpServersResource)
      .addSingleton(McpServerOptionsPanelService);
  },
});
