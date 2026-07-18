/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { runInAction } from 'mobx';

import { AppAuthService } from '@cloudbeaver/core-authentication';
import { injectable } from '@cloudbeaver/core-di';
import { type ISyncExecutor, SyncExecutor } from '@cloudbeaver/core-executor';
import { LocalizationService } from '@cloudbeaver/core-localization';
import { CachedMapResource, type ResourceKey, ResourceKeyUtils } from '@cloudbeaver/core-resource';
import { ClientEventId, ServerEventId } from '@cloudbeaver/core-root';
import { type AiSendChatMessageInfo, AiFunctionType, AiMessageType, GraphQLService } from '@cloudbeaver/core-sdk';

import { AiChatConversationsResource } from './AiChatConversationsResource.js';
import { AiChatMessageEventHandler } from './AiChatMessageEventHandler.js';
import { AiFunctionsResource } from './AiFunctionsResource.js';
import { createMessageKey, type IAiChatMessage, type IAiChatMessageKey, isConfirmationMessage } from './types.js';

export interface IMessageStreamData {
  state: 'start' | 'end';
  param: IAiChatMessageKey;
}

/**
 * Core of the AI chat: stores per-conversation messages, subscribes to WS chat events,
 * appends streamed chunks and drives the tool-call confirmation loop.
 */
@injectable(() => [
  GraphQLService,
  LocalizationService,
  AiChatMessageEventHandler,
  AiFunctionsResource,
  AiChatConversationsResource,
  AppAuthService,
])
export class AiChatMessagesResource extends CachedMapResource<string, IAiChatMessage[]> {
  readonly onMessageStream: ISyncExecutor<IMessageStreamData>;

  constructor(
    private readonly graphQLService: GraphQLService,
    private readonly localizationService: LocalizationService,
    private readonly aiChatMessageEventHandler: AiChatMessageEventHandler,
    private readonly aiFunctionsResource: AiFunctionsResource,
    private readonly aiChatConversationsResource: AiChatConversationsResource,
    appAuthService: AppAuthService,
  ) {
    super();
    appAuthService.requireAuthentication(this);

    this.onMessageStream = new SyncExecutor();

    // 1. New message from server
    this.aiChatMessageEventHandler.onEvent(
      ServerEventId.CbAiChatMessage,
      event => {
        const key = createMessageKey(event.messageId, event.conversationId);

        runInAction(() => {
          const message: IAiChatMessage = {
            conversationId: event.conversationId,
            id: event.messageId,
            role: event.role ?? AiMessageType.Assistant,
            content: event.content ?? '',
            reasoning: '',
            displayMessage: event.displayMessage ?? event.content ?? '',
            time: event.time,
            functionCall: event.functionCall,
            functionResult: event.functionResult,
            functionConfirmation: event.functionConfirmation,
          };

          const existing = this.getMessage(key);
          if (existing) {
            // aiSendChatMessage returns an assistant placeholder that shares the id of the
            // message the server later pushes over WS (a CONFIRMATION when a tool call is
            // needed). Dropping the WS event would lose the real role/functionConfirmation and
            // the conversation would hang, so upgrade the stored message in place instead.
            Object.assign(existing, message);
          } else {
            this.addMessages(event.conversationId, [message]);
          }

          const conversation = this.aiChatConversationsResource.get(event.conversationId);
          if (conversation) {
            conversation.waitingForResponse =
              message.role === AiMessageType.Assistant ||
              message.role === AiMessageType.Confirmation ||
              message.functionResult?.type === AiFunctionType.Information;
          }

          // auto-confirm built-in (system) functions
          this.maybeAutoConfirmPending(event.conversationId);
        });
      },
      undefined,
      this,
    );

    // 2. Streaming chunks
    this.aiChatMessageEventHandler.onEvent(
      ServerEventId.CbAiChatMessageChunk,
      event => {
        const key = createMessageKey(event.messageId, event.conversationId);
        const message = this.getMessage(key);

        runInAction(() => {
          if (event.chunk && message) {
            const conversation = this.aiChatConversationsResource.get(event.conversationId);

            if (conversation?.waitingForResponse && message.content === '' && (message.reasoning ?? '') === '') {
              this.onMessageStream.execute({ state: 'start', param: key });
            }

            if (event.reasoning) {
              // chain-of-thought delta — streamed into a separate collapsible block
              message.reasoning = (message.reasoning ?? '') + event.chunk;
            } else {
              message.content += event.chunk;
            }
          }

          if (event.completed) {
            this.onMessageStream.execute({ state: 'end', param: key });
          }
        });
      },
      undefined,
      this,
    );

    // 3. Generation error
    this.aiChatMessageEventHandler.onEvent(
      ServerEventId.CbAiChatMessageError,
      event => {
        const key = createMessageKey(event.messageId, event.conversationId);
        const message = this.getMessage(key);

        runInAction(() => {
          if (message) {
            message.role = AiMessageType.Error;
            message.content = event.errorMessage ?? this.localizationService.translate('plugin_ai_chat_generate_response_error');
          }

          this.onMessageStream.execute({ state: 'end', param: key });
        });
      },
      undefined,
      this,
    );

    // 4. Stream end -> clear waiting flag
    this.onMessageStream.addHandler(data => {
      if (data.state === 'end') {
        const conversation = this.aiChatConversationsResource.get(data.param.conversationId);
        if (conversation) {
          conversation.waitingForResponse = false;
        }
      }
    });
  }

