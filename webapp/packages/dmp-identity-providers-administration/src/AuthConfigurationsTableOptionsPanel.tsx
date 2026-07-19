/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { observer } from 'mobx-react-lite';

import { TextPlaceholder, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';

import { AuthConfigurationEdit } from './AuthConfigurationEdit.js';
import { AuthConfigurationsTableOptionsPanelService } from './AuthConfigurationsTableOptionsPanelService.js';

export const AuthConfigurationsTableOptionsPanel = observer(function AuthConfigurationsTableOptionsPanel() {
  const translate = useTranslate();
  const service = useService(AuthConfigurationsTableOptionsPanelService);

  if (!service.itemId) {
    return <TextPlaceholder>{translate('ui_not_found')}</TextPlaceholder>;
  }

  return <AuthConfigurationEdit item={service.itemId} onClose={service.close} />;
});
