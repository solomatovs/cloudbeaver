/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { importLazyComponent } from '@cloudbeaver/core-blocks';
import { Bootstrap, injectable } from '@cloudbeaver/core-di';
import { CommonDialogService, DialogueStateResult } from '@cloudbeaver/core-dialogs';
import { NotificationService } from '@cloudbeaver/core-events';
import { ConnectionInfoResource } from '@cloudbeaver/core-connections';
import { DATA_CONTEXT_NAV_NODE, EObjectFeature, NavTreeResource, type NavNode } from '@cloudbeaver/core-navigation-tree';
import { ACTION_IMPORT, ActionService, MenuService } from '@cloudbeaver/core-view';
import {
  DATA_CONTEXT_DV_DDM,
  DATA_CONTEXT_DV_DDM_RESULT_INDEX,
  isResultSetDataModel,
} from '@cloudbeaver/plugin-data-viewer';
import { MENU_NAV_TREE } from '@cloudbeaver/plugin-navigation-tree';

import { ACTION_DMP_CSV_IMPORT } from './ACTION_DMP_CSV_IMPORT.js';
import { ACTION_DMP_CSV_IMPORT_CLICKHOUSE } from './ACTION_DMP_CSV_IMPORT_CLICKHOUSE.js';
import { DmpCsvImportService, type DmpCsvProvider } from './DmpCsvImportService.js';

const DmpCsvImportDialog = importLazyComponent(() => import('./DmpCsvImportDialog/DmpCsvImportDialog.js').then(m => m.DmpCsvImportDialog));

interface INodeIds {
  projectId: string;
  connectionId: string;
}

// node id format: node://<projectId>/datasources/<connectionId>/...
function parseNodeIds(nodeId: string): INodeIds | null {
  const match = /^node:\/\/([^/]+)\/datasources\/([^/]+)(?:\/|$)/.exec(nodeId);
  if (!match) {
    return null;
  }
  return { projectId: match[1]!, connectionId: match[2]! };
}

// the streamed import has a DB-specific sink: postgres COPY / clickhouse insert
function driverProvider(driverId: string | undefined): DmpCsvProvider | null {
  if (driverId?.startsWith('postgresql:')) {
    return 'postgresql';
  }
  if (driverId?.startsWith('clickhouse:')) {
    return 'clickhouse';
  }
  return null;
}

function isSchemaNode(node: NavNode | undefined): boolean {
  return !!node && !!node.objectFeatures.includes(EObjectFeature.schema) && parseNodeIds(node.uri) !== null;
}

@injectable(() => [
  MenuService,
  ActionService,
  CommonDialogService,
  NotificationService,
  NavTreeResource,
  ConnectionInfoResource,
  DmpCsvImportService,
])
export class DmpCsvImportBootstrap extends Bootstrap {
  constructor(
    private readonly menuService: MenuService,
    private readonly actionService: ActionService,
    private readonly commonDialogService: CommonDialogService,
    private readonly notificationService: NotificationService,
    private readonly navTreeResource: NavTreeResource,
    private readonly connectionInfoResource: ConnectionInfoResource,
    private readonly dmpCsvImportService: DmpCsvImportService,
  ) {
    super();
  }

  /** Streamed import provider of a schema/database tree node (null = unsupported). */
  private nodeProvider(node: NavNode | undefined): DmpCsvProvider | null {
    if (!isSchemaNode(node) || !node?.projectId) {
      return null;
    }
    const key = this.connectionInfoResource.getConnectionIdForNodeId(node.projectId, node.uri);
    const connection = key ? this.connectionInfoResource.get(key) : undefined;
    return driverProvider(connection?.driverId);
  }

  private resultSetProvider(model: any): DmpCsvProvider | null {
    const executionContext = model?.source?.executionContext?.context;
    if (!executionContext) {
      return null;
    }
    const connection = this.connectionInfoResource.get({
      projectId: executionContext.projectId,
      connectionId: executionContext.connectionId,
    });
    return driverProvider(connection?.driverId);
  }

