/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { reaction } from 'mobx';
import { observer } from 'mobx-react-lite';

import { ADMINISTRATION_TABLE_DEFAULT_ROW_HEIGHT, AdministrationTableStyles } from '@cloudbeaver/core-administration';
import { Checkbox, Link, s, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { AiToolboxStatus } from '@cloudbeaver/core-sdk';
import { DataGrid, TableRowSelect, useCreateGridReactiveValue } from '@cloudbeaver/plugin-data-grid';
import { Command } from '@dbeaver/ui-kit';

import type { McpServer } from './McpServersResource.js';

interface Props {
  servers: McpServer[];
  onEdit: (id: string) => void;
  onToggleEnabled: (id: string, enabled: boolean) => void;
}

const SELECT_COLUMN = { key: 'select', label: '' };
const NAME_COLUMN = { key: 'name', label: 'plugin_tools_and_mcp_column_name' };
const DESCRIPTION_COLUMN = { key: 'description', label: 'plugin_tools_and_mcp_column_description' };
const STATUS_COLUMN = { key: 'status', label: 'plugin_tools_and_mcp_column_status' };
const ENABLED_COLUMN = { key: 'enabled', label: 'plugin_tools_and_mcp_column_enabled' };

const COLUMNS = [SELECT_COLUMN, NAME_COLUMN, DESCRIPTION_COLUMN, STATUS_COLUMN, ENABLED_COLUMN];

const STATUS_TOKEN: Record<AiToolboxStatus, string> = {
  [AiToolboxStatus.Available]: 'plugin_tools_and_mcp_status_available',
  [AiToolboxStatus.Disabled]: 'plugin_tools_and_mcp_status_disabled',
  [AiToolboxStatus.Error]: 'plugin_tools_and_mcp_status_error',
};

export const McpServersGrid = observer<Props>(function McpServersGrid({ servers, onEdit, onToggleEnabled }) {
  const translate = useTranslate();
  const styles = useS(AdministrationTableStyles);

  const columnsCount = useCreateGridReactiveValue(() => COLUMNS.length, null, [COLUMNS]);
  const rowsCount = useCreateGridReactiveValue(
    () => servers.length,
    onValueChange => reaction(() => servers.length, onValueChange),
    [servers],
  );

  function getCell(rowIdx: number, colIdx: number) {
    const row = servers[rowIdx];
    const column = COLUMNS[colIdx];

    if (!row || !column) {
      return null;
    }

    if (column.key === SELECT_COLUMN.key) {
      return <TableRowSelect id={row.id} />;
    }

    if (column.key === NAME_COLUMN.key) {
      const name = row.name || row.id;
      return (
        <Command
          render={<div />}
          tabIndex={0}
          title={row.description ?? name}
          className="tw:flex tw:cursor-pointer tw:items-center tw:gap-2 tw:outline-none"
          onClick={() => onEdit(row.id)}
        >
          <Link truncate>{name}</Link>
        </Command>
      );
    }

    if (column.key === DESCRIPTION_COLUMN.key) {
      const description = row.description ?? '';
      return <span title={description}>{description}</span>;
    }

    if (column.key === STATUS_COLUMN.key) {
      const status = row.enabled
        ? translate(STATUS_TOKEN[row.status] ?? 'plugin_tools_and_mcp_status_available')
        : translate('plugin_tools_and_mcp_status_disabled');
      return <span title={row.statusMessage ?? status}>{status}</span>;
    }

    if (column.key === ENABLED_COLUMN.key) {
      const title = row.internal ? translate('plugin_tools_and_mcp_internal_always_enabled') : undefined;

      return (
        <Checkbox
          className="tw:flex tw:w-full tw:h-full tw:items-center tw:justify-center"
          aria-label={translate('plugin_tools_and_mcp_column_enabled')}
          tabIndex={0}
          title={title}
          checked={row.enabled}
          disabled={row.internal}
          onChange={() => onToggleEnabled(row.id, !row.enabled)}
        />
      );
    }

    return null;
  }

  const cell = useCreateGridReactiveValue(getCell, (onValueChange, rowIdx, colIdx) => reaction(() => getCell(rowIdx, colIdx), onValueChange), [
    COLUMNS,
    servers,
    onEdit,
    onToggleEnabled,
  ]);

  function getHeaderText(colIdx: number) {
    return translate(COLUMNS[colIdx]?.label) ?? '';
  }

  function getHeaderElement(colIdx: number) {
    if (colIdx === 0) {
      return <TableRowSelect isRoot />;
    }

    const column = COLUMNS[colIdx];

    if (column?.key === STATUS_COLUMN.key || column?.key === ENABLED_COLUMN.key) {
      const tooltip =
        column.key === STATUS_COLUMN.key
          ? translate('plugin_tools_and_mcp_column_status_tooltip')
          : translate('plugin_tools_and_mcp_column_enabled_tooltip');

      return (
        <span className="tw:cursor-help" title={tooltip}>
          {getHeaderText(colIdx)}
        </span>
      );
    }

    return getHeaderText(colIdx);
  }

  const headerElement = useCreateGridReactiveValue(
    getHeaderElement,
    (onValueChange, colIdx) => reaction(() => getHeaderElement(colIdx), onValueChange),
    [COLUMNS, translate],
  );

  const headerText = useCreateGridReactiveValue(getHeaderText, (onValueChange, colIdx) => reaction(() => getHeaderText(colIdx), onValueChange), [
    COLUMNS,
    translate,
  ]);

  return (
    <div className="tw:overflow-auto tw:h-full tw:max-w-full theme-text-on-surface">
      <DataGrid
        columnCount={columnsCount}
        rowCount={rowsCount}
        getHeaderResizable={colIdx => colIdx > 0}
        getRowHeight={() => ADMINISTRATION_TABLE_DEFAULT_ROW_HEIGHT}
        getHeaderPinned={colIdx => colIdx <= 0}
        headerText={headerText}
        headerElement={headerElement}
        cell={cell}
        className={s(styles, { table: true })}
      />
    </div>
  );
});
