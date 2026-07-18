/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useState } from 'react';

import { Icon, s, useS, useTranslate } from '@cloudbeaver/core-blocks';

import { MessageMarkdown } from './MessageMarkdown.js';
import style from './ReasoningBlock.module.css';

interface Props {
  /** Streamed chain-of-thought text. */
  reasoning: string;
  /** True while the answer is still being generated (keeps the block open so the user sees it stream). */
  streaming?: boolean;
}

/**
 * Collapsible "Reasoning" block that mirrors the tool-call rows (FunctionCallRow):
 * a chevron + title that toggles the streamed chain-of-thought. It auto-expands
 * while the reasoning is still streaming and can always be collapsed/expanded.
 */
export const ReasoningBlock = observer<Props>(function ReasoningBlock({ reasoning, streaming }) {
  const translate = useTranslate();
  const styles = useS(style);
  const [expandedByUser, setExpandedByUser] = useState<boolean | null>(null);

  // default: open while streaming, collapsed once the answer starts; the user override wins
  const expanded = expandedByUser ?? !!streaming;

  return (
    <div className={s(styles, { reasoningBlock: true })}>
      <button
        type="button"
        className={s(styles, { row: true })}
        title={translate(expanded ? 'plugin_ai_chat_function_call_collapse' : 'plugin_ai_chat_function_call_expand')}
        aria-expanded={expanded}
        onClick={() => setExpandedByUser(!expanded)}
      >
        <Icon className={s(styles, { chevron: true, expanded })} name="arrow" viewBox="0 0 16 16" />
        <span className={s(styles, { title: true })}>{translate('plugin_ai_chat_reasoning')}</span>
      </button>
      {expanded ? (
        <div className={s(styles, { body: true })}>
          <MessageMarkdown content={reasoning} />
        </div>
      ) : null}
    </div>
  );
});
