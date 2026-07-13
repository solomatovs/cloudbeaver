/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { runInAction } from 'mobx';

import { AppAuthService } from '@cloudbeaver/core-authentication';
import { injectable } from '@cloudbeaver/core-di';
import { CachedMapResource, type ResourceKey, ResourceKeyUtils, resourceKeyList } from '@cloudbeaver/core-resource';
import { type AiChatConversationInput, GraphQLService } from '@cloudbeaver/core-sdk';

import type { IAiChatConversation, IAiChatDataSourceId } from './types.js';

@injectable(() => [GraphQLService, AppAuthService])
export class AiChatConversationsResource extends CachedMapResource<string, IAiChatConversation> {
  constructor(
    private readonly graphQLService: GraphQLService,
    appAuthService: AppAuthService,
  ) {
    super();
    appAuthService.requireAuthentication(this);
  }

  async loadConversations(dataSourceId?: IAiChatDataSourceId | null): Promise<IAiChatConversation[]> {
    const { conversations } = await this.graphQLService.sdk.dmpGetChatConversations({
      dataSourceId: dataSourceId ?? undefined,
    });

    runInAction(() => {
      this.set(
        resourceKeyList(conversations.map(conversation => conversation.id)),
        conversations as IAiChatConversation[],
      );
    });

    return conversations as IAiChatConversation[];
  }

  async createConversation(dataSourceId?: IAiChatDataSourceId | null, promptGeneratorId?: string): Promise<IAiChatConversation> {
    const config: AiChatConversationInput = {
      dataSourceId: dataSourceId ?? undefined,
      promptGeneratorId,
    };

    const { conversation } = await this.graphQLService.sdk.dmpCreateChatConversation({ config });

    this.set(conversation.id, conversation as IAiChatConversation);

    return conversation as IAiChatConversation;
  }

  async updateConversation(conversationId: string, config: AiChatConversationInput): Promise<IAiChatConversation> {
    const { conversation } = await this.graphQLService.sdk.dmpUpdateChatConversation({ conversationId, config });

    this.set(conversationId, conversation as IAiChatConversation);

    return conversation as IAiChatConversation;
  }

  async deleteConversation(conversationId: string): Promise<void> {
    await this.graphQLService.sdk.dmpDeleteChatConversation({ conversationId });
    this.delete(conversationId);
  }

  protected async loader(key: ResourceKey<string>): Promise<Map<string, IAiChatConversation>> {
    await ResourceKeyUtils.forEachAsync(key, async conversationId => {
      const { conversation } = await this.graphQLService.sdk.dmpGetChatConversation({ conversationId: String(conversationId) });

      if (conversation) {
        this.set(String(conversationId), conversation as IAiChatConversation);
      }
    });

    return this.data;
  }

  protected validateKey(key: string): boolean {
    return typeof key === 'string';
  }
}
