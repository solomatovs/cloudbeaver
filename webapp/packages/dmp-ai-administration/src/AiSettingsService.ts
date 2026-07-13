/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { action, makeObservable, observable } from 'mobx';

import { injectable } from '@cloudbeaver/core-di';

import { AiSettingsFormState } from './AiSettingsFormState.js';
import { AiSettingsResource } from './AiSettingsResource.js';
import { EngineSettingsResource } from './EngineSettingsResource.js';
import { EnginesResource } from './EnginesResource.js';

/**
 * Owns the lifecycle of the administration AI settings form state.
 * A fresh form state is created when the "ai" administration item is activated
 * and disposed when it is deactivated.
 */
@injectable(() => [AiSettingsResource, EnginesResource, EngineSettingsResource])
export class AiSettingsService {
  formState: AiSettingsFormState | null;

  constructor(
    private readonly aiSettingsResource: AiSettingsResource,
    private readonly enginesResource: EnginesResource,
    private readonly engineSettingsResource: EngineSettingsResource,
  ) {
    this.formState = null;

    makeObservable(this, {
      formState: observable.ref,
      create: action.bound,
      dispose: action.bound,
    });
  }

  create(): AiSettingsFormState {
    this.formState = new AiSettingsFormState(this.aiSettingsResource, this.enginesResource, this.engineSettingsResource);
    return this.formState;
  }

  dispose(): void {
    this.formState = null;
  }
}
