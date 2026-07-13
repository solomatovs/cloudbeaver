/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import type { IConnectionInfoParams } from '@cloudbeaver/core-connections';
import { injectable } from '@cloudbeaver/core-di';
import { NotificationService } from '@cloudbeaver/core-events';

import { AiAssistSystemMessageService, AiIntegrationPromptGenerator, AiSystemMessageType } from './AiAssistSystemMessageService.js';

/**
 * SQL editor integration: "Explain execution plan" (SQL_EXECUTION_PLAN).
 * Creates a conversation and pushes an EXPLAIN_EXECUTION_PLAN system message.
 */
@injectable(() => [AiAssistSystemMessageService, NotificationService])
export class AiAssistExplainExecutionPlanService {
  constructor(
    private readonly systemMessageService: AiAssistSystemMessageService,
    private readonly notificationService: NotificationService,
  ) {}

  async explainExecutionPlan(connectionKey: IConnectionInfoParams, query: string): Promise<void> {
    try {
      await this.systemMessageService.startSystemMessage(
        connectionKey,
        AiIntegrationPromptGenerator.SqlExecutionPlan,
        AiSystemMessageType.ExplainExecutionPlan,
        { query },
      );
    } catch (exception: any) {
      this.notificationService.logException(exception, 'plugin_ai_assist_integrations_explain_execution_plan_fail');
    }
  }
}
