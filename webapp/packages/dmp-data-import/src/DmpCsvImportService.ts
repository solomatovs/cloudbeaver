/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { ProcessSnackbar } from '@cloudbeaver/core-blocks';
import { injectable } from '@cloudbeaver/core-di';
import { NotificationService } from '@cloudbeaver/core-events';
import { AsyncTaskInfoService } from '@cloudbeaver/core-root';
import { GraphQLService } from '@cloudbeaver/core-sdk';
import { GlobalConstants, uuid } from '@cloudbeaver/core-utils';

/**
 * The analyzer result model (python PgCopyWithModel field names) as returned
 * by POST /api/dmp-csv/ and accepted back by the dmpCsvImport mutation.
 */
export interface IDmpCsvSettings {
  columns?: Record<string, string> | null;
  delimiter?: string | null;
  quote?: string | null;
  escape?: string | null;
  header?: boolean | null;
  ['null']?: string | null;
  file_encoding?: string | null;
  datestyle?: string | null;
  intervalstyle?: string | null;
  [key: string]: any;
}

export type DmpCsvProvider = 'postgresql' | 'clickhouse';

export interface IDmpCsvAnalyzeResult {
  uploadId: string;
  settings: IDmpCsvSettings;
  headers: string[] | null;
  /** Default CREATE TABLE template for the connection's provider (new-table mode). */
  ddlTemplate: string | null;
}

const IMPORT_MUTATION = `
  mutation dmpCsvImport(
    $projectId: ID!,
    $connectionId: ID!,
    $uploadId: String!,
    $settings: Object!,
    $contextId: ID,
    $resultsId: ID,
    $schemaNodePath: String,
    $tableName: String,
    $ddlTemplate: String
  ) {
    taskInfo: dmpCsvImport(
      projectId: $projectId,
      connectionId: $connectionId,
      uploadId: $uploadId,
      settings: $settings,
      contextId: $contextId,
      resultsId: $resultsId,
      schemaNodePath: $schemaNodePath,
      tableName: $tableName,
      ddlTemplate: $ddlTemplate
    ) {
      id
      name
      running
    }
  }
`;

export interface IDmpCsvImportArgs {
  projectId: string;
  connectionId: string;
  uploadId: string;
  settings: IDmpCsvSettings;
  contextId?: string;
  resultsId?: string;
  schemaNodePath?: string;
  tableName?: string;
  ddlTemplate?: string;
}

@injectable(() => [GraphQLService, AsyncTaskInfoService, NotificationService])
export class DmpCsvImportService {
  private readonly uploads = new Map<string, { upload: Promise<Response>; controller: AbortController }>();

  constructor(
    private readonly graphQLService: GraphQLService,
    private readonly asyncTaskInfoService: AsyncTaskInfoService,
    private readonly notificationService: NotificationService,
  ) {}

  /**
   * Starts a streaming upload and returns the detected settings.
   *
   * The file goes as the raw body of a POST that stays silent until the whole
   * import is over — a reverse proxy stops forwarding the body as soon as the
   * upstream answers, so the settings are picked up by a separate long-poll
   * GET instead. Nothing is buffered on disk or in memory along the way.
   */
  async uploadAndAnalyze(file: File, overrides?: Record<string, string | number>): Promise<IDmpCsvAnalyzeResult> {
    const uploadId = uuid();
    const params = new URLSearchParams({ uploadId });
    for (const [key, value] of Object.entries(overrides ?? {})) {
      params.set(key, String(value));
    }
    const base = GlobalConstants.absoluteServiceUrl('dmp-csv') + '/';

    const controller = new AbortController();
    const upload = fetch(`${base}?${params.toString()}`, {
      method: 'POST',
      body: file,
      headers: { 'Content-Type': 'application/octet-stream' },
      credentials: 'same-origin',
      signal: controller.signal,
      duplex: 'half',
    } as RequestInit);
    // the upload promise is resolved at the very end of the import
    upload.catch(() => undefined);

    const settingsResponse = await fetch(`${base}settings?uploadId=${encodeURIComponent(uploadId)}`, {
      method: 'GET',
      credentials: 'same-origin',
    });
    const payload = await settingsResponse.json().catch(() => null);

    if (!settingsResponse.ok || !payload || payload.event === 'error') {
      controller.abort();
      throw new Error(payload?.message ?? `HTTP ${settingsResponse.status}`);
    }

    this.uploads.set(uploadId, { upload, controller });
    return { uploadId, settings: payload.settings, headers: payload.headers ?? null, ddlTemplate: payload.ddlTemplate ?? null };
  }

  /**
   * Cancels a parked upload (dialog closed without import).
   */
  abort(uploadId: string): void {
    const upload = this.uploads.get(uploadId);
    if (upload) {
      this.uploads.delete(uploadId);
      upload.controller.abort();
    }
  }

  /**
   * Runs the import mutation and tracks the async task with a snackbar.
   *
   * No progress percent: the file is streamed straight into COPY / the
   * ClickHouse insert (fetch exposes no upload-progress events, and the server
   * does not even read the socket until the import is confirmed). Instead the
   * snackbar gets a Cancel button that aborts the upload socket — postgres
   * rolls the COPY back, clickhouse keeps the rows inserted so far.
   * @return true on success
   */
  async importCsv(args: IDmpCsvImportArgs, fileName: string): Promise<boolean> {
    let cancelled = false;
    const { controller } = this.notificationService.processNotification(
      () => ProcessSnackbar,
      {
        onCancel: () => {
          cancelled = true;
          this.abort(args.uploadId);
        },
      },
      { title: 'dmp_data_import_process_title', message: fileName },
    );

    try {
      const response = await this.graphQLService.client.request<{ taskInfo: { id: string } }>(IMPORT_MUTATION, args as any);

      const task = this.asyncTaskInfoService.create(async () => {
        const { taskInfo } = await this.graphQLService.sdk.getAsyncTaskInfo({ taskId: response.taskInfo.id, removeOnFinish: false });
        return taskInfo;
      });

      const info = await this.asyncTaskInfoService.run(task);

      controller.resolve(typeof info.taskResult === 'string' ? info.taskResult : 'dmp_data_import_success');
      return true;
    } catch (exception: any) {
      controller.reject(exception, cancelled ? 'dmp_data_import_cancelled' : 'dmp_data_import_fail');
      return false;
    } finally {
      this.uploads.delete(args.uploadId);
    }
  }
}
