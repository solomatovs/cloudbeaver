/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { action, makeObservable, observable } from 'mobx';

import { injectable } from '@cloudbeaver/core-di';
import { CachedDataResource } from '@cloudbeaver/core-resource';
import { EAdminPermission, SessionPermissionsResource } from '@cloudbeaver/core-root';
import { type AiFunction, GraphQLService } from '@cloudbeaver/core-sdk';

/**
 * List of AI functions (id, name, description, icon, system) and the global
 * functions/MCP enabled toggle. `system` distinguishes built-in (auto-confirmed)
 * functions from external/MCP ones.
 * Requires administrator permission.
 */
@injectable(() => [GraphQLService, SessionPermissionsResource])
export class AiFunctionsResource extends CachedDataResource<AiFunction[]> {
  functionsEnabled: boolean;

  constructor(
    private readonly graphQLService: GraphQLService,
    sessionPermissionsResource: SessionPermissionsResource,
  ) {
    super(() => []);

    this.functionsEnabled = false;

    makeObservable(this, {
      functionsEnabled: observable.ref,
      setFunctionsEnabled: action,
    });

    sessionPermissionsResource.require(this, EAdminPermission.admin).outdateResource(this);
  }

  async setFunctionsEnabled(enabled: boolean): Promise<void> {
    await this.graphQLService.sdk.dmpAiSetFunctionsEnabled({ enabled });

    this.functionsEnabled = enabled;
    this.markOutdated();
  }

  protected async loader(): Promise<AiFunction[]> {
    const { functions } = await this.graphQLService.sdk.dmpGetAiFunctions();
    return functions ?? [];
  }
}
