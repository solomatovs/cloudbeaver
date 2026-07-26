/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { action, makeObservable, observable } from 'mobx';

import { AppAuthService } from '@cloudbeaver/core-authentication';
import { injectable } from '@cloudbeaver/core-di';
import { CachedDataResource } from '@cloudbeaver/core-resource';
import { type AiFunction, GraphQLService } from '@cloudbeaver/core-sdk';

/**
 * List of AI functions (id, name, description, icon, system) and the global
 * functions/MCP enabled toggle. `system` distinguishes built-in (auto-confirmed)
 * functions from external/MCP ones.
 * Available to any authenticated user.
 */
@injectable(() => [GraphQLService, AppAuthService])
export class AiFunctionsResource extends CachedDataResource<AiFunction[]> {
  functionsEnabled: boolean;

  constructor(
    private readonly graphQLService: GraphQLService,
    appAuthService: AppAuthService,
  ) {
    super(() => []);

    this.functionsEnabled = false;

    makeObservable(this, {
      functionsEnabled: observable.ref,
      setFunctionsEnabled: action,
    });

    // Per-user data: available to any authenticated user; invalidated on login/logout
    appAuthService.requireAuthentication(this);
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
