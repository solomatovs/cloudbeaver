/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { s, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { AiMessageType } from '@cloudbeaver/core-sdk';

import type { IAiChatMessage } from '../types.js';
import { FunctionConfirmation } from './FunctionConfirmation.js';
import { FunctionResult } from './FunctionResult.js';
import style from './MessageContent.module.css';
import { MessageMarkdown } from './MessageMarkdown.js';
import { ReasoningBlock } from './ReasoningBlock.js';

interface Props {
  message: IAiChatMessage;
}

export const MessageContent = observer<Props>(function MessageContent({ message }) {
  const translate = useTranslate();
  const styles = useS(style);

  switch (message.role) {
    case AiMessageType.User:
      return <p className={s(styles, { text: true })}>{message.displayMessage || message.content}</p>;
    case AiMessageType.Assistant:
      // GAP-08: assistant responses are markdown; chain-of-thought (if any) goes in a
      // collapsible block above it, open while streaming, then collapsible.
      return (
        <>
          {message.reasoning ? <ReasoningBlock reasoning={message.reasoning} streaming={!message.content} /> : null}
          <MessageMarkdown content={message.content} />
        </>
      );
    case AiMessageType.System:
    case AiMessageType.Attachment:
      return <div className={s(styles, { text: true })}>{message.content}</div>;
    case AiMessageType.Error:
      return (
        <div className={s(styles, { text: true, error: true })} role="alert">
          {message.content}
        </div>
      );
    case AiMessageType.Warning:
      return <div className={s(styles, { text: true, warning: true })}>{message.content}</div>;
    case AiMessageType.Confirmation:
      return <FunctionConfirmation message={message} />;
    case AiMessageType.Function:
      return <FunctionResult message={message} />;
    default:
      return (
        <div className={s(styles, { text: true })} role="alert">
          {translate('plugin_ai_chat_message_format_not_supported')}
        </div>
      );
  }
});
