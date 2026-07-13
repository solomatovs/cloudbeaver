/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { Bootstrap, Dependency, ModuleRegistry, proxy } from '@cloudbeaver/core-di';

import { AiAdministrationNavigationService } from './AiAdministrationNavigationService.js';
import { AiAdministrationService } from './AiAdministrationService.js';
import { AiAdministrationTabsService } from './AiAdministrationTabsService.js';
import { AiFunctionsResource } from './AiFunctionsResource.js';
import { AiSettingsResource } from './AiSettingsResource.js';
import { AiSettingsService } from './AiSettingsService.js';
import { EngineSettingsResource } from './EngineSettingsResource.js';
import { EnginesResource } from './EnginesResource.js';
import { LocaleService } from './LocaleService.js';

export default ModuleRegistry.add({
  name: '@cloudbeaver/dmp-ai-administration',

  configure: serviceCollection => {
    serviceCollection
      .addSingleton(Bootstrap, LocaleService)
      .addSingleton(Bootstrap, proxy(AiAdministrationService))
      .addSingleton(AiAdministrationService)
      .addSingleton(Bootstrap, AiAdministrationTabsService)
      .addSingleton(AiAdministrationNavigationService)
      .addSingleton(AiSettingsService)
      .addSingleton(Dependency, proxy(EnginesResource))
      .addSingleton(EnginesResource)
      .addSingleton(Dependency, proxy(AiSettingsResource))
      .addSingleton(AiSettingsResource)
      .addSingleton(Dependency, proxy(EngineSettingsResource))
      .addSingleton(EngineSettingsResource)
      .addSingleton(Dependency, proxy(AiFunctionsResource))
      .addSingleton(AiFunctionsResource);
  },
});
