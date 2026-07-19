/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { autorun, observable } from 'mobx';
import { observer } from 'mobx-react-lite';
import { useEffect, useState } from 'react';

import { type IProperty, PropertiesTable } from '@cloudbeaver/core-blocks';
import { uuid } from '@cloudbeaver/core-utils';

export const KERBEROS_ROLE_MAP_PARAM = 'krb-role-map';

interface Props {
  /** Configuration parameters record of the form state; the map is serialized into `krb-role-map`. */
  parameters: Record<string, any>;
  className?: string;
}

/**
 * Key-value editor (core-blocks PropertiesTable) over the kerberos `krb-role-map` string
 * parameter: rows "AD group SID" -> "auth role" are serialized to "SID=role" lines the
 * backend parses. Row order is preserved (first match wins on the backend), so the table
 * is not sorted alphabetically.
 */
export const KerberosRoleMapTable = observer<Props>(function KerberosRoleMapTable({ parameters, className }) {
  const [state] = useState(() => {
    const rows: IProperty[] = observable([]);
    const values: Record<string, string | null> = observable({});

    const raw = String(parameters[KERBEROS_ROLE_MAP_PARAM] ?? '');
    for (const entry of raw.split(/[\r\n,;]+/)) {
      const e = entry.trim();
      if (!e) {
        continue;
      }
      const eq = e.indexOf('=');
      if (eq <= 0) {
        continue;
      }
      const sid = e.slice(0, eq).trim();
      const role = e.slice(eq + 1).trim();
      rows.push({
        id: uuid(),
        key: sid,
        defaultValue: '',
        keyPlaceholder: 'S-1-5-21-…',
        valuePlaceholder: 'role',
      });
      values[sid] = role;
    }

    function add() {
      rows.unshift({
        id: uuid(),
        key: '',
        defaultValue: '',
        keyPlaceholder: 'S-1-5-21-…',
        valuePlaceholder: 'role',
        new: true,
      });
    }

    function remove(property: IProperty) {
      rows.splice(rows.indexOf(property), 1);
    }

    return { rows, values, add, remove };
  });

  useEffect(
    () =>
      autorun(() => {
        const parts: string[] = [];
        for (const row of state.rows) {
          const key = row.key.trim();
          const value = String(state.values[row.key] ?? '').trim();
          if (key && value) {
            parts.push(`${key}=${value}`);
          }
        }
        const serialized = parts.join('\n');
        if (String(parameters[KERBEROS_ROLE_MAP_PARAM] ?? '') !== serialized) {
          parameters[KERBEROS_ROLE_MAP_PARAM] = serialized;
        }
      }),
    [state, parameters],
  );

  return (
    <PropertiesTable
      className={className}
      properties={state.rows}
      propertiesState={state.values}
      sortByName={false}
      onAdd={state.add}
      onRemove={state.remove}
    />
  );
});
