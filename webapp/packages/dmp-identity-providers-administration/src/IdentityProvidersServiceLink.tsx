/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { observer } from 'mobx-react-lite';

import type { ServiceDescriptionComponent } from '@cloudbeaver/core-authentication';
import { Link, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';

import { AuthConfigurationsNavigationService } from './AuthConfigurationsNavigationService.js';

export const IdentityProvidersServiceLink: ServiceDescriptionComponent = observer(function IdentityProvidersServiceLink({ configurationWizard }) {
  const translate = useTranslate();
  const navigationService = useService(AuthConfigurationsNavigationService);

  if (configurationWizard) {
    return null;
  }

  return <Link onClick={() => navigationService.navToRoot()}>{translate('administration_identity_providers_service_link')}</Link>;
});
