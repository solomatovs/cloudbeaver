/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observable } from 'mobx';
import { observer } from 'mobx-react-lite';

import {
  Button,
  CommonDialogBody,
  CommonDialogFooter,
  CommonDialogHeader,
  CommonDialogWrapper,
  Combobox,
  Container,
  FieldCheckbox,
  Group,
  GroupTitle,
  InputField,
  InputFiles,
  Loader,
  Table,
  TableBody,
  TableColumnHeader,
  TableColumnValue,
  TableHeader,
  TableItem,
  useObservableRef,
  useTranslate,
} from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import type { DialogComponent } from '@cloudbeaver/core-dialogs';

import { DmpCsvImportService, type IDmpCsvSettings } from '../DmpCsvImportService.js';

export interface IDmpCsvImportDialogPayload {
  /** Header subtitle: schema name for a new table, table name for an existing one. */
  target: string;
  /** New table (name + column types are editable) or an existing one (format only). */
  newTable: boolean;
}

export interface IDmpCsvImportDialogResult {
  uploadId: string;
  fileName: string;
  settings: IDmpCsvSettings;
  tableName: string;
}

interface IColumnState {
  name: string;
  type: string;
}

interface IDialogState {
  file: File | null;
  analyzing: boolean;
  error: string | null;
  uploadId: string | null;
  settings: IDmpCsvSettings | null;
  tableName: string;
  encoding: string;
  delimiter: string;
  quote: string;
  escape: string;
  header: boolean;
  columns: IColumnState[];
}

// tab/newline are shown escaped in the input fields
function displayControlChars(value: string | null | undefined): string {
  if (value == null) {
    return '';
  }
  return value.replace(/\\/g, '\\\\').replace(/\t/g, '\\t').replace(/\r/g, '\\r').replace(/\n/g, '\\n');
}

function parseControlChars(value: string): string {
  return value.replace(/\\t/g, '\t').replace(/\\r/g, '\r').replace(/\\n/g, '\n').replace(/\\\\/g, '\\');
}

const ENCODINGS = ['utf-8', 'utf-8-sig', 'cp1251', 'latin-1', 'cp866', 'koi8-r', 'cp1252', 'utf-16-le', 'utf-16-be'];

function fileNameToTableName(fileName: string): string {
  return fileName
    .replace(/\.[^.]*$/, '')
    .replace(/[^\p{L}\p{N}]+/gu, '_')
    .replace(/_{2,}/g, '_')
    .replace(/^_|_$/g, '')
    .toLowerCase();
}

