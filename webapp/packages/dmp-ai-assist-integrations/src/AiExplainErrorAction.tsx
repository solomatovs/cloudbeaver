/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { Button, type PlaceholderComponent, useResource, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import type { IErrorActionsContainerData } from '@cloudbeaver/plugin-data-viewer';
import { ConnectionSchemaManagerService } from '@cloudbeaver/plugin-datasource-context-switch';

import { AiAssistExplainQueryService } from './AiAssistExplainQueryService.js';
import { ConnectionInfoAiResource } from './ConnectionInfoAiResource.js';

/**
 * Data viewer error action: "Ask AI to explain the error" (SQL_FIX / ERROR).
 * Hidden unless the current connection has `metaTransferConfirmed === true`.
 * @see 03-services-resources.md §4 (dataViewer errorActionsContainer)
 */
export const AiExplainErrorAction: PlaceholderComponent<IErrorActionsContainerData> = observer(function AiExplainErrorAction({ model }) {
  const translate = useTranslate();
  const explainQueryService = useService(AiAssistExplainQueryService);
  const connectionSchemaManagerService = useService(ConnectionSchemaManagerService);

  const connectionKey = connectionSchemaManagerService.currentConnectionKey ?? null;
  const aiSettings = useResource(AiExplainErrorAction, ConnectionInfoAiResource, connectionKey);

  const error = model.source.error;

  if (!error || !connectionKey || aiSettings.data?.metaTransferConfirmed !== true) {
    return null;
  }

  function askAi() {
    if (connectionKey) {
      // for SQL editor results the source is a QueryDataSource whose options carry the executed query
      // (the server-side SQL_FIX handler requires a non-empty query)
      const options = model.source.options as { query?: string } | null;
      void explainQueryService.fixError(connectionKey, options?.query, error?.message ?? String(error));
    }
  }

  return (
    <Button variant="secondary" size="small" onClick={askAi}>
      {translate('plugin_ai_assist_integrations_ask_ai')}
    </Button>
  );
});
