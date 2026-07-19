/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { AdministrationScreenService } from '@cloudbeaver/core-administration';
import { injectable } from '@cloudbeaver/core-di';

@injectable(() => [AdministrationScreenService])
export class AuthConfigurationsNavigationService {
  static readonly ROOT_ITEM = 'auth-configurations';
  static readonly CREATE_SUB = 'create';

  constructor(private readonly administrationScreenService: AdministrationScreenService) {
    this.navToRoot = this.navToRoot.bind(this);
    this.navToCreate = this.navToCreate.bind(this);
  }

  navToRoot(): void {
    this.administrationScreenService.navigateToItem(AuthConfigurationsNavigationService.ROOT_ITEM);
  }

  navToCreate(): void {
    this.administrationScreenService.navigateToItemSub(AuthConfigurationsNavigationService.ROOT_ITEM, AuthConfigurationsNavigationService.CREATE_SUB);
  }
}
