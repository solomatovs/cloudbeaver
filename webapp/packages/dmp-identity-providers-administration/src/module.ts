/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { Bootstrap, ModuleRegistry } from '@cloudbeaver/core-di';

import { AuthConfigurationFormService } from './AuthConfigurationFormService.js';
import { AuthConfigurationsAdministrationService } from './AuthConfigurationsAdministrationService.js';
import { AuthConfigurationsNavigationService } from './AuthConfigurationsNavigationService.js';
import { AuthConfigurationsTableOptionsPanelService } from './AuthConfigurationsTableOptionsPanelService.js';
import { IdentityProvidersBootstrap } from './IdentityProvidersBootstrap.js';
import { LocaleService } from './LocaleService.js';

export default ModuleRegistry.add({
  name: '@cloudbeaver/dmp-identity-providers-administration',

  configure: serviceCollection => {
    serviceCollection.addSingleton(Bootstrap, LocaleService);
    serviceCollection.addSingleton(Bootstrap, IdentityProvidersBootstrap);
    serviceCollection.addSingleton(Bootstrap, AuthConfigurationsAdministrationService);
    serviceCollection.addSingleton(AuthConfigurationsNavigationService);
    serviceCollection.addSingleton(AuthConfigurationFormService);
    serviceCollection.addSingleton(AuthConfigurationsTableOptionsPanelService);
  },
});
