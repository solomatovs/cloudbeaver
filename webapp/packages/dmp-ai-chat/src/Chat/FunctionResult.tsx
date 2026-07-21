/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { Button, Container, s, useResource, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { NotificationService } from '@cloudbeaver/core-events';
import { AiFunctionType } from '@cloudbeaver/core-sdk';

import { AiChatConversationsResource } from '../AiChatConversationsResource.js';
import { AiChatMessagesResource } from '../AiChatMessagesResource.js';
import { AiFunctionsResource } from '../AiFunctionsResource.js';
import { AiFunctionsService } from '../AiFunctionsService.js';
import type { IAiChatMessage } from '../types.js';
import { FunctionCallDetails } from './FunctionCallDetails.js';
import { FunctionCallRow } from './FunctionCallRow.js';
import style from './FunctionResult.module.css';

interface Props {
  message: IAiChatMessage;
}

function getActionLabel(translate: (key: string, ...args: any[]) => string, functionName?: string, params?: Record<string, any>): string {
  switch (functionName) {
    case 'db_openTableDataEditor':
      return `${translate('ui_open')} "${params?.['objectName'] ?? ''}"`;
    case 'db_openSQLEditor':
      return `${translate('ui_open')} ${translate('sql_editor_script_editor')}`;
    default:
      return translate('plugin_ai_chat_action_unknown');
  }
}

/**
 * FUNCTION-role message (GAP-10): a collapsible `✓ <function name>` row.
 * Expanding it reveals the call arguments and the function result; while the
 * conversation is still waiting for the next message a spinner is shown below
 * the row (EE reference: ee-05 stream state, aria: `button "✓ List schema names"`).
 */
export const FunctionResult = observer<Props>(function FunctionResult({ message }) {
  const translate = useTranslate();
  const styles = useS(style);
  const aiFunctionsService = useService(AiFunctionsService);
  const aiChatMessagesResource = useService(AiChatMessagesResource);
  const aiChatConversationsResource = useService(AiChatConversationsResource);
  const notificationService = useService(NotificationService);

  // EE shows human-readable function names ("List schema names") — make sure the catalog is loaded
  useResource(FunctionResult, AiFunctionsResource, undefined);

  const functionCall = message.functionCall;
  const functionName = functionCall?.functionName;
  const fn = functionName ? aiFunctionsService.getFunction(functionName) : undefined;
  const displayName = fn?.name ?? functionName ?? translate('plugin_ai_chat_action_unknown');

  const functionResult = message.functionResult;
  const isAction = functionResult?.type === AiFunctionType.Action;
  const value = (functionResult?.value ?? {}) as Record<string, any>;

  const messages = aiChatMessagesResource.getMessages(message.conversationId);
  const isLast = messages[messages.length - 1]?.id === message.id;
  const running = isLast && (aiChatConversationsResource.get(message.conversationId)?.waitingForResponse ?? false);

  async function execute() {
    try {
      // the ACTION result carries the (transformed) parameters, but fall back to the raw
      // call arguments when the server returns an empty/plain value
      const args = { ...((functionCall?.arguments ?? {}) as Record<string, any>), ...value };

      await aiFunctionsService.executeFunction(functionName ?? '', args, {
        connectionKey: aiChatConversationsResource.get(message.conversationId)?.dataSourceId,
      });
    } catch (exception: any) {
      notificationService.logException(exception, 'plugin_ai_chat_function_execution_fail');
    }
  }

  const hasDetails = functionCall || functionResult;

  // Plain divs (not the layout Container) on purpose: the EE tool card is a bordered
  // box whose children size to their content. CE's Container forces flex-basis: 0 on
  // vertical children, which collapses the <pre> result to height 0 — the exact bug the
  // EE-parity screenshots flagged. See FunctionResult.module.css for the matching styles.
  return (
    <FunctionCallRow name={displayName} running={running}>
      {hasDetails ? (
        <div className={s(styles, { card: true })}>
          {functionCall ? <FunctionCallDetails calls={[functionCall]} /> : null}
          {functionResult ? (
            <div className={s(styles, { section: true })}>
              {functionCall ? <div className={s(styles, { separator: true })} /> : null}
              <div className={s(styles, { sectionTitle: true })}>{translate('plugin_ai_chat_function_result')}</div>
              {isAction ? (
                <Container keepSize noWrap>
                  <Button size="small" variant="secondary" loader onClick={execute}>
                    {getActionLabel(translate, functionName, value)}
                  </Button>
                </Container>
              ) : (
                <pre className={s(styles, { value: true })}>{typeof value === 'string' ? value : JSON.stringify(value, null, 2)}</pre>
              )}
            </div>
          ) : null}
        </div>
      ) : null}
    </FunctionCallRow>
  );
});
