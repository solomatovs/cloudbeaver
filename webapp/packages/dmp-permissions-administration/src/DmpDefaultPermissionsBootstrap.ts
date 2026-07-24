/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { importLazyComponent } from '@cloudbeaver/core-blocks';
import { Bootstrap, injectable } from '@cloudbeaver/core-di';
import { UsersAdministrationService } from '@cloudbeaver/plugin-authentication-administration';

const DmpDefaultPermissionsPanel = importLazyComponent(() => import('./DmpDefaultPermissionsPanel.js').then(m => m.DmpDefaultPermissionsPanel));

export const DEFAULT_PERMISSIONS_SUB_TAB = 'defaultPermissions';

/**
 * Registers the "Default Permissions" sub-tab within the Users administration section.
 *
 * The tab is added to the tabsContainer in register() and the administrationItem.sub
 * is extended in load() to ensure the upstream service's register() has already set the
 * administrationItem field (order guarantee: all register() before all load()).
 */
@injectable(() => [UsersAdministrationService])
export class DmpDefaultPermissionsBootstrap extends Bootstrap {
  constructor(private readonly usersAdministrationService: UsersAdministrationService) {
    super();
  }

  override register(): void {
    this.usersAdministrationService.tabsContainer.add({
      key: DEFAULT_PERMISSIONS_SUB_TAB,
      name: 'plugin_dmp_permissions_administration_default_permissions_title',
      order: 3,
      panel: () => DmpDefaultPermissionsPanel as any,
    });
  }

  override load(): void {
    // administrationItem is assigned in upstream UsersAdministrationService.register()
    // which runs before our load() — safe to mutate here
    this.usersAdministrationService.administrationItem.sub = [
      ...this.usersAdministrationService.administrationItem.sub,
      { name: DEFAULT_PERMISSIONS_SUB_TAB },
    ];
  }
}
