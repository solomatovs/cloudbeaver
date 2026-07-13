/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { Button, Container, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';

import { AiChatMessagesResource } from '../AiChatMessagesResource.js';
import { createMessageKey, type IAiChatMessage } from '../types.js';

interface Props {
  message: IAiChatMessage;
}

export const ConfirmButtons = observer<Props>(function ConfirmButtons({ message }) {
  const translate = useTranslate();
  const aiChatMessagesResource = useService(AiChatMessagesResource);

  const key = createMessageKey(message.id, message.conversationId);

  return (
    <Container gap dense keepSize noWrap>
      <Button size="small" loader onClick={() => aiChatMessagesResource.processFunctionCall(key, true)}>
        {translate('ui_allow')}
      </Button>
      <Button size="small" variant="secondary" loader onClick={() => aiChatMessagesResource.processFunctionCall(key, false)}>
        {translate('ui_decline')}
      </Button>
    </Container>
  );
});
