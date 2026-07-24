/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { Bootstrap, injectable } from '@cloudbeaver/core-di';
import { HIGHEST_SETTINGS_LAYER } from '@cloudbeaver/core-root';
import { UserSettingsResolverService } from '@cloudbeaver/core-settings';

import { DmpSessionPermissionsSource } from './DmpSessionPermissionsSource.js';

/**
 * Registers DmpSessionPermissionsSource as the highest-priority settings layer,
 * bridging backend-computed sessionPermissions to CE override resolvers.
 */
@injectable(() => [UserSettingsResolverService, DmpSessionPermissionsSource])
export class DmpSessionPermissionsBootstrap extends Bootstrap {
  constructor(
    private readonly userSettingsResolverService: UserSettingsResolverService,
    private readonly source: DmpSessionPermissionsSource,
  ) {
    super();
  }

  override register(): void {
    this.userSettingsResolverService.addResolver(HIGHEST_SETTINGS_LAYER, this.source);
  }
}
