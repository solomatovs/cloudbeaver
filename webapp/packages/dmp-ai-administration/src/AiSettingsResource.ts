/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { AppAuthService } from '@cloudbeaver/core-authentication';
import { injectable } from '@cloudbeaver/core-di';
import { CachedDataResource } from '@cloudbeaver/core-resource';
import { type AiSettingsConfig, type AiSettingsInfo, GraphQLService } from '@cloudbeaver/core-sdk';

/**
 * Current user's AI settings: active engine, RAG toggle and response language.
 * Available to any authenticated user.
 */
@injectable(() => [GraphQLService, AppAuthService])
export class AiSettingsResource extends CachedDataResource<AiSettingsInfo | null> {
  constructor(
    private readonly graphQLService: GraphQLService,
    appAuthService: AppAuthService,
  ) {
    super(() => null);

    // Per-user data: available to any authenticated user; invalidated on login/logout
    appAuthService.requireAuthentication(this);
  }

  isChanged(config: AiSettingsConfig): boolean {
    const settings = this.data;

    if (!settings) {
      return true;
    }

    return (
      settings.activeEngine !== config.activeEngine ||
      settings.ragEnabled !== (config.ragEnabled ?? false) ||
      (settings.language ?? '') !== (config.language ?? '')
    );
  }

  async saveSettings(config: AiSettingsConfig): Promise<AiSettingsInfo> {
    const { result } = await this.graphQLService.sdk.dmpSaveAiSettings({ settings: config });

    this.setData(result);

    return result;
  }

  protected async loader(): Promise<AiSettingsInfo | null> {
    const { settings } = await this.graphQLService.sdk.dmpGetAiSettings();
    return settings;
  }
}
