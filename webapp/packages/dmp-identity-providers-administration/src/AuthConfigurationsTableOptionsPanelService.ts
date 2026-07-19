/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { importLazyComponent } from '@cloudbeaver/core-blocks';
import { injectable } from '@cloudbeaver/core-di';
import { BaseOptionsPanelService, OptionsPanelService } from '@cloudbeaver/core-ui';

const AuthConfigurationsTableOptionsPanel = importLazyComponent(() =>
  import('./AuthConfigurationsTableOptionsPanel.js').then(m => m.AuthConfigurationsTableOptionsPanel),
);

const panelGetter = () => AuthConfigurationsTableOptionsPanel;

@injectable(() => [OptionsPanelService])
export class AuthConfigurationsTableOptionsPanelService extends BaseOptionsPanelService<string> {
  constructor(optionsPanelService: OptionsPanelService) {
    super(optionsPanelService, panelGetter);
  }
}
