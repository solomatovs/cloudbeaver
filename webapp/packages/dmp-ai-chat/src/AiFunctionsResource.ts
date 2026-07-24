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

export interface IAiFunction {
  id: string;
  name: string;
  description?: string | null;
  icon?: string | null;
  /** Built-in functions (system === true) are auto-confirmed. External/MCP functions require confirmation. */
  system: boolean;
}

@injectable(() => [GraphQLService, AppAuthService])
export class AiFunctionsResource extends CachedDataResource<IAiFunction[]> {
  constructor(
    private readonly graphQLService: GraphQLService,
    appAuthService: AppAuthService,
  ) {
    super(() => []);
    appAuthService.requireAuthentication(this);
  }

  getFunction(name: string): IAiFunction | undefined {
    // matched by id only — same as EE (the id is what function calls carry)
    return this.data.find(fn => fn.id === name);
  }

  isSystemFunction(name: string): boolean {
    return this.getFunction(name)?.system ?? false;
  }

  protected async loader(): Promise<IAiFunction[]> {
    const { functions } = await this.graphQLService.sdk.dmpGetAiFunctions();
    return functions as IAiFunction[];
  }
}
