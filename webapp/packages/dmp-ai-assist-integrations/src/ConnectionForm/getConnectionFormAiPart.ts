/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { createDataContext, DATA_CONTEXT_DI_PROVIDER } from '@cloudbeaver/core-data-context';
import type { IFormState } from '@cloudbeaver/core-ui';
import { getConnectionFormOptionsPart, type IConnectionFormState } from '@cloudbeaver/plugin-connections';

import { ConnectionInfoAiResource } from '../ConnectionInfoAiResource.js';
import { ConnectionFormAiPart } from './ConnectionFormAiPart.js';

const DATA_CONTEXT_CONNECTION_FORM_AI_PART = createDataContext<ConnectionFormAiPart>('Connection Form AI Part');

export function getConnectionFormAiPart(formState: IFormState<IConnectionFormState>): ConnectionFormAiPart {
  return formState.getPart(DATA_CONTEXT_CONNECTION_FORM_AI_PART, context => {
    const di = context.get(DATA_CONTEXT_DI_PROVIDER)!;

    return new ConnectionFormAiPart(formState, di.getService(ConnectionInfoAiResource), getConnectionFormOptionsPart(formState));
  });
}
