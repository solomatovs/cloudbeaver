/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { createDataContext, DATA_CONTEXT_DI_PROVIDER } from '@cloudbeaver/core-data-context';
import { GraphQLService } from '@cloudbeaver/core-sdk';
import type { IFormState } from '@cloudbeaver/core-ui';
import type { ITeamFormState } from '@cloudbeaver/plugin-authentication-administration';

import { DmpTeamPermissionsFormPart } from './DmpTeamPermissionsFormPart.js';

const DATA_CONTEXT_DMP_TEAM_PERMISSIONS_PART = createDataContext<DmpTeamPermissionsFormPart>('Dmp Team Permissions Part');

export function getDmpTeamPermissionsFormPart(formState: IFormState<ITeamFormState>): DmpTeamPermissionsFormPart {
  return formState.getPart(DATA_CONTEXT_DMP_TEAM_PERMISSIONS_PART, context => {
    const di = context.get(DATA_CONTEXT_DI_PROVIDER)!;
    return new DmpTeamPermissionsFormPart(formState, di.getService(GraphQLService));
  });
}
