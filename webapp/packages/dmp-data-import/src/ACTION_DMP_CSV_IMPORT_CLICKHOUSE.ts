/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { createAction } from '@cloudbeaver/core-view';

export const ACTION_DMP_CSV_IMPORT_CLICKHOUSE = createAction('dmp-csv-import-clickhouse', {
  icon: '/icons/data-import.svg',
  label: 'dmp_data_import_action_clickhouse',
  tooltip: 'dmp_data_import_action_clickhouse',
});
