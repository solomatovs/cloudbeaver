/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { type AiDatabaseScope, type AiFunctionCall, type AiFunctionConfirmation, type AiFunctionResult, AiMessageType } from '@cloudbeaver/core-sdk';

export interface IAiChatDataSourceId {
  projectId: string;
  connectionId: string;
}

export interface IAiChatConversationSettings {
  metaTransferConfirmed?: boolean;
  customObjectIds?: string[] | null;
  scope?: AiDatabaseScope | null;
}

/** Shape of the `AiChatConversation` GraphQL fragment. */
export interface IAiChatConversation {
  id: string;
  caption: string;
  time: any;
  dataSourceId?: IAiChatDataSourceId | null;
  settings?: IAiChatConversationSettings | null;
  waitingForResponse: boolean;
  systemMessageType?: string | null;
  metrics?: { totalInputTokens: number; totalOutputTokens: number } | null;
}

/** Shape of the `AiChatMessage` GraphQL fragment. */
export interface IAiChatMessage {
  conversationId: string;
  id: string;
  role: AiMessageType;
  content: string;
  /** Streamed chain-of-thought, shown in a collapsible block above the answer. */
  reasoning?: string;
  displayMessage: string;
  time?: any;
  functionCall?: AiFunctionCall | null;
  functionResult?: AiFunctionResult | null;
  functionConfirmation?: AiFunctionConfirmation | null;
}

export interface IAiChatMessageKey {
  id: string;
  conversationId: string;
}

export enum EAiFunctionStatus {
  PENDING = 'PENDING',
  CONFIRMED = 'CONFIRMED',
  REJECTED = 'REJECTED',
}

export function createMessageKey(messageId: string, conversationId: string): IAiChatMessageKey {
  return { id: messageId, conversationId };
}

export function isConfirmationMessage(message: IAiChatMessage): boolean {
  return message.role === AiMessageType.Confirmation;
}

export function isFunctionMessage(message: IAiChatMessage): boolean {
  return message.role === AiMessageType.Function;
}
