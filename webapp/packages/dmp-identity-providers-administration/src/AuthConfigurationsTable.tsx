/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { reaction } from 'mobx';
import { observer } from 'mobx-react-lite';

import { ADMINISTRATION_TABLE_DEFAULT_ROW_HEIGHT, AdministrationTableStyles } from '@cloudbeaver/core-administration';
import { AuthProvidersResource } from '@cloudbeaver/core-authentication';
import { Checkbox, IconOrImage, Link, s, useResource, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { resourceKeyList } from '@cloudbeaver/core-resource';
import type { AdminAuthProviderConfiguration } from '@cloudbeaver/core-sdk';
import { DataGrid, TableRowSelect, useCreateGridReactiveValue } from '@cloudbeaver/plugin-data-grid';

import { AuthConfigurationsTableOptionsPanelService } from './AuthConfigurationsTableOptionsPanelService.js';

interface Props {
  configurations: AdminAuthProviderConfiguration[];
}

const SELECT_COLUMN = { key: 'select', label: '' };
const NAME_COLUMN = { key: 'name', label: 'administration_identity_providers_provider_configuration_name' };
const PROVIDER_COLUMN = { key: 'provider', label: 'administration_identity_providers_provider' };
const DESCRIPTION_COLUMN = { key: 'description', label: 'administration_identity_providers_provider_configuration_description' };
const DISABLED_COLUMN = { key: 'disabled', label: 'administration_identity_providers_provider_configuration_disabled' };

const COLUMNS = [SELECT_COLUMN, NAME_COLUMN, PROVIDER_COLUMN, DESCRIPTION_COLUMN, DISABLED_COLUMN];

export const AuthConfigurationsTable = observer<Props>(function AuthConfigurationsTable({ configurations }) {
  const translate = useTranslate();
  const styles = useS(AdministrationTableStyles);
  const optionsPanelService = useService(AuthConfigurationsTableOptionsPanelService);

  const providersLoader = useResource(
    AuthConfigurationsTable,
    AuthProvidersResource,
    resourceKeyList(Array.from(new Set(configurations.map(configuration => configuration.providerId)))),
  );
  const providers = providersLoader.data;

  const columnsCount = useCreateGridReactiveValue(() => COLUMNS.length, null, [COLUMNS]);
  const rowsCount = useCreateGridReactiveValue(
    () => configurations.length,
    onValueChange => reaction(() => configurations.length, onValueChange),
    [configurations],
  );

  function getCell(rowIdx: number, colIdx: number) {
    const row = configurations[rowIdx];
    const column = COLUMNS[colIdx];

    if (!row || !column) {
      return null;
    }

    if (column.key === SELECT_COLUMN.key) {
      return <TableRowSelect id={row.id} />;
    }

    if (column.key === NAME_COLUMN.key) {
      const provider = providers.find(provider => provider?.id === row.providerId);
      const icon = row.iconURL || provider?.icon;

      return (
        <div
          tabIndex={0}
          title={row.displayName}
          className="tw:flex tw:cursor-pointer tw:items-center tw:gap-2 tw:outline-none"
          onClick={() => optionsPanelService.open(row.id)}
        >
          {icon && <IconOrImage className="tw:w-4" icon={icon} />}
          <Link truncate>{row.displayName}</Link>
        </div>
      );
    }

    if (column.key === PROVIDER_COLUMN.key) {
      return <span title={row.providerId}>{row.providerId}</span>;
    }

    if (column.key === DESCRIPTION_COLUMN.key) {
      return <span title={row.description}>{row.description}</span>;
    }

    if (column.key === DISABLED_COLUMN.key) {
      return (
        <div className="tw:flex tw:w-full tw:h-full tw:items-center tw:justify-center">
          <Checkbox checked={row.disabled} disabled />
        </div>
      );
    }

    return null;
  }

  const cell = useCreateGridReactiveValue(getCell, (onValueChange, rowIdx, colIdx) => reaction(() => getCell(rowIdx, colIdx), onValueChange), [
    COLUMNS,
    configurations,
    providers,
    optionsPanelService,
  ]);

  function getHeaderText(colIdx: number) {
    return translate(COLUMNS[colIdx]?.label) ?? '';
  }

  function getHeaderElement(colIdx: number) {
    if (colIdx === 0) {
      return <TableRowSelect isRoot />;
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
