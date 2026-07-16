/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useLayoutEffect, useRef } from 'react';

import { Container, Loader, s, TextPlaceholder, useResource, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { AiMessageType } from '@cloudbeaver/core-sdk';

import { AiChatConversationsService } from '../AiChatConversationsService.js';
import { AiChatMessagesResource } from '../AiChatMessagesResource.js';
import { MessageItem } from './MessageItem.js';
import style from './MessageList.module.css';

/** Distance (px) from the bottom edge within which auto-scroll keeps following the stream. */
const SCROLL_STICK_THRESHOLD = 48;

/**
 * Conversation feed (GAP-12, GAP-13).
 *
 * Streaming happens in place of the message: `AiChatMessagesResource` appends WS chunks
 * (`cb_ai_chat_message_chunk`) into the observable message object, so the corresponding
 * `MessageItem` re-renders incrementally. While the ASSISTANT message exists but has no
 * content yet (or was not created yet), a small inline spinner is shown at the place of
 * the future message instead of a global centered loader. A generation error
 * (`cb_ai_chat_message_error`) turns the message into an Error-role row rendered in the
 * feed, and the conversation becomes sendable again (the resource clears
 * `waitingForResponse`).
 *
 * Auto-scroll follows the stream only while the user is near the bottom; scrolling up
 * pauses it. The user's own new message and a conversation switch always scroll down.
 */
export const MessageList = observer(function MessageList() {
  const translate = useTranslate();
  const styles = useS(style);
  const aiChatConversationsService = useService(AiChatConversationsService);
  const aiChatMessagesResource = useService(AiChatMessagesResource);

  const conversationId = aiChatConversationsService.currentConversationId;
  const listRef = useRef<HTMLDivElement>(null);
  const stickToBottomRef = useRef(true);

  useResource(MessageList, aiChatMessagesResource, conversationId);

  const messages = conversationId ? aiChatMessagesResource.getMessages(conversationId) : [];
  const waiting = aiChatConversationsService.processing;

  const lastMessage = messages[messages.length - 1];
  const pendingAssistant = waiting && lastMessage?.role === AiMessageType.Assistant && !lastMessage.content;
  const visibleMessages = pendingAssistant ? messages.slice(0, -1) : messages;
  // no message yet / just the user's prompt / a finished tool-call result: the next
  // assistant message is being generated somewhere after the last visible row
  const showPendingIndicator =
    waiting && (pendingAssistant || !lastMessage || lastMessage.role === AiMessageType.User || lastMessage.role === AiMessageType.Function);

  const lastMessageId = lastMessage?.id;
  const lastMessageRole = lastMessage?.role;
  // observed here so each streamed chunk triggers the auto-scroll effect below
  const lastMessageContentLength = lastMessage?.content.length ?? 0;

  function scrollToBottom() {
    const element = listRef.current;

    if (element) {
      element.scrollTop = element.scrollHeight;
    }
  }

  function handleScroll() {
    const element = listRef.current;

    if (element) {
      stickToBottomRef.current = element.scrollHeight - element.scrollTop - element.clientHeight < SCROLL_STICK_THRESHOLD;
    }
  }

  useLayoutEffect(() => {
    stickToBottomRef.current = true;
    scrollToBottom();
  }, [conversationId]);

  useLayoutEffect(() => {
    if (lastMessageRole === AiMessageType.User) {
      stickToBottomRef.current = true;
    }

    if (stickToBottomRef.current) {
      scrollToBottom();
    }
  }, [lastMessageId, lastMessageRole, lastMessageContentLength, messages.length, showPendingIndicator]);

  return (
    <Container ref={listRef} className={s(styles, { messageList: true })} vertical noWrap overflow gap dense fill onScroll={handleScroll}>
      {visibleMessages.length === 0 && !showPendingIndicator ? (
        <TextPlaceholder>{translate('plugin_ai_chat_empty_state_placeholder')}</TextPlaceholder>
      ) : (
        visibleMessages.map(message => <MessageItem key={message.id} message={message} />)
      )}
      {showPendingIndicator ? (
        <div className={s(styles, { pendingIndicator: true })} role="status" aria-label={translate('plugin_ai_chat_genegate_message_placeholder')}>
          <Loader small inline />
        </div>
      ) : null}
    </Container>
  );
});
