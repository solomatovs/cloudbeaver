/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { injectable } from '@cloudbeaver/core-di';
import { CachedDataResource } from '@cloudbeaver/core-resource';
import { EAdminPermission, SessionPermissionsResource } from '@cloudbeaver/core-root';
import { type AiEngineInfo, GraphQLService } from '@cloudbeaver/core-sdk';

/**
 * List of AI engines available on the server ({ id, name }).
 * Requires administrator permission.
 */
@injectable(() => [GraphQLService, SessionPermissionsResource])
export class EnginesResource extends CachedDataResource<AiEngineInfo[]> {
  constructor(
    private readonly graphQLService: GraphQLService,
    sessionPermissionsResource: SessionPermissionsResource,
  ) {
    super(() => []);

    sessionPermissionsResource.require(this, EAdminPermission.admin).outdateResource(this);
  }

  protected async loader(): Promise<AiEngineInfo[]> {
    const { engines } = await this.graphQLService.sdk.dmpGetEngines();
    return engines ?? [];
  }
}
