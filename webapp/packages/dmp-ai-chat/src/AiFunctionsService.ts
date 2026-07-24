/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { injectable } from '@cloudbeaver/core-di';
import { LocalizationService } from '@cloudbeaver/core-localization';
import { NavNodeManagerService } from '@cloudbeaver/core-navigation-tree';
import { LocalStorageSqlDataSource } from '@cloudbeaver/plugin-sql-editor';
import { SqlEditorNavigatorService } from '@cloudbeaver/plugin-sql-editor-navigation-tab';

import { AiChatContextService } from './AiChatContextService.js';
import { AiChatConversationsResource } from './AiChatConversationsResource.js';
import { AiChatConversationsService } from './AiChatConversationsService.js';
import { AiFunctionsResource, type IAiFunction } from './AiFunctionsResource.js';

export interface IAiOpenTableDataEditorParams {
  objectName: string;
  /**
   * Node uri produced by the server-side parameter transformer: the ACTION result carries the
   * call arguments, and a transformed value is stored under `<parameter>_<transformerSuffix>`
   * (AIFunctionCall.transformArguments + WebAIParamTransformerObjectNameToNodePath).
   */
  objectName_nodePath: string;
}

export interface IAiOpenSQLEditorParams {
  sqlText?: string;
}

export type AiFunctionParams = IAiOpenTableDataEditorParams | IAiOpenSQLEditorParams;

/** Client-side (navigation) AI functions, keyed by full function id — EE keeps the same map. */
const FUNCTION_PARAMETERS: Record<string, string[]> = {
  db_openTableDataEditor: ['objectName', 'objectName_nodePath'],
  db_openSQLEditor: [],
};

export function isKnownAiFunction(name: string): boolean {
  return name in FUNCTION_PARAMETERS;
}

export function validateAiFunctionParams(name: string, params: Record<string, any> | null | undefined): boolean {
  const required = FUNCTION_PARAMETERS[name];

  if (!required) {
    return false;
  }

  return required.every(key => typeof params?.[key] === 'string');
}

/**
 * Executes built-in (system) AI functions of type ACTION on the client (navigation).
 *
 * Functions are declared server-side in org.dmp.service.ai/plugin.xml (`openSQLEditor`,
 * `openTableDataEditor`) and reach the chat namespaced (`db_openSQLEditor`). The server runs
 * headless and never performs ACTION functions itself — it returns the (transformed) call
 * arguments as the result and the client does the navigation.
 */
@injectable(() => [
  NavNodeManagerService,
  AiFunctionsResource,
  AiChatContextService,
  SqlEditorNavigatorService,
  AiChatConversationsService,
  LocalizationService,
  AiChatConversationsResource,
])
export class AiFunctionsService {
  constructor(
    private readonly navNodeManagerService: NavNodeManagerService,
    private readonly aiFunctionsResource: AiFunctionsResource,
    private readonly aiChatContextService: AiChatContextService,
    private readonly sqlEditorNavigatorService: SqlEditorNavigatorService,
    private readonly aiChatConversationsService: AiChatConversationsService,
    private readonly localizationService: LocalizationService,
    private readonly aiChatConversationsResource: AiChatConversationsResource,
  ) {}

  getFunction(name: string): IAiFunction | undefined {
    return this.aiFunctionsResource.getFunction(name);
  }

  async executeFunction(name: string, params: Record<string, any>): Promise<void> {
    if (!isKnownAiFunction(name)) {
      throw new Error(`Unknown function: ${name}`);
    }

    if (!validateAiFunctionParams(name, params)) {
      throw new Error(`Missing required parameters for function ${name}`);
    }

    switch (name) {
      case 'db_openTableDataEditor':
        await this.openEntity(params as IAiOpenTableDataEditorParams);
        return;
      case 'db_openSQLEditor':
        await this.openEditor(params as IAiOpenSQLEditorParams);
        return;
    }
  }

  private async openEntity(params: IAiOpenTableDataEditorParams): Promise<void> {
    await this.navNodeManagerService.navToNode(params.objectName_nodePath);
  }

  private async openEditor(params: IAiOpenSQLEditorParams): Promise<void> {
    const context = this.aiChatContextService.currentContext;
    const conversationId = this.aiChatConversationsService.currentConversationId;

    let name = this.localizationService.translate('plugin_ai_chat_editor_name');

    if (conversationId) {
      const conversation = this.aiChatConversationsResource.get(conversationId);

      if (conversation) {
        name += ` (${conversation.caption})`;
      }
    }

    await this.sqlEditorNavigatorService.openNewEditor({
      connectionKey: context?.connectionKey ?? undefined,
      dataSourceKey: LocalStorageSqlDataSource.key,
      query: params.sqlText,
      name,
    });
  }
}
