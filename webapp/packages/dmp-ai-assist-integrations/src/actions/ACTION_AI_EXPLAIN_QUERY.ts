/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { createAction } from '@cloudbeaver/core-view';

export const ACTION_AI_EXPLAIN_QUERY = createAction('dmp-ai-explain-query', {
  icon: '/icons/ai_conversation_type_explain_query_sm.svg',
  label: 'plugin_ai_assist_integrations_explain_query',
  tooltip: 'plugin_ai_assist_integrations_explain_query',
});
