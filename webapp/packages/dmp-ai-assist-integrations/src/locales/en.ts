/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
export default [
  ['plugin_ai_assist_integrations_ask_ai', 'Ask AI'],
  ['plugin_ai_assist_integrations_ask_ai_explain_execution_plan_tooltip', 'Ask AI to explain the execution plan'],

  ['plugin_ai_assist_integrations_explain_query', 'Explain query'],
  ['plugin_ai_assist_integrations_explain_query_fail', 'Failed to explain the query'],

  ['plugin_ai_assist_integrations_explain_execution_plan_fail', 'Failed to explain the execution plan'],

  ['plugin_ai_assist_integrations_explain_node', 'Explain object'],
  ['plugin_ai_assist_integrations_explain_node_fail', 'Failed to explain the object'],

  ['plugin_ai_assist_integrations_meta_transfer_title', 'AI metadata transfer'],
  [
    'plugin_ai_assist_integrations_meta_transfer_message',
    'To use AI features, the database metadata (table and column names) will be transferred to the AI provider. Do you want to continue?',
  ],

  ['plugin_ai_assist_integrations_settings_title', 'AI'],
  ['plugin_ai_assist_integrations_settings_mcp_enabled', 'Enable MCP integration'],
  ['plugin_ai_assist_integrations_settings_meta_transfer_confirmed', 'Allow transferring metadata to AI'],
] as [string, string][];