export const DmpCsvImportDialog: DialogComponent<IDmpCsvImportDialogPayload, IDmpCsvImportDialogResult> = observer(function DmpCsvImportDialog({
  payload,
  resolveDialog,
  rejectDialog,
}) {
  const translate = useTranslate();
  const service = useService(DmpCsvImportService);

  const state = useObservableRef<IDialogState>(
    () => ({
      file: null,
      analyzing: false,
      error: null,
      uploadId: null,
      settings: null,
      tableName: '',
      encoding: '',
      delimiter: '',
      quote: '',
      escape: '',
      header: true,
      columns: [],
    }),
    {
      file: observable.ref,
      analyzing: observable.ref,
      error: observable.ref,
      uploadId: observable.ref,
      settings: observable.ref,
      tableName: observable.ref,
      encoding: observable.ref,
      delimiter: observable.ref,
      quote: observable.ref,
      escape: observable.ref,
      header: observable.ref,
      columns: observable,
    },
    false,
  );

  async function analyze(file: File) {
    state.file = file;
    state.analyzing = true;
    state.error = null;
    try {
      // existing table: keep the header names as they are in the file
      const result = await service.uploadAndAnalyze(file, payload.newTable ? undefined : { rawHeaders: 'true' });
      state.uploadId = result.uploadId;
      state.settings = result.settings;
      state.tableName = fileNameToTableName(file.name);
      state.encoding = result.settings.file_encoding ?? '';
      state.delimiter = displayControlChars(result.settings.delimiter);
      state.quote = displayControlChars(result.settings.quote);
      state.escape = displayControlChars(result.settings.escape);
      state.header = result.settings.header !== false;
      state.columns = Object.entries(result.settings.columns ?? {}).map(([name, type]) => observable({ name, type: String(type) }));
    } catch (exception: any) {
      state.error = exception?.message ?? String(exception);
    } finally {
      state.analyzing = false;
    }
  }

  function handleFileSelect(value: FileList | null) {
    if (value?.[0]) {
      void analyze(value[0]);
    }
  }

  function submit() {
    if (!state.uploadId || !state.settings) {
      return;
    }
    const settings: IDmpCsvSettings = {
      ...state.settings,
      file_encoding: state.encoding || null,
      delimiter: state.delimiter ? parseControlChars(state.delimiter) : null,
      quote: state.quote ? parseControlChars(state.quote) : null,
      escape: state.escape ? parseControlChars(state.escape) : null,
      header: state.header,
      columns: Object.fromEntries(state.columns.filter(column => column.name).map(column => [column.name, column.type])),
    };
    resolveDialog({
      uploadId: state.uploadId,
      fileName: state.file?.name ?? '',
      settings,
      tableName: state.tableName,
    });
  }

  const analyzed = state.uploadId !== null && state.settings !== null;

  function cancel() {
    if (state.uploadId) {
      service.abort(state.uploadId);
    }
    rejectDialog();
  }

  return (
    <CommonDialogWrapper size="large" fixedSize>
      <CommonDialogHeader
        title={translate('dmp_data_import_title')}
        subTitle={state.file ? `${payload.target} • ${state.file.name}` : payload.target}
        icon="/icons/data-import.svg"
        onReject={cancel}
      />
      <CommonDialogBody>
        {!analyzed ? (
          <Container vertical gap>
            <Group gap>
              <Container>{translate('dmp_data_import_select_file')}</Container>
              <InputFiles accept=".csv,.tsv,.txt" hideTags keepSize onChange={handleFileSelect} />
              {state.analyzing && <Loader message="dmp_data_import_analyzing" inline />}
              {state.error && (
                <Container className="theme-text-error">
                  {translate('dmp_data_import_analyze_failed')}: {state.error}
                </Container>
              )}
            </Group>
          </Container>
        ) : (
          <Container vertical gap>
            <Group gap>
              <GroupTitle>{translate('dmp_data_import_format_group')}</GroupTitle>
              {payload.newTable && (
                <InputField type="text" name="tableName" state={state}>
                  {translate('dmp_data_import_table_name')}
                </InputField>
              )}
              <Container gap dense>
                <Combobox
                  name="encoding"
                  state={state}
                  items={ENCODINGS}
                  small
                >
                  {translate('dmp_data_import_encoding')}
                </Combobox>
                <InputField type="text" name="delimiter" state={state} small>
                  {translate('dmp_data_import_delimiter')}
                </InputField>
                <InputField type="text" name="quote" state={state} small>
                  {translate('dmp_data_import_quote')}
                </InputField>
                <InputField type="text" name="escape" state={state} small>
                  {translate('dmp_data_import_escape')}
                </InputField>
              </Container>
              <FieldCheckbox id="dmp-csv-import-header" name="header" state={state}>
                {translate('dmp_data_import_has_header')}
              </FieldCheckbox>
            </Group>
            {payload.newTable && (
              <Group box>
                <Table>
                <TableHeader fixed>
                  <TableColumnHeader heightBig>{translate('dmp_data_import_column_name')}</TableColumnHeader>
                  <TableColumnHeader heightBig>{translate('dmp_data_import_column_type')}</TableColumnHeader>
                </TableHeader>
                <TableBody>
                  {state.columns.map((column, index) => (
                    <TableItem key={index} item={index}>
                      <TableColumnValue>
                        <InputField type="text" name="name" state={column} />
                      </TableColumnValue>
                      <TableColumnValue>
                        <InputField type="text" name="type" state={column} />
                      </TableColumnValue>
                    </TableItem>
                  ))}
                </TableBody>
                </Table>
              </Group>
            )}
          </Container>
        )}
      </CommonDialogBody>
      <CommonDialogFooter>
        <Button type="button" variant="secondary" onClick={cancel}>
          {translate('ui_processing_cancel')}
        </Button>
        {analyzed && (
          <Button type="button" variant="primary" disabled={payload.newTable && !state.tableName} onClick={submit}>
            {translate('dmp_data_import_import')}
          </Button>
        )}
      </CommonDialogFooter>
    </CommonDialogWrapper>
  );
});
