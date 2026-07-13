/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useEffect, useMemo } from 'react';

import { Container } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';

import { AiChatContextService } from '../AiChatContextService.js';
import { AiChatConversationsResource } from '../AiChatConversationsResource.js';
import { ChatContext, type IChatContext } from './ChatContext.js';
import { ChatHeader } from './ChatHeader.js';
import { MessageList } from './MessageList.js';
import { SendMessageForm } from './SendMessageForm.js';

export const ChatBody = observer(function ChatBody() {
  const aiChatContextService = useService(AiChatContextService);
  const aiChatConversationsResource = useService(AiChatConversationsResource);

  const context = aiChatContextService.currentContext;

  const chatContext = useMemo<IChatContext>(
    () => ({
      connectionKey: context?.connectionKey ?? null,
      catalog: context?.catalog,
      schema: context?.schema,
      disabled: false,
    }),
    [context?.connectionKey, context?.catalog, context?.schema],
  );

  useEffect(() => {
    aiChatConversationsResource.loadConversations(chatContext.connectionKey).catch(() => {});
  }, [chatContext.connectionKey]);

  return (
    <ChatContext.Provider value={chatContext}>
      <Container vertical noWrap fill overflow>
        <ChatHeader />
        <MessageList />
        <SendMessageForm />
      </Container>
    </ChatContext.Provider>
  );
});
