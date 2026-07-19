/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { observer } from 'mobx-react-lite';
import { useEffect, useMemo } from 'react';

import {
  AuthConfigurationParametersResource,
  AuthConfigurationsResource,
  AuthProvidersResource,
} from '@cloudbeaver/core-authentication';
import { ColoredContainer, GroupBack, GroupTitle, Loader, Text, useResource, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';

import { AuthConfigurationForm } from './AuthConfigurationForm.js';
import { AuthConfigurationFormState } from './AuthConfigurationFormState.js';

interface Props {
  item: string;
  onClose: () => void;
}

export const AuthConfigurationEdit = observer<Props>(function AuthConfigurationEdit({ item, onClose }) {
  const translate = useTranslate();
  const authConfigurationsResource = useService(AuthConfigurationsResource);
  const authProvidersResource = useService(AuthProvidersResource);
  const authConfigurationParametersResource = useService(AuthConfigurationParametersResource);
  const configuration = useResource(AuthConfigurationEdit, AuthConfigurationsResource, item);

  const formState = useMemo(() => {
    const state = new AuthConfigurationFormState(authConfigurationsResource, authProvidersResource, authConfigurationParametersResource);
    state.setMode('edit');
    return state;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [item, authConfigurationsResource, authProvidersResource, authConfigurationParametersResource]);

  useEffect(() => {
    formState.load(item).catch(() => {});
  }, [formState, item]);

  const displayName = configuration.data?.displayName;

  return (
    <ColoredContainer
      aria-label={translate('plugin_identity_providers_administration_form_edit_label')}
      parent
      vertical
      noWrap
      surface
      gap
      compact
    >
      <GroupTitle header>
        <GroupBack onClick={onClose}>
          <Text truncate>
            {translate('ui_edit')}
            {displayName ? ` "${displayName}"` : ''}
          </Text>
        </GroupBack>
      </GroupTitle>
      <Loader suspense>
        <AuthConfigurationForm state={formState} onCancel={onClose} />
      </Loader>
    </ColoredContainer>
  );
});
