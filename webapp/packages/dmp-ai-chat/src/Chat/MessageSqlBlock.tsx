/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useContext, useMemo, useState } from 'react';

import { ActionIconButton, Fill, Loader, s, useClipboard, useResource, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { ConnectionDialectResource } from '@cloudbeaver/core-connections';
import type { Compartment, Extension } from '@cloudbeaver/plugin-codemirror6';
import { SQLCodeEditor, useSqlDialectExtension } from '@cloudbeaver/plugin-sql-editor-codemirror';

import { ChatContext } from './ChatContext.js';
import style from './MessageSqlBlock.module.css';
import { useSqlBlockActions } from './useSqlBlockActions.js';

interface Props {
  language: string;
  code: string;
}

/**
 * SQL block of an assistant message (GAP-09): a header bar with the language
 * label and the "Execute query" (orange play) / "Insert query" / "Copy query"
 * icon actions, a collapse chevron on the left and a readonly CodeMirror
 * editor with SQL highlighting (dialect of the chat connection when selected).
 * Mirrors the EE reference (`ee-06`, aria snapshot lines 143-151).
 */
export const MessageSqlBlock = observer<Props>(function MessageSqlBlock({ language, code }) {
  const translate = useTranslate();
  const styles = useS(style);
  const copy = useClipboard();
  const context = useContext(ChatContext);
  const actions = useSqlBlockActions();
  const [collapsed, setCollapsed] = useState(false);

  const connectionDialect = useResource(MessageSqlBlock, ConnectionDialectResource, context.connectionKey, { silent: true });
  const sqlDialect = useSqlDialectExtension(connectionDialect.data);

  const extensions = useMemo(() => {
    const map = new Map<Compartment, Extension>();

    if (sqlDialect) {
      map.set(sqlDialect[0], sqlDialect[1]);
    }

    return map;
  }, [sqlDialect]);

  return (
    <div className={s(styles, { sqlBlock: true })}>
      <div className={s(styles, { header: true })}>
        <code className={s(styles, { language: true })}>{language}</code>
        <Fill />
        <ActionIconButton
          className={s(styles, { action: true })}
          name="/icons/sql_exec.svg"
          title={translate('plugin_ai_chat_query_execute')}
          aria-label={translate('plugin_ai_chat_query_execute')}
          img
          onClick={() => actions.executeQuery(code)}
        />
        <ActionIconButton
          className={s(styles, { action: true })}
          name="/icons/sql_insert.svg#root"
          viewBox="0 0 16 16"
          title={translate('plugin_ai_chat_query_insert')}
          aria-label={translate('plugin_ai_chat_query_insert')}
          onClick={() => actions.insertQuery(code)}
        />
        <ActionIconButton
          className={s(styles, { action: true })}
          name="copy"
          viewBox="0 0 32 32"
          title={translate('plugin_ai_chat_query_copy')}
          aria-label={translate('plugin_ai_chat_query_copy')}
          onClick={() => copy(code, true)}
        />
      </div>
      <div className={s(styles, { body: true })}>
        <ActionIconButton
          className={s(styles, { chevron: true, collapsed })}
          name="angle"
          viewBox="0 0 15 8"
          title={translate(collapsed ? 'plugin_ai_chat_query_expand' : 'plugin_ai_chat_query_collapse')}
          aria-label={translate(collapsed ? 'plugin_ai_chat_query_expand' : 'plugin_ai_chat_query_collapse')}
          aria-expanded={!collapsed}
          onClick={() => setCollapsed(collapsed => !collapsed)}
        />
        {!collapsed && (
          <div className={s(styles, { editor: true })}>
            <Loader suspense small inline>
              <SQLCodeEditor value={code} extensions={extensions} readonly />
            </Loader>
          </div>
        )}
      </div>
    </div>
  );
});
