/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
export default [
  ['plugin_ai_administration_profile_tab_title', 'AI'],
  ['plugin_ai_administration_menu_title', 'AI'],
  ['plugin_ai_administration_settings_group_title', 'AI Settings'],
  [
    'plugin_ai_administration_settings_group_description',
    'To enable AI smart completion, CloudBeaver will transfer information about your database metadata (table names, column names and other information) to {arg:engine}.',
  ],
  ['plugin_ai_administration_engine_label', 'Engine'],
  ['plugin_ai_administration_engine_description', 'The currently active engine is selected'],
  ['plugin_ai_administration_model_label', 'Model'],
  ['plugin_ai_administration_rag_label', 'Enable RAG'],
  ['plugin_ai_administration_rag_description', 'Use retrieval-augmented generation to enrich AI responses with database metadata'],
  ['plugin_ai_administration_language_label', 'Language'],
  ['plugin_ai_administration_language_description', 'Default language used for AI responses'],
  ['plugin_ai_administration_language_validation_error', 'Language contains invalid characters'],
  ['plugin_ai_administration_language_length_validation_error', 'Language name is too long'],
  ['plugin_ai_administration_engine_properties_group_title', 'Model settings'],
  ['plugin_ai_administration_engine_properties_recompute', 'Refresh properties'],
  ['plugin_ai_administration_functions_title', 'Functions'],
  ['plugin_ai_administration_functions_enable', 'Enable AI functions'],
  ['plugin_ai_administration_functions_enable_description', 'Allow the assistant to call functions and MCP tools'],
  ['plugin_ai_administration_functions_empty', 'No functions available'],
] as [string, string][];
