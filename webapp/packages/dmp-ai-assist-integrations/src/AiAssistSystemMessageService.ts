/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { ConfirmationDialog } from '@cloudbeaver/core-blocks';
import type { IConnectionInfoParams } from '@cloudbeaver/core-connections';
import { injectable } from '@cloudbeaver/core-di';
import { CommonDialogService, DialogueStateResult } from '@cloudbeaver/core-dialogs';
import { AiChatContextService, AiChatConversationsService, AiChatMessageService } from '@cloudbeaver/dmp-ai-chat';

import { ConnectionInfoAiResource } from './ConnectionInfoAiResource.js';

/**
 * System message types accepted by `aiSendSystemChatMessage`.
 * @see 02-enums-events-sdk.md (`sendConversationSystemMessage` type)
 */
export enum AiSystemMessageType {
  Describe = 'DESCRIBE',
  Error = 'ERROR',
  ExplainQuery = 'EXPLAIN_QUERY',
  ExplainExecutionPlan = 'EXPLAIN_EXECUTION_PLAN',
}

/**
 * Prompt generators used by the assist integrations (`AIChatConversationInput.promptGeneratorId`).
 * @see 03-services-resources.md §4 (`oc` enum)
 */
export enum AiIntegrationPromptGenerator {
  SqlFix = 'sql-fix',
  SqlExplain = 'sql-explain',
  ObjectDescribe = 'object-describe',
  SqlExecutionPlan = 'sql-plan-explain',
}

/**
 * Assist-integration entry-point of the chat plugin: create a conversation bound to a
 * data source with the appropriate prompt generator and push a system message into it.
 *
 * Delegates to `@cloudbeaver/dmp-ai-chat` services so that the chat side-panel is
 * activated, the chat context switches to the target connection and the freshly
 * created conversation becomes the selected one (EE parity).
 */
@injectable(() => [AiChatContextService, AiChatConversationsService, AiChatMessageService, ConnectionInfoAiResource, CommonDialogService])
export class AiAssistSystemMessageService {
  constructor(
    private readonly aiChatContextService: AiChatContextService,
    private readonly aiChatConversationsService: AiChatConversationsService,
    private readonly aiChatMessageService: AiChatMessageService,
    private readonly connectionInfoAiResource: ConnectionInfoAiResource,
    private readonly commonDialogService: CommonDialogService,
  ) {}

  /**
   * Create a fresh conversation for the given integration and immediately emit its system message.
   * Returns the conversation id, or `null` when the user declined the metadata transfer confirmation.
   */
  async startSystemMessage(
    dataSourceId: IConnectionInfoParams,
    promptGeneratorId: AiIntegrationPromptGenerator,
    type: AiSystemMessageType,
    parameters?: Record<string, any>,
  ): Promise<string | null> {
    const connectionKey = { projectId: dataSourceId.projectId, connectionId: dataSourceId.connectionId };

    // the server rejects prompts ("AI services restricted ...") until the metadata transfer
    // is confirmed for the connection, so ask the user first (EE parity)
    const confirmed = await this.ensureMetaTransferConfirmed(connectionKey);

    if (!confirmed) {
      return null;
    }

    const currentKey = this.aiChatContextService.currentContext?.connectionKey;

    // switch the chat context to the target connection so the new conversation is visible
    // in the panel's conversation list (setContext resets the current conversation selection,
    // so it must happen before createConversation selects the new one)
    if (currentKey?.projectId !== connectionKey.projectId || currentKey?.connectionId !== connectionKey.connectionId) {
      this.aiChatContextService.setContext({ connectionKey });
    }

    const conversation = await this.aiChatConversationsService.createConversation(connectionKey, promptGeneratorId);
    await this.aiChatMessageService.sendSystemMessage(conversation.id, type, parameters);

    return conversation.id;
  }

  private async ensureMetaTransferConfirmed(connectionKey: IConnectionInfoParams): Promise<boolean> {
    const settings = await this.connectionInfoAiResource.load(connectionKey);

    if (settings?.metaTransferConfirmed) {
      return true;
    }

    const result = await this.commonDialogService.open(ConfirmationDialog, {
      title: 'plugin_ai_assist_integrations_meta_transfer_title',
      message: 'plugin_ai_assist_integrations_meta_transfer_message',
      confirmActionText: 'ui_yes',
    });

    if (result.status !== DialogueStateResult.Resolved) {
      return false;
    }

    await this.connectionInfoAiResource.save(connectionKey, { metaTransferConfirmed: true });

    return true;
  }
}
