/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { observer } from 'mobx-react-lite';
import { useMemo } from 'react';

import {
  AuthConfigurationParametersResource,
  AuthConfigurationsResource,
  AuthProvidersResource,
} from '@cloudbeaver/core-authentication';
import { Container, Group, GroupTitle, Loader, s, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';

import { AuthConfigurationForm } from './AuthConfigurationForm.js';
import { AuthConfigurationFormState } from './AuthConfigurationFormState.js';
import { AuthConfigurationsNavigationService } from './AuthConfigurationsNavigationService.js';
import style from './CreateAuthConfiguration.module.css';

export const CreateAuthConfiguration = observer(function CreateAuthConfiguration() {
  const translate = useTranslate();
  const styles = useS(style);
  const navigationService = useService(AuthConfigurationsNavigationService);
  const authConfigurationsResource = useService(AuthConfigurationsResource);
  const authProvidersResource = useService(AuthProvidersResource);
  const authConfigurationParametersResource = useService(AuthConfigurationParametersResource);

  const formState = useMemo(() => {
    const state = new AuthConfigurationFormState(authConfigurationsResource, authProvidersResource, authConfigurationParametersResource);
    state.setMode('create');
    return state;
  }, [authConfigurationsResource, authProvidersResource, authConfigurationParametersResource]);

  return (
    <Group aria-label={translate('plugin_identity_providers_administration_form_create_label')} className={s(styles, { box: true })} gap vertical noWrap>
      <GroupTitle header keepSize>
        {translate('administration_identity_providers_configuration_add')}
      </GroupTitle>
      <Container overflow vertical>
        <Loader suspense>
          <AuthConfigurationForm state={formState} onCancel={navigationService.navToRoot} onSave={navigationService.navToRoot} />
        </Loader>
      </Container>
    </Group>
  );
});
