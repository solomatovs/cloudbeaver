/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { Button, Container, s, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { NotificationService } from '@cloudbeaver/core-events';

import { AiFunctionsService } from '../AiFunctionsService.js';
import type { IAiChatMessage } from '../types.js';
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

export const FunctionResult = observer<Props>(function FunctionResult({ message }) {
  const translate = useTranslate();
  const styles = useS(style);
  const aiFunctionsService = useService(AiFunctionsService);
  const notificationService = useService(NotificationService);

  const functionResult = message.functionResult;
  const functionName = message.functionCall?.functionName;
  const value = (functionResult?.value ?? {}) as Record<string, any>;

  async function execute() {
    try {
      await aiFunctionsService.executeFunction(functionName ?? '', value);
    } catch (exception: any) {
      notificationService.logException(exception, 'plugin_ai_chat_function_execution_fail');
    }
  }

  return (
    <Container vertical gap dense noWrap>
      <div className={s(styles, { hint: true })}>{translate('plugin_ai_chat_function_result')}</div>
      <Container keepSize noWrap>
        <Button size="small" variant="secondary" loader onClick={execute}>
          {getActionLabel(translate, functionName, value)}
        </Button>
      </Container>
    </Container>
  );
});
