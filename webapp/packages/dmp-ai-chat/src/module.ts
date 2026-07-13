/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { Bootstrap, Dependency, ModuleRegistry, proxy } from '@cloudbeaver/core-di';

import { AiChatContextService } from './AiChatContextService.js';
import { AiChatConversationMetricsResource } from './AiChatConversationMetricsResource.js';
import { AiChatConversationScopeResource } from './AiChatConversationScopeResource.js';
import { AiChatConversationsResource } from './AiChatConversationsResource.js';
import { AiChatConversationsService } from './AiChatConversationsService.js';
import { AiChatMenuBootstrap } from './AiChatMenuBootstrap.js';
import { AiChatMessageEventHandler } from './AiChatMessageEventHandler.js';
import { AiChatMessageService } from './AiChatMessageService.js';
import { AiChatMessagesResource } from './AiChatMessagesResource.js';
import { AiChatService } from './AiChatService.js';
import { AiChatSettingsService } from './AiChatSettingsService.js';
import { AiChatTabService } from './AiChatTabService.js';
import { AiFunctionsResource } from './AiFunctionsResource.js';
import { AiFunctionsService } from './AiFunctionsService.js';
import { LocaleService } from './LocaleService.js';

export default ModuleRegistry.add({
  name: '@cloudbeaver/dmp-ai-chat',

  configure: serviceCollection => {
    serviceCollection
      .addSingleton(Bootstrap, LocaleService)
      .addSingleton(Bootstrap, AiChatMenuBootstrap)
      .addSingleton(Bootstrap, proxy(AiChatTabService))
      .addSingleton(Dependency, proxy(AiChatSettingsService))
      .addSingleton(Dependency, proxy(AiFunctionsResource))
      .addSingleton(Dependency, proxy(AiChatConversationsResource))
      .addSingleton(Dependency, proxy(AiChatMessagesResource))
      .addSingleton(AiChatSettingsService)
      .addSingleton(AiChatContextService)
      .addSingleton(AiChatService)
      .addSingleton(AiChatMessageEventHandler)
      .addSingleton(AiFunctionsResource)
      .addSingleton(AiFunctionsService)
      .addSingleton(AiChatConversationsResource)
      .addSingleton(AiChatConversationScopeResource)
      .addSingleton(AiChatConversationMetricsResource)
      .addSingleton(AiChatMessagesResource)
      .addSingleton(AiChatMessageService)
      .addSingleton(AiChatConversationsService)
      .addSingleton(AiChatTabService);
  },
});
