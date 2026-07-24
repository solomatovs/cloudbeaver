/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { Bootstrap, ModuleRegistry } from '@cloudbeaver/core-di';

import { DmpDefaultPermissionsBootstrap } from './DmpDefaultPermissionsBootstrap.js';
import { DmpSessionPermissionsBootstrap } from './DmpSessionPermissionsBootstrap.js';
import { DmpSessionPermissionsSource } from './DmpSessionPermissionsSource.js';
import { DmpTeamGlobalPermissionsBootstrap } from './DmpTeamGlobalPermissionsBootstrap.js';
import { LocaleService } from './LocaleService.js';

export default ModuleRegistry.add({
  name: '@cloudbeaver/dmp-permissions-administration',

  configure: serviceCollection => {
    serviceCollection.addSingleton(DmpSessionPermissionsSource);
    serviceCollection.addSingleton(Bootstrap, DmpSessionPermissionsBootstrap);
    serviceCollection.addSingleton(Bootstrap, DmpDefaultPermissionsBootstrap);
    serviceCollection.addSingleton(Bootstrap, DmpTeamGlobalPermissionsBootstrap);
    serviceCollection.addSingleton(Bootstrap, LocaleService);
  },
});
