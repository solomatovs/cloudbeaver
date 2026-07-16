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
 * SQL editor integration: "Explain query" and "Fix error" (SQL_EXPLAIN / SQL_FIX).
 * Creates a conversation and pushes an EXPLAIN_QUERY / ERROR system message.
 */
@injectable(() => [AiAssistSystemMessageService, NotificationService])
export class AiAssistExplainQueryService {
  constructor(
    private readonly systemMessageService: AiAssistSystemMessageService,
    private readonly notificationService: NotificationService,
  ) {}

  async explainQuery(connectionKey: IConnectionInfoParams, query: string): Promise<void> {
    try {
      await this.systemMessageService.startSystemMessage(
        connectionKey,
        AiIntegrationPromptGenerator.SqlExplain,
        AiSystemMessageType.ExplainQuery,
        { query },
      );
    } catch (exception: any) {
      this.notificationService.logException(exception, 'plugin_ai_assist_integrations_explain_query_fail');
    }
  }

  async fixError(connectionKey: IConnectionInfoParams, query: string | undefined, error: string): Promise<void> {
    try {
      // the server-side handler (`WebServiceAI.getErrorMessage`) reads `errorMessage` and requires a non-empty `query`
      await this.systemMessageService.startSystemMessage(connectionKey, AiIntegrationPromptGenerator.SqlFix, AiSystemMessageType.Error, {
        query,
        errorMessage: error,
      });
    } catch (exception: any) {
      this.notificationService.logException(exception, 'plugin_ai_assist_integrations_explain_query_fail');
    }
  }
}
