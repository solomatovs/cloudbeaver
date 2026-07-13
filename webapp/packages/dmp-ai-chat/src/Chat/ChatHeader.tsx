/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useContext } from 'react';

import { Fill, s, ToolsAction, ToolsPanel, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';

import { AiChatConversationsService } from '../AiChatConversationsService.js';
import style from './ChatHeader.module.css';
import { ChatContext } from './ChatContext.js';

export const ChatHeader = observer(function ChatHeader() {
  const translate = useTranslate();
  const styles = useS(style);
  const context = useContext(ChatContext);
  const aiChatConversationsService = useService(AiChatConversationsService);

  const conversation = aiChatConversationsService.currentConversation;
  const caption = conversation?.caption ?? translate('plugin_ai_chat_label');

  async function createConversation() {
    await aiChatConversationsService.createConversation(context.connectionKey);
  }

  return (
    <ToolsPanel center minHeight bottomBorder>
      <span className={s(styles, { title: true })} title={caption}>
        {caption}
      </span>
      <Fill />
      <ToolsAction
        icon="/icons/add_chat.svg#root"
        viewBox="0 0 16 16"
        title={translate('plugin_ai_chat_conversation_new')}
        svg
        onClick={createConversation}
      >
        {translate('plugin_ai_chat_conversation_new')}
      </ToolsAction>
    </ToolsPanel>
  );
});
