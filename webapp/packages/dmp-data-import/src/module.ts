/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { Bootstrap, ModuleRegistry } from '@cloudbeaver/core-di';

import { DmpCsvImportBootstrap } from './DmpCsvImportBootstrap.js';
import { DmpCsvImportService } from './DmpCsvImportService.js';
import { LocaleService } from './LocaleService.js';

export default ModuleRegistry.add({
  name: '@cloudbeaver/dmp-data-import',

  configure: serviceCollection => {
    serviceCollection.addSingleton(DmpCsvImportService);
    serviceCollection.addSingleton(Bootstrap, DmpCsvImportBootstrap);
    serviceCollection.addSingleton(Bootstrap, LocaleService);
  },
});
