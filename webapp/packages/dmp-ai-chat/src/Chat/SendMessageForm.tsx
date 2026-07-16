/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useContext, useLayoutEffect, useRef, useState } from 'react';

import { Container, Form, Group, IconButton, s, Textarea, useS, useTranslate } from '@cloudbeaver/core-blocks';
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
  const textareaRef = useRef<HTMLTextAreaElement | null>(null);

  const processing = aiChatConversationsService.processing;
  const sendDisabled = !text.trim() || context.disabled || processing;

  useLayoutEffect(() => {
    const element = textareaRef.current;

    if (element) {
      element.style.height = 'auto';
      element.style.height = `${element.scrollHeight}px`;
    }
  }, [text]);

  async function submit() {
    const value = text.trim();

    if (!value || context.disabled || aiChatConversationsService.processing) {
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
    <Container className={s(styles, { sendMessageForm: true })} keepSize>
      <Form contents onSubmit={submit}>
        <Group className={s(styles, { inputGroup: true })} box fill>
          <Textarea
            ref={textareaRef}
            className={s(styles, { messageField: true })}
            rows={1}
            value={text}
            disabled={context.disabled}
            placeholder={translate('plugin_ai_chat_submit_message_placeholder')}
            onChange={value => setText(value)}
          />
          <IconButton
            className={s(styles, { sendButton: true })}
            type="submit"
            name="/icons/send.svg#root"
            viewBox="0 0 16 16"
            title={translate('plugin_ai_chat_send')}
            disabled={sendDisabled}
          />
        </Group>
      </Form>
    </Container>
  );
});
