/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
export default [
  ['plugin_tools_and_mcp_tab_title', 'Инструменты и MCP'],

  ['plugin_tools_and_mcp_column_name', 'Название'],
  ['plugin_tools_and_mcp_column_description', 'Описание'],
  ['plugin_tools_and_mcp_column_enabled', 'Включён'],
  ['plugin_tools_and_mcp_column_enabled_tooltip', 'Включён ли MCP-сервер'],
  ['plugin_tools_and_mcp_column_status', 'Статус'],
  ['plugin_tools_and_mcp_column_status_tooltip', 'Текущий статус подключения MCP-сервера'],

  ['plugin_tools_and_mcp_status_available', 'Доступен'],
  ['plugin_tools_and_mcp_status_disabled', 'Отключён'],
  ['plugin_tools_and_mcp_status_enabled', 'Включён'],
  ['plugin_tools_and_mcp_status_error', 'Ошибка'],

  ['plugin_tools_and_mcp_server_create', 'Добавить MCP-сервер'],
  ['plugin_tools_and_mcp_server_edit', 'Редактировать MCP-сервер'],

  ['plugin_tools_and_mcp_form_tab_options', 'Параметры'],
  ['plugin_tools_and_mcp_form_tab_headers', 'Заголовки'],
  ['plugin_tools_and_mcp_form_options_id', 'Идентификатор'],
  ['plugin_tools_and_mcp_form_options_id_validation', 'Идентификатор обязателен'],
  ['plugin_tools_and_mcp_form_options_configuration_url', 'URL'],
  ['plugin_tools_and_mcp_form_options_enabled', 'Включён'],
  ['plugin_tools_and_mcp_form_options_group_status', 'Статус'],
  ['plugin_tools_and_mcp_form_options_status_message', 'Сообщение о статусе'],
  ['plugin_tools_and_mcp_form_name_exists', 'MCP-сервер с таким идентификатором уже существует'],
  ['plugin_tools_and_mcp_form_url_required', 'URL обязателен'],
  ['plugin_tools_and_mcp_form_json_invalid_message', 'Заголовки должны быть корректным JSON-объектом'],
  ['plugin_tools_and_mcp_form_created', 'MCP-сервер создан'],
  ['plugin_tools_and_mcp_form_updated', 'MCP-сервер обновлён'],
  ['plugin_tools_and_mcp_form_error_save_fail', 'Не удалось сохранить настройки MCP-сервера'],

  ['plugin_tools_and_mcp_internal_enabled_tooltip', 'Включить вызов инструментов (функций) ИИ'],

  ['plugin_tools_and_mcp_enable_label', 'Включить Tools & MCP'],
  ['plugin_tools_and_mcp_enable_tooltip', 'Включить или отключить функцию Tools & MCP'],
  ['plugin_tools_and_mcp_add_tooltip', 'Добавить MCP сервер'],
  ['plugin_tools_and_mcp_delete_tooltip', 'Удалить выбранные'],
  ['plugin_tools_and_mcp_internal_always_enabled', 'Внутренние MCP серверы всегда включены'],

  ['plugin_tools_and_mcp_delete_confirmation', 'Вы уверены, что хотите удалить этот MCP-сервер?'],
  ['plugin_tools_and_mcp_delete_success', 'MCP-сервер удалён'],
  ['plugin_tools_and_mcp_delete_fail', 'Не удалось удалить MCP-сервер'],
  ['plugin_tools_and_mcp_delete_partial_fail', 'Некоторые MCP-серверы не удалось удалить'],

  ['plugin_tools_and_mcp_servers_empty', 'MCP-серверы не настроены'],
  ['plugin_tools_and_mcp_tools_empty', 'У этого MCP-сервера нет инструментов'],

  ['plugin_tools_and_mcp_list_update_success', 'Настройки набора инструментов обновлены'],
  ['plugin_tools_and_mcp_list_update_fail', 'Не удалось обновить настройки набора инструментов'],
] as [string, string][];
