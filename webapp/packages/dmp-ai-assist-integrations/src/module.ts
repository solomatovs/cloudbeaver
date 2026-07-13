/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { Bootstrap, ModuleRegistry } from '@cloudbeaver/core-di';

import { AiAssistExplainExecutionPlanService } from './AiAssistExplainExecutionPlanService.js';
import { AiAssistExplainQueryService } from './AiAssistExplainQueryService.js';
import { AiAssistIntegrationsBootstrap } from './AiAssistIntegrationsBootstrap.js';
import { AiAssistNodeMetadataService } from './AiAssistNodeMetadataService.js';
import { AiAssistSystemMessageService } from './AiAssistSystemMessageService.js';
import { AiQueryCompletionService } from './AiQueryCompletionService.js';
import { ConnectionAiSettingsTabService } from './ConnectionForm/ConnectionAiSettingsTabService.js';
import { ConnectionInfoAiResource } from './ConnectionInfoAiResource.js';
import { LocaleService } from './LocaleService.js';

export default ModuleRegistry.add({
  name: '@cloudbeaver/dmp-ai-assist-integrations',

  configure: serviceCollection => {
    serviceCollection
      .addSingleton(Bootstrap, LocaleService)
      .addSingleton(Bootstrap, AiAssistIntegrationsBootstrap)
      .addSingleton(Bootstrap, ConnectionAiSettingsTabService)
      .addSingleton(ConnectionInfoAiResource)
      .addSingleton(AiAssistSystemMessageService)
      .addSingleton(AiQueryCompletionService)
      .addSingleton(AiAssistExplainQueryService)
      .addSingleton(AiAssistExplainExecutionPlanService)
      .addSingleton(AiAssistNodeMetadataService);
  },
});
