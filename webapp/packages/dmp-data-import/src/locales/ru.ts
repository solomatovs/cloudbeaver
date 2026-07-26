/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
export default [
  ['dmp_data_import_action', 'Импорт CSV (PostgreSQL)...'],
  ['dmp_data_import_action_clickhouse', 'Импорт CSV (ClickHouse)...'],
  ['dmp_data_import_title', 'Импорт CSV'],
  ['dmp_data_import_select_file', 'Выберите CSV-файл — кодировка, разделитель, заголовок и типы колонок будут определены автоматически'],
  ['dmp_data_import_analyzing', 'Анализ файла...'],
  ['dmp_data_import_analyze_failed', 'Не удалось проанализировать файл'],
  ['dmp_data_import_table_name', 'Имя таблицы'],
  ['dmp_data_import_encoding', 'Кодировка'],
  ['dmp_data_import_delimiter', 'Разделитель'],
  ['dmp_data_import_quote', 'Кавычка'],
  ['dmp_data_import_escape', 'Экранирование'],
  ['dmp_data_import_has_header', 'Первая строка — заголовок'],
  ['dmp_data_import_format_group', 'Формат'],
  ['dmp_data_import_column_name', 'Колонка'],
  ['dmp_data_import_column_type', 'Тип'],
  ['dmp_data_import_ddl_template', 'Шаблон DDL'],
  [
    'dmp_data_import_ddl_template_hint',
    'Выполняется как есть после подстановки: ${table_path}, ${schema}, ${table}, ${columns}, ${columnNames}, ${firstColumn}. Пусто — шаблон по умолчанию',
  ],
  [
    'dmp_data_import_clickhouse_utf8_note',
    'Файл будет сконвертирован в UTF-8 на лету: драйвер ClickHouse принимает только UTF-8',
  ],
  ['dmp_data_import_import', 'Импортировать'],
  ['dmp_data_import_process_title', 'Импорт CSV'],
  ['dmp_data_import_success', 'Импорт CSV завершён'],
  ['dmp_data_import_fail', 'Импорт CSV не удался'],
  ['dmp_data_import_cancelled', 'Импорт CSV отменён'],
] as [string, string][];
