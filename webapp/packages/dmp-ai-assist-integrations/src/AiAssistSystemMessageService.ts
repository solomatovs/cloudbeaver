/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import type { IConnectionInfoParams } from '@cloudbeaver/core-connections';
import { injectable } from '@cloudbeaver/core-di';
import { GraphQLService } from '@cloudbeaver/core-sdk';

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
 * Thin facade that reproduces the assist-integration entry-point of the chat plugin:
 * create a conversation bound to a data source with the appropriate prompt generator and
 * push a system message into it.
 *
 * NOTE: in the fully integrated EE build this delegates to
 * `@cloudbeaver/dmp-ai-chat` `AiChatMessageService.sendSystemMessage` (which additionally
 * activates the chat side-panel and selects its tab). Here we talk to the shared SDK directly
 * so the plugin stays self-contained; panel activation is left to the chat plugin when present.
 */
@injectable(() => [GraphQLService])
export class AiAssistSystemMessageService {
  constructor(private readonly graphQLService: GraphQLService) {}

  async createConversation(dataSourceId: IConnectionInfoParams, promptGeneratorId: AiIntegrationPromptGenerator): Promise<string> {
    const { conversation } = await this.graphQLService.sdk.dmpCreateChatConversation({
      config: {
        dataSourceId: { projectId: dataSourceId.projectId, connectionId: dataSourceId.connectionId },
        promptGeneratorId,
      },
    });

    return conversation.id;
  }

  async sendSystemMessage(conversationId: string, type: AiSystemMessageType, parameters?: Record<string, any>): Promise<void> {
    await this.graphQLService.sdk.dmpSendConversationSystemMessage({
      conversationId,
      type,
      parameters,
    });
  }

  /** Create a fresh conversation for the given integration and immediately emit its system message. */
  async startSystemMessage(
    dataSourceId: IConnectionInfoParams,
    promptGeneratorId: AiIntegrationPromptGenerator,
    type: AiSystemMessageType,
    parameters?: Record<string, any>,
  ): Promise<string> {
    const conversationId = await this.createConversation(dataSourceId, promptGeneratorId);
    await this.sendSystemMessage(conversationId, type, parameters);

    return conversationId;
  }
}
