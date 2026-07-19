/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { importLazyComponent } from '@cloudbeaver/core-blocks';
import { injectable } from '@cloudbeaver/core-di';
import type { AdminAuthProviderConfiguration } from '@cloudbeaver/core-sdk';
import { TabsContainer } from '@cloudbeaver/core-ui';

import type { AuthConfigurationFormState } from './AuthConfigurationFormState.js';

const AuthConfigurationFormOptions = importLazyComponent(() => import('./AuthConfigurationFormOptions.js').then(m => m.AuthConfigurationFormOptions));

export interface IAuthConfigurationFormProps {
  state: AuthConfigurationFormState;
  onCancel?: () => void;
  onSave?: (configuration: AdminAuthProviderConfiguration) => void;
}

/**
 * Holds the tabs ("parts") of the identity provider configuration form.
 * Additional parts can be registered by other plugins via `parts.add(...)`.
 */
@injectable()
export class AuthConfigurationFormService {
  readonly parts: TabsContainer<IAuthConfigurationFormProps>;

  constructor() {
    this.parts = new TabsContainer('Auth Configuration Form');

    this.parts.add({
      key: 'options',
      name: 'ui_options',
      order: 1,
      panel: () => AuthConfigurationFormOptions,
    });
  }
}
