/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { importLazyComponent, Loader, s, useS } from '@cloudbeaver/core-blocks';

import style from './MessageCodeBlock.module.css';

const MessageSqlBlock = importLazyComponent(() => import('./MessageSqlBlock.js').then(m => m.MessageSqlBlock));

interface Props {
  language?: string;
  code: string;
}

/**
 * Fenced code block of an assistant message. This is the single place where
 * fenced blocks from MessageMarkdown land.
 *
 * `sql` blocks render as the SQL widget (FE-8, GAP-09) — header bar with the
 * language label + "Execute query" / "Insert query" / "Copy query" actions,
 * collapse chevron and a readonly highlighted editor (see ee-06 and the aria
 * reference). Other languages render as a plain preformatted block.
 */
export const MessageCodeBlock = observer<Props>(function MessageCodeBlock({ language, code }) {
  const styles = useS(style);

  if (language?.toLowerCase() === 'sql') {
    return (
      <Loader suspense small inline>
        <MessageSqlBlock language={language} code={code} />
      </Loader>
    );
  }

  return (
    <div className={s(styles, { codeBlock: true })}>
      {language ? (
        <div className={s(styles, { header: true })}>
          <code className={s(styles, { language: true })}>{language}</code>
        </div>
      ) : null}
      <pre className={s(styles, { code: true })}>
        <code>{code}</code>
      </pre>
    </div>
  );
});
