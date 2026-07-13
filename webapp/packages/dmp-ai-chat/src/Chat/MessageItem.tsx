/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { s, useS } from '@cloudbeaver/core-blocks';
import { AiMessageType } from '@cloudbeaver/core-sdk';

import type { IAiChatMessage } from '../types.js';
import { MessageContent } from './MessageContent.js';
import style from './MessageItem.module.css';

interface Props {
  message: IAiChatMessage;
}

export const MessageItem = observer<Props>(function MessageItem({ message }) {
  const styles = useS(style);
  const isUser = message.role === AiMessageType.User;
  const title = message.time ? new Date(message.time).toLocaleString() : undefined;

  return (
    <div title={title} className={s(styles, { message: true, user: isUser })}>
      <MessageContent message={message} />
    </div>
  );
});
