/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { Bootstrap, injectable } from '@cloudbeaver/core-di';
import { AuthenticationService } from '@cloudbeaver/plugin-authentication';

import { AuthConfigurationsNavigationService } from './AuthConfigurationsNavigationService.js';

/**
 * Wires the "configure identity provider" action of the login dialog
 * to the "Identity Providers" administration section (EE parity).
 */
@injectable(() => [AuthenticationService, AuthConfigurationsNavigationService])
export class IdentityProvidersBootstrap extends Bootstrap {
  constructor(
    private readonly authenticationService: AuthenticationService,
    private readonly authConfigurationsNavigationService: AuthConfigurationsNavigationService,
  ) {
    super();
  }

  override register(): void {
    this.authenticationService.setConfigureIdentityProvider(() => this.authConfigurationsNavigationService.navToCreate());
  }
}
