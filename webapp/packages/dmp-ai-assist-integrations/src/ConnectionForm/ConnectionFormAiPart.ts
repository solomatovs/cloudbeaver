/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import type { IExecutionContextProvider } from '@cloudbeaver/core-executor';
import { FormPart, type IFormState } from '@cloudbeaver/core-ui';
import { type ConnectionFormOptionsPart, type IConnectionFormState } from '@cloudbeaver/plugin-connections';

import type { ConnectionInfoAiResource } from '../ConnectionInfoAiResource.js';

export interface IConnectionFormAiState {
  mcpEnabled: boolean;
  metaTransferConfirmed: boolean;
}

const getDefaultState = (): IConnectionFormAiState => ({
  mcpEnabled: false,
  metaTransferConfirmed: false,
});

/**
 * Per-connection AI settings part of the connection form.
 * @see 03-services-resources.md §4 (`ConnectionAiSettingsFormPart`, part-token "Connection Form AI Part")
 */
export class ConnectionFormAiPart extends FormPart<IConnectionFormAiState, IConnectionFormState> {
  constructor(
    formState: IFormState<IConnectionFormState>,
    private readonly connectionInfoAiResource: ConnectionInfoAiResource,
    private readonly optionsPart: ConnectionFormOptionsPart,
  ) {
    super(formState, getDefaultState());
  }

  override isOutdated(): boolean {
    return this.optionsPart.connectionKey ? this.connectionInfoAiResource.isOutdated(this.optionsPart.connectionKey) : false;
  }

  protected override async loader(): Promise<void> {
    const connectionKey = this.optionsPart.connectionKey;

    if (!connectionKey) {
      this.setInitialState(getDefaultState());
      return;
    }

    const settings = await this.connectionInfoAiResource.load(connectionKey);

    this.setInitialState({
      mcpEnabled: settings.mcpEnabled,
      metaTransferConfirmed: settings.metaTransferConfirmed,
    });
  }

  protected override async saveChanges(_data: IFormState<IConnectionFormState>, _contexts: IExecutionContextProvider<IFormState<IConnectionFormState>>): Promise<void> {
    const connectionKey = this.optionsPart.connectionKey;

    if (!connectionKey) {
      return;
    }

    await this.connectionInfoAiResource.save(connectionKey, {
      mcpEnabled: this.state.mcpEnabled,
      metaTransferConfirmed: this.state.metaTransferConfirmed,
    });
  }
}