  getMessages(conversationId: string): IAiChatMessage[] {
    return this.get(conversationId) ?? [];
  }

  getMessage(key: IAiChatMessageKey): IAiChatMessage | undefined {
    return this.getMessages(key.conversationId).find(message => message.id === key.id);
  }

  getMessageIndex(key: IAiChatMessageKey): number {
    return this.getMessages(key.conversationId).findIndex(message => message.id === key.id);
  }

  addMessages(conversationId: string, messages: IAiChatMessage[]): void {
    runInAction(() => {
      const existing = this.getMessages(conversationId);
      const ids = new Set(existing.map(message => message.id));
      const merged = [...existing];

      for (const message of messages) {
        if (!ids.has(message.id)) {
          merged.push(message);
          ids.add(message.id);
        }
      }

      this.set(conversationId, merged);
    });
  }

  async sendMessage(conversationId: string, prompt: string): Promise<AiSendChatMessageInfo> {
    const { message } = await this.graphQLService.sdk.dmpSendConversationMessage({ conversationId, prompt });

    this.applySendResult(conversationId, message as AiSendChatMessageInfo);

    return message as AiSendChatMessageInfo;
  }

  async sendSystemMessage(conversationId: string, type: string, parameters?: Record<string, any>): Promise<AiSendChatMessageInfo> {
    const { result } = await this.graphQLService.sdk.dmpSendConversationSystemMessage({ conversationId, type, parameters });

    this.applySendResult(conversationId, result as AiSendChatMessageInfo);

    return result as AiSendChatMessageInfo;
  }

  async deleteMessage(conversationId: string, messageId: string): Promise<void> {
    await this.graphQLService.sdk.dmpDeleteChatConversationMessage({ conversationId, messageId });

    runInAction(() => {
      this.set(
        conversationId,
        this.getMessages(conversationId).filter(message => message.id !== messageId),
      );
    });
    this.markOutdated(conversationId);
  }

  /** Emits a tool-call confirmation/decline over the WebSocket. */
  processFunctionCall(key: IAiChatMessageKey, confirmed: boolean): void {
    const message = this.getMessage(key);

    if (!message || !isConfirmationMessage(message) || !message.functionConfirmation) {
      return;
    }

    const ids = message.functionConfirmation.functionCalls.map(call => call.id);
    const event: any = {
      id: ClientEventId.CbClientAiFunctionCallConfirmation,
      conversationId: key.conversationId,
      messageId: key.id,
    };

    if (confirmed) {
      event.confirmedFunctionCalls = ids;
    } else {
      event.declinedFunctionCalls = ids;
    }

    this.aiChatMessageEventHandler.emit(event);

    if (!confirmed) {
      const conversation = this.aiChatConversationsResource.get(key.conversationId);
      if (conversation) {
        conversation.waitingForResponse = false;
      }
    }
  }

