/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { AppAuthService } from '@cloudbeaver/core-authentication';
import { injectable } from '@cloudbeaver/core-di';
import { CachedDataResource } from '@cloudbeaver/core-resource';
import { GraphQLService } from '@cloudbeaver/core-sdk';

export interface IAIToolboxSettings {
  functionsEnabled: boolean;
}

/**
 * Current user's toolbox settings for the MCP client - currently only the
 * "functions enabled" toggle that enables/disables AI tool (function) calling.
 */
@injectable(() => [GraphQLService, AppAuthService])
export class AIToolboxSettingsResource extends CachedDataResource<IAIToolboxSettings> {
  get functionsEnabled(): boolean {
    return this.data.functionsEnabled;
  }

  constructor(
    private readonly graphQLService: GraphQLService,
    appAuthService: AppAuthService,
  ) {
    super(() => ({ functionsEnabled: false }));

    // Per-user data: invalidated on login/logout so one user never sees another's cache
    appAuthService.requireAuthentication(this);
  }

  async setFunctionsEnabled(enabled: boolean): Promise<void> {
    const { result } = await this.graphQLService.sdk.dmpAiSetFunctionsEnabled({ enabled });
    this.setData({ functionsEnabled: result.functionsEnabled });
  }

  protected async loader(): Promise<IAIToolboxSettings> {
    const { settings } = await this.graphQLService.sdk.dmpGetMcpToolboxSettings();

    return { functionsEnabled: settings.functionsEnabled };
  }
}
