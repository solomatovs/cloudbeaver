/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import type { IConnectionInfoParams } from '@cloudbeaver/core-connections';
import { Bootstrap, injectable } from '@cloudbeaver/core-di';
import type { IDataContextProvider } from '@cloudbeaver/core-data-context';
import { DATA_CONTEXT_NAV_NODE } from '@cloudbeaver/core-navigation-tree';
import { ActionService, type IAction, MenuService } from '@cloudbeaver/core-view';
import { DataViewerService } from '@cloudbeaver/plugin-data-viewer';
import { MENU_NAV_TREE } from '@cloudbeaver/plugin-navigation-tree';
import {
  DATA_CONTEXT_SQL_EDITOR_DATA,
  DATA_CONTEXT_SQL_EDITOR_STATE,
  SQL_EDITOR_ACTIONS_MENU,
  SqlDataSourceService,
} from '@cloudbeaver/plugin-sql-editor';

import { AiAssistExplainExecutionPlanService } from './AiAssistExplainExecutionPlanService.js';
import { AiAssistExplainQueryService } from './AiAssistExplainQueryService.js';
import { AiAssistNodeMetadataService } from './AiAssistNodeMetadataService.js';
import { ACTION_AI_DESCRIBE_OBJECT } from './actions/ACTION_AI_DESCRIBE_OBJECT.js';
import { ACTION_AI_EXPLAIN_EXECUTION_PLAN } from './actions/ACTION_AI_EXPLAIN_EXECUTION_PLAN.js';
import { ACTION_AI_EXPLAIN_QUERY } from './actions/ACTION_AI_EXPLAIN_QUERY.js';
import { AiExplainErrorAction } from './AiExplainErrorAction.js';

const SQL_EDITOR_AI_ACTIONS: IAction[] = [ACTION_AI_EXPLAIN_QUERY, ACTION_AI_EXPLAIN_EXECUTION_PLAN];

@injectable(() => [
  ActionService,
  MenuService,
  SqlDataSourceService,
  DataViewerService,
  AiAssistExplainQueryService,
  AiAssistExplainExecutionPlanService,
  AiAssistNodeMetadataService,
])
export class AiAssistIntegrationsBootstrap extends Bootstrap {
  constructor(
    private readonly actionService: ActionService,
    private readonly menuService: MenuService,
    private readonly sqlDataSourceService: SqlDataSourceService,
    private readonly dataViewerService: DataViewerService,
    private readonly explainQueryService: AiAssistExplainQueryService,
    private readonly explainExecutionPlanService: AiAssistExplainExecutionPlanService,
    private readonly nodeMetadataService: AiAssistNodeMetadataService,
  ) {
    super();
  }

  override register(): void {
    this.registerSqlEditorActions();
    this.registerNavTreeActions();
    this.registerDataViewerErrorAction();
  }

  // --- SQL editor: Explain query / Explain execution plan ---

  private registerSqlEditorActions(): void {
    this.menuService.addCreator({
      menus: [SQL_EDITOR_ACTIONS_MENU],
      contexts: [DATA_CONTEXT_SQL_EDITOR_DATA, DATA_CONTEXT_SQL_EDITOR_STATE],
      getItems: (_context, items) => [...items, ...SQL_EDITOR_AI_ACTIONS],
    });

    this.actionService.addHandler({
      id: 'dmp-ai-assist-sql-editor-handler',
      contexts: [DATA_CONTEXT_SQL_EDITOR_DATA, DATA_CONTEXT_SQL_EDITOR_STATE],
      actions: SQL_EDITOR_AI_ACTIONS,
      isActionApplicable: (context, action) => SQL_EDITOR_AI_ACTIONS.includes(action) && this.getSqlEditorConnectionKey(context) !== null,
      isDisabled: context => {
        const data = context.get(DATA_CONTEXT_SQL_EDITOR_DATA);
        return !data || data.isScriptEmpty;
      },
      handler: (context, action) => {
        const data = context.get(DATA_CONTEXT_SQL_EDITOR_DATA);
        const connectionKey = this.getSqlEditorConnectionKey(context);

        if (!data || !connectionKey) {
          return;
        }

        // NOTE: `value` is the whole script. Resolving the single statement under the cursor
        // (via the editor model) would be a refinement of this integration.
        const query = data.value;

        if (action === ACTION_AI_EXPLAIN_QUERY) {
          void this.explainQueryService.explainQuery(connectionKey, query);
        } else if (action === ACTION_AI_EXPLAIN_EXECUTION_PLAN) {
          void this.explainExecutionPlanService.explainExecutionPlan(connectionKey, query);
        }
      },
    });
  }

  private getSqlEditorConnectionKey(context: IDataContextProvider): IConnectionInfoParams | null {
    const state = context.get(DATA_CONTEXT_SQL_EDITOR_STATE);

    if (!state) {
      return null;
    }

    const executionContext = this.sqlDataSourceService.get(state.editorId)?.executionContext;

    if (!executionContext) {
      return null;
    }

    return { projectId: executionContext.projectId, connectionId: executionContext.connectionId };
  }

  // --- Navigation tree: Describe object ---

  private registerNavTreeActions(): void {
    this.menuService.addCreator({
      menus: [MENU_NAV_TREE],
      contexts: [DATA_CONTEXT_NAV_NODE],
      isApplicable: context => this.nodeMetadataService.getNodeConnectionKey(context.get(DATA_CONTEXT_NAV_NODE)) !== null,
      getItems: (_context, items) => [...items, ACTION_AI_DESCRIBE_OBJECT],
    });

    this.actionService.addHandler({
      id: 'dmp-ai-assist-nav-tree-handler',
      contexts: [DATA_CONTEXT_NAV_NODE],
      actions: [ACTION_AI_DESCRIBE_OBJECT],
      isActionApplicable: (context, action) =>
        action === ACTION_AI_DESCRIBE_OBJECT && this.nodeMetadataService.getNodeConnectionKey(context.get(DATA_CONTEXT_NAV_NODE)) !== null,
      handler: (context, action) => {
        if (action !== ACTION_AI_DESCRIBE_OBJECT) {
          return;
        }

        const node = context.get(DATA_CONTEXT_NAV_NODE);

        if (node) {
          void this.nodeMetadataService.describeNode(node);
        }
      },
    });
  }

  // --- Data viewer: Explain error ---

  private registerDataViewerErrorAction(): void {
    this.dataViewerService.errorActionsContainer.add(AiExplainErrorAction);
  }
}
