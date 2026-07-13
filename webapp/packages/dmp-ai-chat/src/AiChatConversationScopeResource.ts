/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { AppAuthService } from '@cloudbeaver/core-authentication';
import { injectable } from '@cloudbeaver/core-di';
import { CachedMapResource, type ResourceKey, ResourceKeyUtils } from '@cloudbeaver/core-resource';
import { type AiDatabaseScope, GraphQLService } from '@cloudbeaver/core-sdk';

import { AiChatConversationsResource } from './AiChatConversationsResource.js';

export interface IAiChatConversationScope {
  scope?: AiDatabaseScope | null;
  customObjectIds?: string[] | null;
}

@injectable(() => [GraphQLService, AiChatConversationsResource, AppAuthService])
export class AiChatConversationScopeResource extends CachedMapResource<string, IAiChatConversationScope> {
  constructor(
    private readonly graphQLService: GraphQLService,
    private readonly aiChatConversationsResource: AiChatConversationsResource,
    appAuthService: AppAuthService,
  ) {
    super();
    appAuthService.requireAuthentication(this);
  }

  async updateScope(conversationId: string, scope: AiDatabaseScope, customObjectIds?: string[]): Promise<void> {
    await this.aiChatConversationsResource.updateConversation(conversationId, {
      settings: { scope, customObjectIds },
    });
    this.set(conversationId, { scope, customObjectIds });
  }

  protected async loader(key: ResourceKey<string>): Promise<Map<string, IAiChatConversationScope>> {
    await ResourceKeyUtils.forEachAsync(key, async conversationId => {
      const { result } = await this.graphQLService.sdk.dmpGetChatConversationScope({ conversationId: String(conversationId) });
      this.set(String(conversationId), {
        scope: result?.settings?.scope,
        customObjectIds: result?.settings?.customObjectIds,
      });
    });

    return this.data;
  }

  protected validateKey(key: string): boolean {
    return typeof key === 'string';
  }
}
