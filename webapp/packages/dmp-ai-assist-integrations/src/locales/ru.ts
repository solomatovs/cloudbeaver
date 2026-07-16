/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
export default [
  ['plugin_ai_assist_integrations_ask_ai', 'Спросить ИИ'],
  ['plugin_ai_assist_integrations_ask_ai_explain_execution_plan_tooltip', 'Попросить ИИ объяснить план выполнения'],

  ['plugin_ai_assist_integrations_explain_query', 'Объяснить запрос'],
  ['plugin_ai_assist_integrations_explain_query_fail', 'Не удалось объяснить запрос'],

  ['plugin_ai_assist_integrations_explain_execution_plan_fail', 'Не удалось объяснить план выполнения'],

  ['plugin_ai_assist_integrations_explain_node', 'Объяснить объект'],
  ['plugin_ai_assist_integrations_explain_node_fail', 'Не удалось объяснить объект'],

  ['plugin_ai_assist_integrations_meta_transfer_title', 'Передача метаданных в ИИ'],
  [
    'plugin_ai_assist_integrations_meta_transfer_message',
    'Для использования функций ИИ метаданные базы данных (названия таблиц и колонок) будут переданы провайдеру ИИ. Продолжить?',
  ],

  ['plugin_ai_assist_integrations_settings_title', 'ИИ'],
  ['plugin_ai_assist_integrations_settings_mcp_enabled', 'Включить интеграцию MCP'],
  ['plugin_ai_assist_integrations_settings_meta_transfer_confirmed', 'Разрешить передачу метаданных в ИИ'],
] as [string, string][];
