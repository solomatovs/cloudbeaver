/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { s, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import type { AiFunctionCall } from '@cloudbeaver/core-sdk';

import { AiFunctionsService } from '../AiFunctionsService.js';
import style from './FunctionCallDetails.module.css';

interface Props {
  calls: AiFunctionCall[];
}

/**
 * Call description + PARAMETERS section of an expanded tool call, matching the EE
 * card layout (`docs/dmp-ai/ee-parity/screenshots/dbeaver-ee.png`): the function
 * description on top, a separator, then the `ПАРАМЕТРЫ` section with the arguments.
 * The function name itself is the collapsible row title (FunctionCallRow), so it is
 * not repeated here.
 */
export const FunctionCallDetails = observer<Props>(function FunctionCallDetails({ calls }) {
  const translate = useTranslate();
  const styles = useS(style);
  const aiFunctionsService = useService(AiFunctionsService);

  return (
    <>
      {calls.map(call => {
        const fn = aiFunctionsService.getFunction(call.functionName);
        const args = (call.arguments ?? {}) as Record<string, any>;
        const hasArgs = Object.keys(args).length > 0;

        return (
          <div key={call.id} className={s(styles, { call: true })}>
            {fn?.description ? <div className={s(styles, { description: true })}>{fn.description}</div> : null}
            {hasArgs ? (
              <div className={s(styles, { section: true })}>
                {fn?.description ? <div className={s(styles, { separator: true })} /> : null}
                <div className={s(styles, { sectionTitle: true })}>{translate('plugin_ai_chat_function_parameters')}</div>
                {Object.entries(args).map(([name, value]) => (
                  <div key={name} className={s(styles, { parameter: true })}>
                    <span className={s(styles, { parameterName: true })}>{name}:</span>{' '}
                    <code className={s(styles, { code: true })}>{typeof value === 'string' ? value : JSON.stringify(value)}</code>
                  </div>
                ))}
              </div>
            ) : null}
          </div>
        );
      })}
    </>
  );
});
