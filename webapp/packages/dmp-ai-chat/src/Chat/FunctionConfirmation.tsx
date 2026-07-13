/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { Container, Group, Icon, s, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';

import { AiChatMessageService } from '../AiChatMessageService.js';
import { createMessageKey, EAiFunctionStatus, type IAiChatMessage } from '../types.js';
import { ConfirmButtons } from './ConfirmButtons.js';
import { FunctionCallDetails } from './FunctionCallDetails.js';
import style from './FunctionConfirmation.module.css';

interface Props {
  message: IAiChatMessage;
}

export const FunctionConfirmation = observer<Props>(function FunctionConfirmation({ message }) {
  const translate = useTranslate();
  const styles = useS(style);
  const aiChatMessageService = useService(AiChatMessageService);

  const calls = message.functionConfirmation?.functionCalls ?? [];
  const key = createMessageKey(message.id, message.conversationId);
  const status = aiChatMessageService.getFunctionStatus(key);

  if (calls.length === 0) {
    return null;
  }

  if (status === EAiFunctionStatus.REJECTED) {
    return (
      <Container className={s(styles, { rejected: true })} gap dense keepSize noWrap>
        <Icon className={s(styles, { rejectedIcon: true })} name="cross" viewBox="0 0 16 16" />
        <span>{calls.map(call => call.functionName).join(', ')}</span>
      </Container>
    );
  }

  if (!aiChatMessageService.isFunctionConfirmationRequired(key)) {
    return null;
  }

  const single = calls.length === 1;

  return (
    <Group border gap dense vertical noWrap>
      <div className={s(styles, { title: true })}>
        {single ? (
          <>
            {translate('plugin_ai_chat_mcp_single_function_request')} <b>{calls[0]!.functionName}</b>
          </>
        ) : (
          translate('plugin_ai_chat_mcp_function_request')
        )}
      </div>
      <FunctionCallDetails calls={calls} />
      <ConfirmButtons message={message} />
    </Group>
  );
});