  /**
   * Auto-confirms a CONFIRMATION message when all of its tool calls are built-in
   * (system) functions. The system/external classification lives in the functions
   * catalog (`AiFunctionsResource`) which is loaded lazily, so the decision has to
   * wait for the catalog: deciding synchronously against a not-yet-loaded catalog
   * classified every `db_*` call as external, no confirmation was ever emitted and
   * the server kept waiting while the UI showed only a spinner.
   */
  private async autoConfirmSystemFunctions(key: IAiChatMessageKey): Promise<void> {
    // catalog load failure falls back to manual confirmation buttons
    await this.aiFunctionsResource.load();

    if (!this.isExternalFunction(key)) {
      this.processFunctionCall(key, true);
    }
  }

  /** Keys already auto-confirmed in this session — the server must not receive a duplicate confirmation. */
  private readonly autoConfirmAttempted = new Set<string>();

  /**
   * Auto-confirms the trailing unanswered CONFIRMATION of a conversation regardless of
   * how it reached the store: the WS handler dedupes messages that already arrived via a
   * concurrent GraphQL reload, so hooking only the WS path misses exactly those messages.
   * Only the LAST message is considered — an answered confirmation is followed by
   * FUNCTION/ASSISTANT messages and therefore never matches.
   */
  private maybeAutoConfirmPending(conversationId: string): void {
    const messages = this.getMessages(conversationId);
    const last = messages[messages.length - 1];

    if (!last || !isConfirmationMessage(last)) {
      return;
    }

    const dedupeKey = `${conversationId}:${last.id}`;

    if (this.autoConfirmAttempted.has(dedupeKey)) {
      return;
    }
    this.autoConfirmAttempted.add(dedupeKey);

    this.autoConfirmSystemFunctions(createMessageKey(last.id, conversationId)).catch(() => {});
  }

  /** Returns true when at least one of the message's function calls is a non-system (external/MCP) function. */
  isExternalFunction(key: IAiChatMessageKey): boolean {
    const message = this.getMessage(key);

    if (!message || !isConfirmationMessage(message) || !message.functionConfirmation) {
      return false;
    }

    return message.functionConfirmation.functionCalls.some(call => !this.aiFunctionsResource.isSystemFunction(call.functionName));
  }

  protected async loader(key: ResourceKey<string>): Promise<Map<string, IAiChatMessage[]>> {
    await ResourceKeyUtils.forEachAsync(key, async conversationId => {
      const { result } = await this.graphQLService.sdk.dmpGetChatConversationMessages({ conversationId: String(conversationId) });
      const messages = (result?.messages ?? []) as IAiChatMessage[];
      this.set(String(conversationId), messages);
      this.maybeAutoConfirmPending(String(conversationId));
    });

    return this.data;
  }

  protected validateKey(key: string): boolean {
    return typeof key === 'string';
  }

  private applySendResult(conversationId: string, info: AiSendChatMessageInfo): void {
    runInAction(() => {
      const existing = this.aiChatConversationsResource.get(conversationId);
      if (existing && info.conversation) {
        existing.caption = info.conversation.caption;
        existing.time = info.conversation.time;
        existing.waitingForResponse = info.conversation.waitingForResponse;
      }

      const messages: IAiChatMessage[] = [];
      if (info.userMessage) {
        messages.push(info.userMessage as unknown as IAiChatMessage);
      }
      if (info.assistantMessage) {
        messages.push(info.assistantMessage as unknown as IAiChatMessage);
      }

      this.addMessages(conversationId, messages);
    });
  }
}
