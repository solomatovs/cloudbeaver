/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { Container, Link, s, useResource, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { NotificationService } from '@cloudbeaver/core-events';
import { AiFunctionType } from '@cloudbeaver/core-sdk';

import { AiChatConversationsResource } from '../AiChatConversationsResource.js';
import { AiChatMessagesResource } from '../AiChatMessagesResource.js';
import { AiFunctionsResource } from '../AiFunctionsResource.js';
import { AiFunctionsService, isKnownAiFunction, validateAiFunctionParams } from '../AiFunctionsService.js';
import type { IAiChatMessage } from '../types.js';
import { FunctionCallDetails } from './FunctionCallDetails.js';
import { FunctionCallRow } from './FunctionCallRow.js';
import style from './FunctionResult.module.css';

interface Props {
  message: IAiChatMessage;
}

/**
 * EE falls back to the raw function name when the parameters do not match the function
 * schema, so `plugin_ai_chat_action_unknown` is only reachable for a known function id
 * that has no label branch.
 */
function getActionLabel(translate: (key: string, ...args: any[]) => string, functionName?: string, params?: Record<string, any>): string {
  if (!functionName || !isKnownAiFunction(functionName) || !validateAiFunctionParams(functionName, params)) {
    return functionName ?? translate('plugin_ai_chat_action_unknown');
  }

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

  // EE passes functionResult.value as is (the server returns the transformed call arguments there).
  // Unlike EE the call is awaited, so a failed navigation surfaces as a notification instead of an
  // unhandled rejection — the only intentional deviation from the EE behaviour here.
  async function execute() {
    try {
      await aiFunctionsService.executeFunction(functionName ?? '', value);
    } catch (exception: any) {
      notificationService.logException(exception, 'plugin_ai_chat_function_execution_fail');
    }
  }

  // ACTION result is a bare link, without the "✓ <name>" row and the details card — EE markup is
  // `div.tw:overflow-x-auto.tw:my-2 > Link.tw:max-w-max`. The wrapper is a core-blocks Container
  // with `keepSize`, because the message list is a vertical Container and forces
  // `flex-basis: 0 !important` on every child; with `overflow-x: auto` that collapses the block
  // to zero height (automatic minimum size does not apply to a scroll container). `keepSize` is
  // the framework's own opt-out (`.vertical > .keepSize { flex-basis: auto !important }`).
  if (isAction) {
    return (
      <Container keepSize className="tw:overflow-x-auto tw:my-2">
        <Link className="tw:max-w-max" onClick={execute}>
          {getActionLabel(translate, functionName, value)}
        </Link>
      </Container>
    );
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
              <pre className={s(styles, { value: true })}>{typeof value === 'string' ? value : JSON.stringify(value, null, 2)}</pre>
            </div>
          ) : null}
        </div>
      ) : null}
    </FunctionCallRow>
  );
});
