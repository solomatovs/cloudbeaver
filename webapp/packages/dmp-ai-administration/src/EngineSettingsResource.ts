/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { AppAuthService } from '@cloudbeaver/core-authentication';
import { injectable } from '@cloudbeaver/core-di';
import { CachedMapResource, isResourceAlias, type ResourceKey, ResourceKeyUtils } from '@cloudbeaver/core-resource';
import { GraphQLService, type IObjectPropertyInfo } from '@cloudbeaver/core-sdk';

export type EngineProperties = IObjectPropertyInfo[];

/**
 * Dynamic configuration properties of an AI engine, keyed by engine id.
 * Properties are described generically (dataType/validValues/features/required/...)
 * and are rendered by the generic ObjectPropertyInfoForm.
 * Available to any authenticated user.
 */
@injectable(() => [GraphQLService, AppAuthService])
export class EngineSettingsResource extends CachedMapResource<string, EngineProperties> {
  constructor(
    private readonly graphQLService: GraphQLService,
    appAuthService: AppAuthService,
  ) {
    super();

    // Per-user data: available to any authenticated user; invalidated on login/logout
    appAuthService.requireAuthentication(this);
  }

  /**
   * Live-preview of engine properties recomputed for the currently edited settings.
   * Dependent fields / valid values may change based on the passed property map.
   */
  async previewEngineProperties(engineId: string, properties: Record<string, any>): Promise<EngineProperties> {
    const { properties: result } = await this.graphQLService.sdk.dmpGetEngineProperties({
      engineId,
      settings: { properties },
    });

    this.set(engineId, result);

    return result;
  }

  async saveEngineSettings(engineId: string, properties: Record<string, any>): Promise<void> {
    await this.graphQLService.sdk.dmpSaveEngineConfiguration({
      engineId,
      settings: { properties },
    });

    this.markOutdated(engineId);
  }

  protected async loader(originalKey: ResourceKey<string>): Promise<Map<string, EngineProperties>> {
    await ResourceKeyUtils.forEachAsync(originalKey, async key => {
      if (isResourceAlias(key)) {
        return;
      }

      const { properties } = await this.graphQLService.sdk.dmpGetEngineProperties({ engineId: key });

      this.set(key, properties);
    });

    return this.data;
  }

  protected validateKey(key: string): boolean {
    return typeof key === 'string';
  }
}
