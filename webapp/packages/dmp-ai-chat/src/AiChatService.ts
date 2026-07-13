/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { computed, makeObservable } from 'mobx';

import { UserDataService } from '@cloudbeaver/core-authentication';
import { injectable } from '@cloudbeaver/core-di';
import { ServerConfigResource } from '@cloudbeaver/core-root';

import { AiChatContextService } from './AiChatContextService.js';
import { AiChatSettingsService } from './AiChatSettingsService.js';

export const AI_CHAT_FEATURE = 'ai';

const AI_CHAT_STATE_KEY = 'dmp-ai-chat';

interface IAiChatState {
  active: boolean;
  metrics: boolean;
}

function getDefaultState(): IAiChatState {
  return {
    active: false,
    metrics: false,
  };
}

@injectable(() => [ServerConfigResource, UserDataService, AiChatContextService, AiChatSettingsService])
export class AiChatService {
  get settings(): IAiChatState {
    return this.userDataService.getUserData(AI_CHAT_STATE_KEY, getDefaultState);
  }

  get isEnabled(): boolean {
    return !this.aiChatSettingsService.disabled && this.serverConfigResource.isFeatureEnabled(AI_CHAT_FEATURE, true);
  }

  get isActive(): boolean {
    return this.isEnabled && this.settings.active;
  }

  get metrics(): boolean {
    return this.settings.metrics;
  }

  constructor(
    private readonly serverConfigResource: ServerConfigResource,
    private readonly userDataService: UserDataService,
    private readonly aiChatContextService: AiChatContextService,
    private readonly aiChatSettingsService: AiChatSettingsService,
  ) {
    makeObservable<this>(this, {
      settings: computed,
      isEnabled: computed,
      isActive: computed,
      metrics: computed,
    });
  }

  togglePanel(): void {
    this.settings.active = !this.settings.active;

    if (this.settings.active) {
      // ensure the context is initialized when the panel is opened
      this.aiChatContextService.getContext();
    }
  }

  toggleMetrics(): void {
    this.settings.metrics = !this.settings.metrics;
  }
}
