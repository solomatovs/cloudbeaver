/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
export default [
  ['plugin_ai_administration_profile_tab_title', 'AI'],
  ['plugin_ai_administration_menu_title', 'AI Настройки'],
  ['plugin_ai_administration_settings_group_title', 'AI Настройки'],
  [
    'plugin_ai_administration_settings_group_description',
    'Для выполнения AI интеллектуального дополнения CloudBeaver будет передавать информацию о метаданных вашей базы данных (имена таблиц, столбцов и другую информацию) в {arg:engine}.',
  ],
  ['plugin_ai_administration_engine_label', 'Движок'],
  ['plugin_ai_administration_engine_description', 'Выбран текущий активный движок'],
  ['plugin_ai_administration_model_label', 'Модель'],
  ['plugin_ai_administration_rag_label', 'Включить RAG'],
  ['plugin_ai_administration_rag_description', 'Использовать retrieval-augmented generation для обогащения ответов метаданными базы данных'],
  ['plugin_ai_administration_language_label', 'Язык'],
  ['plugin_ai_administration_language_description', 'Язык по умолчанию для ответов ИИ'],
  ['plugin_ai_administration_language_validation_error', 'Название языка содержит недопустимые символы'],
  ['plugin_ai_administration_language_length_validation_error', 'Название языка слишком длинное'],
  ['plugin_ai_administration_engine_properties_group_title', 'Настройки модели'],
  ['plugin_ai_administration_engine_properties_recompute', 'Обновить свойства'],
  ['plugin_ai_administration_functions_title', 'Функции'],
  ['plugin_ai_administration_functions_enable', 'Включить AI-функции'],
  ['plugin_ai_administration_functions_enable_description', 'Разрешить ассистенту вызывать функции и MCP-инструменты'],
  ['plugin_ai_administration_functions_empty', 'Нет доступных функций'],
] as [string, string][];
