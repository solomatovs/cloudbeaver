/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { AdministrationScreenService, type IRouteParams } from '@cloudbeaver/core-administration';
import { injectable } from '@cloudbeaver/core-di';

@injectable(() => [AdministrationScreenService])
export class AiAdministrationNavigationService {
  static ROOT_ITEM = 'dmp-ai';

  constructor(private readonly administrationScreenService: AdministrationScreenService) {
    this.navToRoot = this.navToRoot.bind(this);
    this.navigateToSub = this.navigateToSub.bind(this);
  }

  navToRoot(): void {
    this.administrationScreenService.navigateToItem(AiAdministrationNavigationService.ROOT_ITEM);
  }

  navigateToSub(params: IRouteParams): void {
    this.administrationScreenService.navigateToItemSub(AiAdministrationNavigationService.ROOT_ITEM, params.sub, params.param);
  }
}
