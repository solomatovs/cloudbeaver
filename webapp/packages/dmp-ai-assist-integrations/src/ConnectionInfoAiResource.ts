/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import {
  type IConnectionInfoParams,
  ConnectionInfoResource,
  isConnectionInfoParamEqual,
} from '@cloudbeaver/core-connections';
import { injectable } from '@cloudbeaver/core-di';
import { CachedMapResource, type ResourceKey, ResourceKeyUtils } from '@cloudbeaver/core-resource';
import { type AiDataSourceSettingsInput, GraphQLService } from '@cloudbeaver/core-sdk';

/** Subset of `AIDataSourceSettingsInfo` selected by the `ConnectionInfoAiSettings` fragment. */
export interface IConnectionAiSettings {
  mcpEnabled: boolean;
  metaTransferConfirmed: boolean;
  mcpEndpoint?: string | null;
}

@injectable(() => [GraphQLService, ConnectionInfoResource])
export class ConnectionInfoAiResource extends CachedMapResource<IConnectionInfoParams, IConnectionAiSettings> {
  constructor(
    private readonly graphQLService: GraphQLService,
    connectionInfoResource: ConnectionInfoResource,
  ) {
    super();
    this.sync(connectionInfoResource);
  }

  async save(key: IConnectionInfoParams, settings: AiDataSourceSettingsInput): Promise<IConnectionAiSettings> {
    const { settings: result } = await this.graphQLService.sdk.dmpSaveUserConnectionAiSettings({
      dataSourceId: { projectId: key.projectId, connectionId: key.connectionId },
      settings,
    });

    this.set(key, result);

    return result;
  }

  protected async loader(originalKey: ResourceKey<IConnectionInfoParams>): Promise<Map<IConnectionInfoParams, IConnectionAiSettings>> {
    const keys = ResourceKeyUtils.toList(this.aliases.transformToKey(originalKey));

    for (const key of keys) {
      const { settings } = await this.graphQLService.sdk.dmpGetUserConnectionAiSettings({
        dataSourceId: { projectId: key.projectId, connectionId: key.connectionId },
      });

      this.set(key, settings);
    }

    return this.data;
  }

  override isKeyEqual(param: IConnectionInfoParams, second: IConnectionInfoParams): boolean {
    return isConnectionInfoParamEqual(param, second);
  }

  protected validateKey(key: IConnectionInfoParams): boolean {
    return typeof key === 'object' && typeof key.projectId === 'string' && typeof key.connectionId === 'string';
  }
}
