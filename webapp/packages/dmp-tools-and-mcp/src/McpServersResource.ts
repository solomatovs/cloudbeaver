/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { AppAuthService } from '@cloudbeaver/core-authentication';
import { injectable } from '@cloudbeaver/core-di';
import { CachedDataResource } from '@cloudbeaver/core-resource';
import { type AiToolboxInfo, type AiToolboxSettingsInput, type AiToolSettingsInput, GraphQLService } from '@cloudbeaver/core-sdk';

export type McpServer = AiToolboxInfo;
export type McpServerConfig = AiToolboxSettingsInput;

/**
 * List of MCP servers (toolboxes) configured for the AI client. Each server is an
 * {@link AiToolboxInfo}: id, name, description, internal, enabled, status, statusMessage,
 * configuration ({ url, headers }) and its list of tools.
 */
@injectable(() => [GraphQLService, AppAuthService])
export class McpServersResource extends CachedDataResource<McpServer[]> {
  constructor(
    private readonly graphQLService: GraphQLService,
    appAuthService: AppAuthService,
  ) {
    super(() => []);

    // Per-user data: invalidated on login/logout so one user never sees another's cache
    appAuthService.requireAuthentication(this);
  }

  getServer(id: string): McpServer | undefined {
    return this.data.find(server => server.id === id);
  }

  isNameUsed(id: string): boolean {
    return this.data.some(server => server.id === id);
  }

  async create(config: McpServerConfig): Promise<McpServer> {
    const { result } = await this.graphQLService.sdk.dmpAiSaveToolboxSettings({ mcpSettings: config });
    this.markOutdated();

    return result;
  }

  async update(config: McpServerConfig): Promise<McpServer> {
    const { result } = await this.graphQLService.sdk.dmpAiSaveToolboxSettings({ mcpSettings: config });
    this.markOutdated();

    return result;
  }

  async updateToolsSettings(id: string, tools: AiToolSettingsInput[]): Promise<McpServer> {
    return this.update({ id, tools });
  }

  async deleteServers(ids: string[]): Promise<McpServer[]> {
    const { result } = await this.graphQLService.sdk.dmpDeleteMcpServerSettings({ mcpIds: ids });
    this.setData(result);

    return result;
  }

  protected async loader(): Promise<McpServer[]> {
    const { settings } = await this.graphQLService.sdk.dmpGetMcpServersSettings();

    return settings.servers;
  }
}
