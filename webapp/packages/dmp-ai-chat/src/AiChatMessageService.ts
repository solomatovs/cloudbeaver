/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { injectable } from '@cloudbeaver/core-di';
import { type ISyncExecutor, SyncExecutor } from '@cloudbeaver/core-executor';
import type { AiSendChatMessageInfo } from '@cloudbeaver/core-sdk';

import { AiChatConversationsResource } from './AiChatConversationsResource.js';
import { AiChatMessagesResource } from './AiChatMessagesResource.js';
import { AiChatService } from './AiChatService.js';
import { AiChatTabService } from './AiChatTabService.js';
import { EAiFunctionStatus, type IAiChatMessageKey, isConfirmationMessage, isFunctionMessage } from './types.js';

export interface IMessageSendData {
  conversationId: string;
  prompt: string;
}

/** Facade over message sending and function-call statuses. */
@injectable(() => [AiChatService, AiChatMessagesResource, AiChatConversationsResource, AiChatTabService])
export class AiChatMessageService {
  readonly onMessageSend: ISyncExecutor<IMessageSendData>;

  constructor(
    private readonly aiChatService: AiChatService,
    private readonly aiChatMessagesResource: AiChatMessagesResource,
    private readonly aiChatConversationsResource: AiChatConversationsResource,
    private readonly aiChatTabService: AiChatTabService,
  ) {
    this.onMessageSend = new SyncExecutor();
  }

  async sendMessage(conversationId: string, prompt: string): Promise<AiSendChatMessageInfo> {
    this.onMessageSend.execute({ conversationId, prompt });
    return this.aiChatMessagesResource.sendMessage(conversationId, prompt);
  }

  async sendSystemMessage(conversationId: string, type: string, parameters?: Record<string, any>): Promise<AiSendChatMessageInfo> {
    if (!this.aiChatService.isActive) {
      this.aiChatService.togglePanel();
    }
    this.aiChatTabService.selectTab();

    return this.aiChatMessagesResource.sendSystemMessage(conversationId, type, parameters);
  }

  async deleteMessage(conversationId: string, messageId: string): Promise<void> {
    return this.aiChatMessagesResource.deleteMessage(conversationId, messageId);
  }

  getMessageIndex(key: IAiChatMessageKey): number {
    return this.aiChatMessagesResource.getMessageIndex(key);
  }

  getFunctionStatus(key: IAiChatMessageKey): EAiFunctionStatus | null {
    const messages = this.aiChatMessagesResource.getMessages(key.conversationId);
    const index = this.aiChatMessagesResource.getMessageIndex(key);
    const message = messages[index];

    if (!message || !isConfirmationMessage(message)) {
      return null;
    }

    const next = messages[index + 1];
    const conversation = this.aiChatConversationsResource.get(key.conversationId);

    if (!next && conversation?.waitingForResponse) {
      return EAiFunctionStatus.PENDING;
    }

    if (next && isFunctionMessage(next)) {
      return EAiFunctionStatus.CONFIRMED;
    }

    return EAiFunctionStatus.REJECTED;
  }

  isFunctionConfirmationRequired(key: IAiChatMessageKey): boolean {
    return this.aiChatMessagesResource.isExternalFunction(key) && this.getFunctionStatus(key) === EAiFunctionStatus.PENDING;
  }
}
