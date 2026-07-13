/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { injectable } from '@cloudbeaver/core-di';
import { CachedDataResource } from '@cloudbeaver/core-resource';
import { EAdminPermission, SessionPermissionsResource } from '@cloudbeaver/core-root';
import { type AiSettingsConfig, type AiSettingsInfo, GraphQLService } from '@cloudbeaver/core-sdk';

/**
 * Global AI settings: active engine, RAG toggle and default response language.
 * Requires administrator permission.
 */
@injectable(() => [GraphQLService, SessionPermissionsResource])
export class AiSettingsResource extends CachedDataResource<AiSettingsInfo | null> {
  constructor(
    private readonly graphQLService: GraphQLService,
    sessionPermissionsResource: SessionPermissionsResource,
  ) {
    super(() => null);

    sessionPermissionsResource.require(this, EAdminPermission.admin).outdateResource(this);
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
