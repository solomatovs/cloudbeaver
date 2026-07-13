/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { importLazyComponent } from '@cloudbeaver/core-blocks';
import { Bootstrap, injectable } from '@cloudbeaver/core-di';

import { AiAdministrationService, EAiAdministrationSubTab } from './AiAdministrationService.js';

const AIAdministrationMainTabPanel = importLazyComponent(() => import('./AIAdministrationMainTabPanel.js').then(m => m.AIAdministrationMainTabPanel));

/**
 * Registers the default "settings" sub-tab of the AI administration item.
 */
@injectable(() => [AiAdministrationService])
export class AiAdministrationTabsService extends Bootstrap {
  constructor(private readonly aiAdministrationService: AiAdministrationService) {
    super();
  }

  override register(): void {
    this.aiAdministrationService.addSubItem({
      key: EAiAdministrationSubTab.Settings,
      name: 'ui_settings',
      order: 1,
      panel: () => AIAdministrationMainTabPanel,
    });
  }
}
