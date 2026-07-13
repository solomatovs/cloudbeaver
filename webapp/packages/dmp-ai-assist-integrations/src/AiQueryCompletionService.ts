/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import type { IConnectionExecutionContextInfo } from '@cloudbeaver/core-connections';
import { injectable } from '@cloudbeaver/core-di';
import { AsyncTaskInfoService } from '@cloudbeaver/core-root';
import { GraphQLService } from '@cloudbeaver/core-sdk';

/**
 * Legacy inline SQL completion (`asyncAiPerformQueryCompletion` / `...Result`).
 * Runs an async task producing an AI-completed SQL string for a natural-language request.
 * @see 02-enums-events-sdk.md (legacy inline SQL completion)
 */
@injectable(() => [GraphQLService, AsyncTaskInfoService])
export class AiQueryCompletionService {
  constructor(
    private readonly graphQLService: GraphQLService,
    private readonly asyncTaskInfoService: AsyncTaskInfoService,
  ) {}

  async performQueryCompletion(context: IConnectionExecutionContextInfo, request: string): Promise<string | null> {
    const task = this.asyncTaskInfoService.create(async () => {
      const { taskInfo } = await this.graphQLService.sdk.dmpAsyncAiPerformQueryCompletion({
        projectId: context.projectId,
        connectionId: context.connectionId,
        contextId: context.id,
        request,
      });

      return taskInfo;
    });

    try {
      const info = await this.asyncTaskInfoService.run(task);
      const { result } = await this.graphQLService.sdk.dmpAsyncAiPerformQueryCompletionResult({ taskId: info.id });

      return result ?? null;
    } finally {
      await this.asyncTaskInfoService.remove(task.id).catch(() => {});
    }
  }
}
