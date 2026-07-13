/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { Container, s, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import type { AiFunctionCall } from '@cloudbeaver/core-sdk';

import { AiFunctionsService } from '../AiFunctionsService.js';
import style from './FunctionCallDetails.module.css';

interface Props {
  calls: AiFunctionCall[];
}

export const FunctionCallDetails = observer<Props>(function FunctionCallDetails({ calls }) {
  const translate = useTranslate();
  const styles = useS(style);
  const aiFunctionsService = useService(AiFunctionsService);

  return (
    <Container vertical gap dense noWrap>
      {calls.map(call => {
        const fn = aiFunctionsService.getFunction(call.functionName);
        const args = (call.arguments ?? {}) as Record<string, any>;

        return (
          <Container key={call.id} vertical dense noWrap>
            <div className={s(styles, { functionName: true })}>
              <b>{call.functionName}</b>
              {fn?.description ? <span className={s(styles, { hint: true })}> — {fn.description}</span> : null}
            </div>
            {Object.keys(args).length > 0 ? (
              <Container vertical dense noWrap>
                <div className={s(styles, { hint: true })}>{translate('plugin_ai_chat_function_parameters')}</div>
                {Object.entries(args).map(([name, value]) => (
                  <div key={name} className={s(styles, { parameter: true })}>
                    {name}: <code className={s(styles, { code: true })}>{typeof value === 'string' ? value : JSON.stringify(value)}</code>
                  </div>
                ))}
              </Container>
            ) : null}
          </Container>
        );
      })}
    </Container>
  );
});
