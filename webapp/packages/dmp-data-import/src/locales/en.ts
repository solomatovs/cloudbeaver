/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
export default [
  ['dmp_data_import_action', 'Import CSV (PostgreSQL)...'],
  ['dmp_data_import_action_clickhouse', 'Import CSV (ClickHouse)...'],
  ['dmp_data_import_title', 'CSV import'],
  ['dmp_data_import_select_file', 'Select a CSV file — encoding, delimiter, header and column types will be detected automatically'],
  ['dmp_data_import_analyzing', 'Analyzing the file...'],
  ['dmp_data_import_analyze_failed', 'File analysis failed'],
  ['dmp_data_import_table_name', 'Table name'],
  ['dmp_data_import_encoding', 'Encoding'],
  ['dmp_data_import_delimiter', 'Delimiter'],
  ['dmp_data_import_quote', 'Quote'],
  ['dmp_data_import_escape', 'Escape'],
  ['dmp_data_import_has_header', 'First row is a header'],
  ['dmp_data_import_format_group', 'Format'],
  ['dmp_data_import_column_name', 'Column'],
  ['dmp_data_import_column_type', 'Type'],
  ['dmp_data_import_ddl_template', 'DDL template'],
  [
    'dmp_data_import_ddl_template_hint',
    'Executed as-is after substitution: ${table_path}, ${schema}, ${table}, ${columns}, ${columnNames}, ${firstColumn}. Empty = default template',
  ],
  [
    'dmp_data_import_clickhouse_utf8_note',
    'The file will be converted to UTF-8 on the fly: the ClickHouse driver accepts UTF-8 only',
  ],
  ['dmp_data_import_import', 'Import'],
  ['dmp_data_import_process_title', 'CSV import'],
  ['dmp_data_import_success', 'CSV import finished'],
  ['dmp_data_import_fail', 'CSV import failed'],
  ['dmp_data_import_cancelled', 'CSV import cancelled'],
] as [string, string][];
