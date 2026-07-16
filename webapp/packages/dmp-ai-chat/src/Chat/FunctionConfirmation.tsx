/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useState } from 'react';

import { Container, Group, Icon, s, useResource, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';

import { AiChatMessageService } from '../AiChatMessageService.js';
import { AiFunctionsResource } from '../AiFunctionsResource.js';
import { AiFunctionsService } from '../AiFunctionsService.js';
import { createMessageKey, EAiFunctionStatus, type IAiChatMessage } from '../types.js';
import { ConfirmButtons } from './ConfirmButtons.js';
import { FunctionCallDetails } from './FunctionCallDetails.js';
import { FunctionCallRow } from './FunctionCallRow.js';
import style from './FunctionConfirmation.module.css';

interface Props {
  message: IAiChatMessage;
}

export const FunctionConfirmation = observer<Props>(function FunctionConfirmation({ message }) {
  const translate = useTranslate();
  const styles = useS(style);
  const aiChatMessageService = useService(AiChatMessageService);
  const aiFunctionsService = useService(AiFunctionsService);
  const [confirmed, setConfirmed] = useState(false);

  // human-readable function names and system/external classification need the catalog
  const functionsResource = useResource(FunctionConfirmation, AiFunctionsResource, undefined);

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

  // While the catalog is loading the system/external classification is unknown and
  // `AiChatMessagesResource` may still auto-confirm system calls — showing the
  // Allow/Decline buttons at this point would flash them for built-in `db_*` tools
  // (and allow a duplicate manual confirmation), so fall through to the transient view.
  const classified = functionsResource.isLoaded();

  if (!classified || !aiChatMessageService.isFunctionConfirmationRequired(key) || confirmed) {
    // Auto-confirmed (built-in) or just user-confirmed calls are executing right now:
    // show the collapsible tool rows with a spinner under the running one (GAP-10/GAP-12,
    // EE reference: ee-05 stream state). Once the FUNCTION message arrives, the
    // corresponding FunctionResult row replaces this transient view.
    if (status === EAiFunctionStatus.PENDING) {
      return (
        <Container vertical dense noWrap>
          {calls.map((call, index) => (
            <FunctionCallRow
              key={call.id}
              name={aiFunctionsService.getFunction(call.functionName)?.name ?? call.functionName}
              running={index === calls.length - 1}
            >
              <FunctionCallDetails calls={[call]} />
            </FunctionCallRow>
          ))}
        </Container>
      );
    }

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
      <ConfirmButtons message={message} onProcess={setConfirmed} />
    </Group>
  );
});
