/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { ActionIconButton, s, useClipboard, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { NotificationService } from '@cloudbeaver/core-events';
import { AiMessageType } from '@cloudbeaver/core-sdk';

import { AiChatMessageService } from '../AiChatMessageService.js';
import type { IAiChatMessage } from '../types.js';
import { MessageContent } from './MessageContent.js';
import style from './MessageItem.module.css';

interface Props {
  message: IAiChatMessage;
}

/**
 * Single message row. User messages (GAP-07, GAP-15) render as a compact
 * primary-colored bubble aligned to the right, sized by content, with hover
 * actions "Copy" and "Delete message" below the bubble — mirroring the EE
 * reference (`article "Ваше сообщение"` in the aria snapshot, ee-05/ee-06).
 * Assistant messages (GAP-08) render as a full-width left-aligned markdown
 * article with a "Copy" action below (`article "Сообщение Ассистента"`).
 */
export const MessageItem = observer<Props>(function MessageItem({ message }) {
  const translate = useTranslate();
  const styles = useS(style);
  const copy = useClipboard();
  const notificationService = useService(NotificationService);
  const aiChatMessageService = useService(AiChatMessageService);

  const isUser = message.role === AiMessageType.User;
  const isAssistant = message.role === AiMessageType.Assistant;
  const isToolCall = message.role === AiMessageType.Confirmation || message.role === AiMessageType.Function;
  const title = message.time ? new Date(message.time).toLocaleString() : undefined;

  function copyMessage() {
    copy((isUser && message.displayMessage) || message.content, true);
  }

  if (isToolCall) {
    // Tool-call rows (CONFIRMATION / FUNCTION roles) render themselves: the
    // confirmation card with Allow/Decline for external functions, the transient
    // running rows, or the collapsible "✓ <function name>" line (GAP-10). No
    // message wrapper here — once a CONFIRMATION is processed the component
    // renders nothing, leaving no duplicate/empty block between the user and
    // assistant messages (EE reference: ee-chat-aria-snapshot.yaml).
    return <MessageContent message={message} />;
  }

  if (isAssistant) {
    const srAssistantDescription = translate('plugin_ai_chat_message_sr_assistant_description');

    return (
      <article title={title} aria-label={srAssistantDescription} className={s(styles, { message: true, assistant: true })}>
        <span className={s(styles, { srOnly: true })}>{translate('plugin_ai_chat_message_sr_assistant_response')}:</span>
        <MessageContent message={message} />
        <div className={s(styles, { actions: true, assistantActions: true })}>
          <ActionIconButton
            name="copy"
            viewBox="0 0 32 32"
            title={translate('ui_copy_to_clipboard')}
            aria-label={translate('ui_copy_to_clipboard')}
            onClick={copyMessage}
          />
        </div>
      </article>
    );
  }

  if (!isUser) {
    return (
      <div title={title} className={s(styles, { message: true })}>
        <MessageContent message={message} />
      </div>
    );
  }

  const srDescription = translate('plugin_ai_chat_message_sr_user_description');

  async function deleteMessage() {
    try {
      await aiChatMessageService.deleteMessage(message.conversationId, message.id);
    } catch (exception: any) {
      notificationService.logException(exception, 'plugin_ai_chat_message_delete_fail');
    }
  }

  return (
    <article title={title} aria-label={srDescription} className={s(styles, { message: true, user: true })}>
      <span className={s(styles, { srOnly: true })}>{srDescription}:</span>
      <div className={s(styles, { bubble: true })}>
        <MessageContent message={message} />
      </div>
      <div className={s(styles, { actions: true })}>
        <ActionIconButton
          name="copy"
          viewBox="0 0 32 32"
          title={translate('ui_copy_to_clipboard')}
          aria-label={translate('ui_copy_to_clipboard')}
          onClick={copyMessage}
        />
        <ActionIconButton
          name="erase"
          viewBox="0 0 32 32"
          title={translate('plugin_ai_chat_message_delete_title')}
          aria-label={translate('plugin_ai_chat_message_delete_title')}
          onClick={deleteMessage}
        />
      </div>
    </article>
  );
});