  override register(): void {
    this.menuService.addCreator({
      menus: [MENU_NAV_TREE],
      contexts: [DATA_CONTEXT_NAV_NODE],
      isApplicable: context => this.nodeProvider(context.get(DATA_CONTEXT_NAV_NODE)) !== null,
      getItems: (context, items) => {
        const provider = this.nodeProvider(context.get(DATA_CONTEXT_NAV_NODE));
        return [...items, provider === 'clickhouse' ? ACTION_DMP_CSV_IMPORT_CLICKHOUSE : ACTION_DMP_CSV_IMPORT];
      },
    });

    this.actionService.addHandler({
      id: 'dmp-csv-import-handler',
      contexts: [DATA_CONTEXT_NAV_NODE],
      actions: [ACTION_DMP_CSV_IMPORT, ACTION_DMP_CSV_IMPORT_CLICKHOUSE],
      isActionApplicable: (context, action) => {
        const provider = this.nodeProvider(context.get(DATA_CONTEXT_NAV_NODE));
        return (
          (action === ACTION_DMP_CSV_IMPORT && provider === 'postgresql') ||
          (action === ACTION_DMP_CSV_IMPORT_CLICKHOUSE && provider === 'clickhouse')
        );
      },
      handler: async (context, action) => {
        if (action !== ACTION_DMP_CSV_IMPORT && action !== ACTION_DMP_CSV_IMPORT_CLICKHOUSE) {
          return;
        }
        const node = context.get(DATA_CONTEXT_NAV_NODE);
        const provider = this.nodeProvider(node);
        if (node && provider) {
          await this.importIntoSchema(node, provider);
        }
      },
    });

    // The data grid's IMPORT button: the stock dialog offers no settings step,
    // so the DMP dialog takes over (registered before plugin-data-import, and
    // ActionService picks the first matching handler).
    this.actionService.addHandler({
      id: 'dmp-csv-import-grid-handler',
      contexts: [DATA_CONTEXT_DV_DDM, DATA_CONTEXT_DV_DDM_RESULT_INDEX],
      actions: [ACTION_IMPORT],
      isActionApplicable: (context, action) =>
        action === ACTION_IMPORT && this.resultSetProvider(context.get(DATA_CONTEXT_DV_DDM)) !== null,
      handler: async (context, action) => {
        if (action !== ACTION_IMPORT) {
          return;
        }
        await this.importIntoResultSet(context.get(DATA_CONTEXT_DV_DDM), context.get(DATA_CONTEXT_DV_DDM_RESULT_INDEX));
      },
    });
  }

  private async importIntoResultSet(model: any, resultIndex: number | undefined): Promise<void> {
    if (!isResultSetDataModel(model) || resultIndex === undefined) {
      this.notificationService.logError({ title: 'dmp_data_import_fail', message: 'Result set is not available' });
      return;
    }

    const result = model.source.getResult(resultIndex);
    const executionContext = model.source.executionContext?.context;
    const provider = this.resultSetProvider(model);

    if (!result?.id || !executionContext || !provider) {
      this.notificationService.logError({ title: 'dmp_data_import_fail', message: 'Execution context is not available' });
      return;
    }

    const { status, result: dialogResult } = await this.commonDialogService.open(DmpCsvImportDialog, {
      target: model.name ?? model.id,
      newTable: false,
      provider,
    });

    if (status !== DialogueStateResult.Resolved || !dialogResult) {
      return;
    }

    const success = await this.dmpCsvImportService.importCsv(
      {
        projectId: executionContext.projectId,
        connectionId: executionContext.connectionId,
        uploadId: dialogResult.uploadId,
        settings: dialogResult.settings,
        contextId: executionContext.id,
        resultsId: result.id,
      },
      dialogResult.fileName,
    );

    if (success) {
      await model.refresh();
    }
  }

  private async importIntoSchema(node: NavNode, provider: DmpCsvProvider): Promise<void> {
    const ids = parseNodeIds(node.uri);
    if (!ids) {
      this.notificationService.logError({ title: 'dmp_data_import_fail', message: `Unsupported node id: ${node.uri}` });
      return;
    }

    const { status, result } = await this.commonDialogService.open(DmpCsvImportDialog, {
      target: node.name ?? node.uri,
      newTable: true,
      provider,
    });

    if (status !== DialogueStateResult.Resolved || !result) {
      return;
    }

    const success = await this.dmpCsvImportService.importCsv(
      {
        projectId: ids.projectId,
        connectionId: ids.connectionId,
        uploadId: result.uploadId,
        settings: result.settings,
        schemaNodePath: node.uri,
        tableName: result.tableName,
        ddlTemplate: result.ddlTemplate,
      },
      result.fileName,
    );

    if (success) {
      try {
        await this.navTreeResource.refreshTree(node.uri);
      } catch {
        // tree refresh is best-effort
      }
    }
  }
}
