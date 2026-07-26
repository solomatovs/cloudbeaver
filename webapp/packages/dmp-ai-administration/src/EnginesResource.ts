/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { AppAuthService } from '@cloudbeaver/core-authentication';
import { injectable } from '@cloudbeaver/core-di';
import { CachedDataResource } from '@cloudbeaver/core-resource';
import { type AiEngineInfo, GraphQLService } from '@cloudbeaver/core-sdk';

/**
 * List of AI engines available on the server ({ id, name }).
 * Available to any authenticated user.
 */
@injectable(() => [GraphQLService, AppAuthService])
export class EnginesResource extends CachedDataResource<AiEngineInfo[]> {
  constructor(
    private readonly graphQLService: GraphQLService,
    appAuthService: AppAuthService,
  ) {
    super(() => []);

    // Per-user data: available to any authenticated user; invalidated on login/logout
    appAuthService.requireAuthentication(this);
  }

  protected async loader(): Promise<AiEngineInfo[]> {
    const { engines } = await this.graphQLService.sdk.dmpGetEngines();
    return engines ?? [];
  }
}
