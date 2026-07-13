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

import { AiChatConversationsService } from '../AiChatConversationsService.js';
import { AiChatMessagesResource } from '../AiChatMessagesResource.js';
import { MessageItem } from './MessageItem.js';
import style from './MessageList.module.css';

export const MessageList = observer(function MessageList() {
  const translate = useTranslate();
  const styles = useS(style);
  const aiChatConversationsService = useService(AiChatConversationsService);
  const aiChatMessagesResource = useService(AiChatMessagesResource);

  const conversationId = aiChatConversationsService.currentConversationId;
  const listRef = useRef<HTMLDivElement>(null);

  useResource(MessageList, aiChatMessagesResource, conversationId);

  const messages = conversationId ? aiChatMessagesResource.getMessages(conversationId) : [];
  const waiting = aiChatConversationsService.processing;
  const lastMessageId = messages[messages.length - 1]?.id;

  useLayoutEffect(() => {
    const element = listRef.current;

    if (element) {
      element.scrollTop = element.scrollHeight;
    }
  }, [conversationId, lastMessageId, messages.length, waiting]);

  return (
    <Container ref={listRef} className={s(styles, { messageList: true })} vertical noWrap overflow gap dense fill>
      {messages.length === 0 && !waiting ? (
        <TextPlaceholder>{translate('plugin_ai_chat_no_messages_placeholder')}</TextPlaceholder>
      ) : (
        messages.map(message => <MessageItem key={message.id} message={message} />)
      )}
      {waiting ? <Loader message="plugin_ai_chat_genegate_message_placeholder" /> : null}
    </Container>
  );
});
