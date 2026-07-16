/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useState } from 'react';

import { Icon, Loader, s, useS, useTranslate } from '@cloudbeaver/core-blocks';

import style from './FunctionCallRow.module.css';

interface Props {
  /** Human-readable AI function name shown after the check mark. */
  name: string;
  /** Shows a small spinner below the row while the tool is executing (GAP-12 / ee-05 stream state). */
  running?: boolean;
  /** Details (arguments / result) revealed when the row is expanded. */
  children?: React.ReactNode;
}

/**
 * Collapsible tool-call row (GAP-10): the EE-style `✓ <function name>` button
 * line rendered between messages. Clicking the row toggles the details block.
 * Accessible name mirrors the EE reference: `button "✓ List schema names"`.
 */
export const FunctionCallRow = observer<Props>(function FunctionCallRow({ name, running, children }) {
  const translate = useTranslate();
  const styles = useS(style);
  const [expanded, setExpanded] = useState(false);

  const expandable = children !== undefined && children !== null;

  return (
    <div className={s(styles, { functionCallRow: true })}>
      <button
        type="button"
        className={s(styles, { row: true })}
        title={translate(expanded ? 'plugin_ai_chat_function_call_collapse' : 'plugin_ai_chat_function_call_expand')}
        aria-expanded={expanded}
        onClick={() => setExpanded(value => !value)}
      >
        <Icon className={s(styles, { chevron: true, expanded })} name="arrow" viewBox="0 0 16 16" />
        <span className={s(styles, { title: true })}>✓ {name}</span>
      </button>
      {expanded && expandable ? <div className={s(styles, { details: true })}>{children}</div> : null}
      {running ? <Loader className={s(styles, { loader: true })} small inline /> : null}
    </div>
  );
});
