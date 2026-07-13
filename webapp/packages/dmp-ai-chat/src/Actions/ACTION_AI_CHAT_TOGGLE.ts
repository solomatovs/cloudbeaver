/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { createAction } from '@cloudbeaver/core-view';

export const ACTION_AI_CHAT_TOGGLE = createAction('dmp-ai-chat-toggle', {
  label: 'plugin_ai_chat_label',
  tooltip: 'plugin_ai_chat_tooltip',
  icon: '/icons/ai_sm.svg',
  type: 'checkbox',
});
