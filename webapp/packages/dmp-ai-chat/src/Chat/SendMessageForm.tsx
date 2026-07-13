/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useContext, useState } from 'react';

import { Button, Container, Form, s, Textarea, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { NotificationService } from '@cloudbeaver/core-events';

import { AiChatConversationsService } from '../AiChatConversationsService.js';
import { AiChatMessageService } from '../AiChatMessageService.js';
import { ChatContext } from './ChatContext.js';
import style from './SendMessageForm.module.css';

export const SendMessageForm = observer(function SendMessageForm() {
  const translate = useTranslate();
  const styles = useS(style);
  const context = useContext(ChatContext);
  const aiChatMessageService = useService(AiChatMessageService);
  const aiChatConversationsService = useService(AiChatConversationsService);
  const notificationService = useService(NotificationService);

  const [text, setText] = useState('');

  async function submit() {
    const value = text.trim();

    if (!value || context.disabled) {
      return;
    }

    try {
      let conversationId = aiChatConversationsService.currentConversationId;

      if (!conversationId) {
        const conversation = await aiChatConversationsService.createConversation(context.connectionKey);
        conversationId = conversation.id;
      }

      await aiChatMessageService.sendMessage(conversationId, value);
      setText('');
    } catch (exception: any) {
      notificationService.logException(exception, 'plugin_ai_chat_send_message_error');
    }
  }

  return (
    <Container className={s(styles, { sendMessageForm: true })} keepSize gap dense noWrap flexEnd>
      <Form contents onSubmit={submit}>
        <Textarea
          rows={2}
          value={text}
          disabled={context.disabled}
          placeholder={translate('plugin_ai_chat_submit_message_placeholder')}
          fill
          embedded
          onChange={value => setText(value)}
        />
        <Button type="submit" variant="primary" disabled={!text.trim() || context.disabled} loader>
          {translate('plugin_ai_chat_send')}
        </Button>
      </Form>
    </Container>
  );
});
