/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { createAction } from '@cloudbeaver/core-view';

export const ACTION_AI_DESCRIBE_OBJECT = createAction('dmp-ai-describe-object', {
  icon: '/icons/ai_conversation_type_describe_object_sm.svg',
  label: 'plugin_ai_assist_integrations_explain_node',
  tooltip: 'plugin_ai_assist_integrations_explain_node',
});
