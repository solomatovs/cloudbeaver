/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { injectable } from '@cloudbeaver/core-di';
import { SqlEditorNavigatorService } from '@cloudbeaver/plugin-sql-editor-navigation-tab';

import { AiChatContextService } from './AiChatContextService.js';
import { AiFunctionsResource, type IAiFunction } from './AiFunctionsResource.js';
import type { IAiChatDataSourceId } from './types.js';

export interface IAiFunctionExecutionOptions {
  /** Connection of the conversation the function call belongs to (falls back to the chat context). */
  connectionKey?: IAiChatDataSourceId | null;
  catalog?: string;
  schema?: string;
}

/**
 * Executes built-in (system) AI functions of type ACTION on the client (navigation).
 *
 * Server side declares them in org.dmp.service.ai/plugin.xml with ids `openSQLEditor` /
 * `openTableDataEditor`; the chat receives them namespaced (`db_openSQLEditor`), so the
 * handler is resolved by the id suffix.
 */
@injectable(() => [AiFunctionsResource, SqlEditorNavigatorService, AiChatContextService])
export class AiFunctionsService {
  constructor(
    private readonly aiFunctionsResource: AiFunctionsResource,
    private readonly sqlEditorNavigatorService: SqlEditorNavigatorService,
    private readonly aiChatContextService: AiChatContextService,
  ) {}

  getFunction(name: string): IAiFunction | undefined {
    return this.aiFunctionsResource.getFunction(name);
  }

  async executeFunction(name: string, args: Record<string, any>, options?: IAiFunctionExecutionOptions): Promise<void> {
    if (!name) {
      throw new Error('Function name is not specified');
    }

    switch (this.getFunctionId(name)) {
      case 'openSQLEditor':
        await this.openSQLEditor(args, options);
        return;
      default:
        throw new Error(`No client handler registered for function "${name}"`);
    }
  }

  /** `db_openSQLEditor` -> `openSQLEditor` */
  private getFunctionId(name: string): string {
    const separator = name.lastIndexOf('_');

    return separator === -1 ? name : name.substring(separator + 1);
  }

  private async openSQLEditor(args: Record<string, any>, options?: IAiFunctionExecutionOptions): Promise<void> {
    const context = this.aiChatContextService.currentContext;
    const connectionKey = options?.connectionKey ?? context?.connectionKey ?? undefined;
    const query = typeof args['sqlText'] === 'string' ? args['sqlText'] : undefined;

    await this.sqlEditorNavigatorService.openNewEditor({
      connectionKey: connectionKey ?? undefined,
      catalogId: options?.catalog ?? context?.catalog,
      schemaId: options?.schema ?? context?.schema,
      query,
    });
  }
}
