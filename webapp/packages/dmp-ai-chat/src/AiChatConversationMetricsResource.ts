/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { AppAuthService } from '@cloudbeaver/core-authentication';
import { injectable } from '@cloudbeaver/core-di';
import { CachedMapResource, type ResourceKey, ResourceKeyUtils } from '@cloudbeaver/core-resource';
import { GraphQLService } from '@cloudbeaver/core-sdk';

export interface IAiChatConversationMetrics {
  totalInputTokens: number;
  totalOutputTokens: number;
}

@injectable(() => [GraphQLService, AppAuthService])
export class AiChatConversationMetricsResource extends CachedMapResource<string, IAiChatConversationMetrics> {
  constructor(
    private readonly graphQLService: GraphQLService,
    appAuthService: AppAuthService,
  ) {
    super();
    appAuthService.requireAuthentication(this);
  }

  protected async loader(key: ResourceKey<string>): Promise<Map<string, IAiChatConversationMetrics>> {
    await ResourceKeyUtils.forEachAsync(key, async conversationId => {
      const { result } = await this.graphQLService.sdk.dmpGetChatConversationMetrics({ conversationId: String(conversationId) });
      this.set(String(conversationId), {
        totalInputTokens: result?.metrics?.totalInputTokens ?? 0,
        totalOutputTokens: result?.metrics?.totalOutputTokens ?? 0,
      });
    });

    return this.data;
  }

  protected validateKey(key: string): boolean {
    return typeof key === 'string';
  }
}
