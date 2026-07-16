/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { useContext } from 'react';

import { ConfirmationDialog } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { CommonDialogService, DialogueStateResult } from '@cloudbeaver/core-dialogs';
import { NotificationService } from '@cloudbeaver/core-events';
import { type ITab, NavigationTabsService } from '@cloudbeaver/plugin-navigation-tabs';
import { type ISqlEditorTabState, SqlDataSourceService } from '@cloudbeaver/plugin-sql-editor';
import { isSQLEditorTab, SqlEditorNavigatorService } from '@cloudbeaver/plugin-sql-editor-navigation-tab';

import { ChatContext } from './ChatContext.js';

export interface ISqlBlockActions {
  executeQuery: (query: string) => Promise<void>;
  insertQuery: (query: string) => Promise<void>;
}

/**
 * "Execute query" / "Insert query" actions of the assistant SQL block (GAP-09).
 *
 * Insert targets the active SQL editor tab (asking for confirmation before
 * replacing a non-empty script); execute targets the active SQL editor of the
 * chat connection. When there is no suitable editor, a new one is opened with
 * the chat connection and the query.
 */
export function useSqlBlockActions(): ISqlBlockActions {
  const context = useContext(ChatContext);
  const navigationTabsService = useService(NavigationTabsService);
  const sqlDataSourceService = useService(SqlDataSourceService);
  const sqlEditorNavigatorService = useService(SqlEditorNavigatorService);
  const commonDialogService = useService(CommonDialogService);
  const notificationService = useService(NotificationService);

  const connectionKey = context.connectionKey;

  function getActiveSqlEditorTab(): ITab<ISqlEditorTabState> | null {
    const tab = navigationTabsService.currentTab;

    if (tab && isSQLEditorTab(tab)) {
      return tab;
    }

    return null;
  }

  function tabMatchesChatConnection(tab: ITab<ISqlEditorTabState>): boolean {
    if (!connectionKey) {
      return true;
    }

    const executionContext = sqlDataSourceService.get(tab.handlerState.editorId)?.executionContext;

    return (
      executionContext?.projectId === connectionKey.projectId && executionContext?.connectionId === connectionKey.connectionId
    );
  }

  async function openNewEditorTab(query: string): Promise<ITab<ISqlEditorTabState> | null> {
    const contextProvider = await sqlEditorNavigatorService.openNewEditor({
      connectionKey: connectionKey ?? undefined,
      query,
    });

    const tabContext = contextProvider.getContext(navigationTabsService.navigationTabContext);

    if (tabContext.tab && isSQLEditorTab(tabContext.tab)) {
      return tabContext.tab;
    }

    return null;
  }

  async function executeQuery(query: string): Promise<void> {
    try {
      let tab = getActiveSqlEditorTab();

      if (tab && !tabMatchesChatConnection(tab)) {
        tab = null;
      }

      if (!tab) {
        tab = await openNewEditorTab(query);
      }

      if (!tab) {
        return;
      }

      const dataSource = sqlDataSourceService.get(tab.handlerState.editorId);

      if (!dataSource?.executionContext) {
        // no execution context (no connection assigned) — the query stays in the editor
        return;
      }

      await sqlEditorNavigatorService.executeEditorQuery(tab.id, query, true);
    } catch (exception: any) {
      notificationService.logException(exception, 'plugin_ai_chat_execute_query_error');
    }
  }

  async function insertQuery(query: string): Promise<void> {
    try {
      const tab = getActiveSqlEditorTab();

      if (tab) {
        const dataSource = sqlDataSourceService.get(tab.handlerState.editorId);

        if (dataSource && !dataSource.isReadonly()) {
          if (dataSource.script.trim().length > 0 && dataSource.script !== query) {
            const result = await commonDialogService.open(ConfirmationDialog, {
              title: 'plugin_ai_chat_query_replace_confirmation_title',
              message: 'plugin_ai_chat_query_replace_confirmation_message',
              confirmActionText: 'ui_yes',
            });

            if (result.status !== DialogueStateResult.Resolved) {
              return;
            }
          }

          dataSource.setScript(query);
          return;
        }
      }

      await openNewEditorTab(query);
    } catch (exception: any) {
      notificationService.logException(exception, 'plugin_ai_chat_insert_query_error');
    }
  }

  return { executeQuery, insertQuery };
}
