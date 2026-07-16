/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useContext } from 'react';

import { ActionIconButton, Container, Fill, s, ToolsPanel, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';

import { AiChatConversationsService } from '../AiChatConversationsService.js';
import { ChatConnectionSelector } from './ChatConnectionSelector.js';
import { ChatContext } from './ChatContext.js';
import { ChatContextSettings } from './ChatContextSettings.js';
import { ChatConversationsHistory } from './ChatConversationsHistory.js';
import style from './ChatHeader.module.css';
import { ChatSettings } from './ChatSettings.js';

/**
 * Two-row panel header (GAP-06), structured after the EE reference
 * (`docs/dmp-ai/ee-parity/reference/ee-chat-aria-snapshot.yaml`):
 * row 1 — connection selector + "Configure AI context" (visible only when a connection
 * is selected) + "Chat settings"; row 2 — current conversation caption +
 * "New conversation" + "Conversations history" (disabled while there are no conversations).
 */
export const ChatHeader = observer(function ChatHeader() {
  const translate = useTranslate();
  const styles = useS(style);
  const context = useContext(ChatContext);
  const aiChatConversationsService = useService(AiChatConversationsService);

  const conversation = aiChatConversationsService.currentConversation;
  const caption = conversation?.caption ?? '';

  async function createConversation() {
    await aiChatConversationsService.createConversation(context.connectionKey);
  }

  return (
    <Container keepSize vertical noWrap>
      <Container className={s(styles, { connectionRow: true })} keepSize center noWrap>
        <ChatConnectionSelector />
        <ChatContextSettings />
        <ChatSettings />
      </Container>
      <ToolsPanel center minHeight bottomBorder>
        <span className={s(styles, { caption: true })} title={caption}>
          {caption}
        </span>
        <Fill />
        <ActionIconButton
          name="/icons/add_chat.svg#root"
          viewBox="0 0 16 16"
          title={translate('plugin_ai_chat_conversation_new')}
          aria-label={translate('plugin_ai_chat_conversation_new')}
          onClick={createConversation}
        />
        <ChatConversationsHistory />
      </ToolsPanel>
    </Container>
  );
});
