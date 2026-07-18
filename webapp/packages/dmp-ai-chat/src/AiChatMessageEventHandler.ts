/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { injectable } from '@cloudbeaver/core-di';
import { type ISessionEvent, SessionEventSource, SessionEventTopic, TopicEventHandler } from '@cloudbeaver/core-root';
import type { AiFunctionCall, AiFunctionConfirmation, AiFunctionResult, AiMessageType } from '@cloudbeaver/core-sdk';

/** Incoming AI chat server event (spread AIMessage fields + streaming fields). */
export interface IAiChatServerEvent extends ISessionEvent {
  conversationId: string;
  messageId: string;
  role?: AiMessageType;
  content?: string;
  displayMessage?: string;
  time?: string;
  functionCall?: AiFunctionCall;
  functionResult?: AiFunctionResult;
  functionConfirmation?: AiFunctionConfirmation;
  /** streaming chunk (CbAiChatMessageChunk) */
  chunk?: string;
  completed?: boolean;
  /** true when the chunk is a reasoning (chain-of-thought) delta rather than answer text */
  reasoning?: boolean;
  /** error message (CbAiChatMessageError) */
  errorMessage?: string;
}

/**
 * Subscribes to the `cb_ai` WS topic for incoming AI chat server events and emits
 * client events (e.g. `cb_client_ai_function_call_confirmation`).
 */
@injectable(() => [SessionEventSource])
export class AiChatMessageEventHandler extends TopicEventHandler<IAiChatServerEvent, ISessionEvent> {
  constructor(sessionEventSource: SessionEventSource) {
    super(SessionEventTopic.CbAi, sessionEventSource);
  }

  map(event: any): IAiChatServerEvent {
    return event;
  }
}
