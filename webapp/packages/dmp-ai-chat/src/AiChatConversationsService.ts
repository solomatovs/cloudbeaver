/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { computed, makeObservable, observable } from 'mobx';

import { injectable } from '@cloudbeaver/core-di';
import { type AiChatConversationInput, type AiDatabaseScope } from '@cloudbeaver/core-sdk';

import { AiChatContextService } from './AiChatContextService.js';
import { AiChatConversationsResource } from './AiChatConversationsResource.js';
import type { IAiChatConversation, IAiChatDataSourceId } from './types.js';

/** Session-level "current conversation" state and its actions. */
@injectable(() => [AiChatContextService, AiChatConversationsResource])
export class AiChatConversationsService {
  private conversationId: string | null;

  get contextConversations(): IAiChatConversation[] {
    const context = this.aiChatContextService.currentContext;
    const all = this.aiChatConversationsResource.values;

    const filtered = context?.connectionKey
      ? all.filter(
          conversation =>
            conversation.dataSourceId?.connectionId === context.connectionKey?.connectionId &&
            conversation.dataSourceId?.projectId === context.connectionKey?.projectId,
        )
      : all;

    return [...filtered].sort((a, b) => new Date(b.time).getTime() - new Date(a.time).getTime());
  }

  get defaultConversation(): IAiChatConversation | null {
    return this.contextConversations[0] ?? null;
  }

  get currentConversationId(): string | null {
    return this.conversationId ?? this.defaultConversation?.id ?? null;
  }

  get currentConversation(): IAiChatConversation | null {
    const id = this.currentConversationId;
    return id ? (this.aiChatConversationsResource.get(id) ?? null) : null;
  }

  get processing(): boolean {
    return this.currentConversation?.waitingForResponse ?? false;
  }

  constructor(
    private readonly aiChatContextService: AiChatContextService,
    private readonly aiChatConversationsResource: AiChatConversationsResource,
  ) {
    this.conversationId = null;

    makeObservable<this, 'conversationId'>(this, {
      conversationId: observable.ref,
      contextConversations: computed,
      defaultConversation: computed,
      currentConversationId: computed,
      currentConversation: computed,
      processing: computed,
    });

    this.aiChatContextService.onContextChange.addHandler(() => {
      this.conversationId = null;
    });
  }

  selectConversation(conversationId: string | null): void {
    this.conversationId = conversationId;
  }

  async createConversation(connectionKey?: IAiChatDataSourceId | null, promptGeneratorId?: string): Promise<IAiChatConversation> {
    const conversation = await this.aiChatConversationsResource.createConversation(connectionKey, promptGeneratorId);
    this.selectConversation(conversation.id);
    return conversation;
  }

  async deleteConversation(conversationId: string): Promise<void> {
    await this.aiChatConversationsResource.deleteConversation(conversationId);

    if (this.conversationId === conversationId) {
      this.conversationId = null;
    }
  }

  async updateConversation(conversationId: string, config: AiChatConversationInput): Promise<void> {
    await this.aiChatConversationsResource.updateConversation(conversationId, config);
  }

  async updateConversationScope(conversationId: string, scope: AiDatabaseScope, customObjectIds?: string[]): Promise<void> {
    await this.aiChatConversationsResource.updateConversation(conversationId, {
      settings: { scope, customObjectIds },
    });
  }
}
