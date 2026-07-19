/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { observer } from 'mobx-react-lite';

import { AuthProvidersResource } from '@cloudbeaver/core-authentication';
import { Button, Container, Form, s, StatusMessage, useForm, useResource, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { ENotificationType, NotificationService } from '@cloudbeaver/core-events';
import { CachedMapAllKey } from '@cloudbeaver/core-resource';
import type { AdminAuthProviderConfiguration } from '@cloudbeaver/core-sdk';
import { TabList, TabPanelList, TabsState } from '@cloudbeaver/core-ui';

import { AuthConfigurationFormService } from './AuthConfigurationFormService.js';
import type { AuthConfigurationFormState } from './AuthConfigurationFormState.js';
import style from './AuthConfigurationForm.module.css';

interface Props {
  state: AuthConfigurationFormState;
  onCancel?: () => void;
  onSave?: (configuration: AdminAuthProviderConfiguration) => void;
  className?: string;
}

export const AuthConfigurationForm = observer<Props>(function AuthConfigurationForm({ state, onCancel, onSave }) {
  const translate = useTranslate();
  const styles = useS(style);
  const notificationService = useService(NotificationService);
  const authConfigurationFormService = useService(AuthConfigurationFormService);
  const authProvidersLoader = useResource(AuthConfigurationForm, AuthProvidersResource, CachedMapAllKey);

  const editing = state.mode === 'edit';
  const hasConfigurableProviders = authProvidersLoader.resource.enabledConfigurableAuthProviders.length > 0;

  const form = useForm({
    onSubmit: async function onSubmit() {
      try {
        const configuration = await state.save();

        notificationService.logSuccess({
          title: translate(
            editing ? 'plugin_identity_providers_administration_form_updated' : 'plugin_identity_providers_administration_form_created',
          ),
          message: configuration?.displayName,
        });

        if (configuration) {
          onSave?.(configuration);
        }
      } catch (exception: any) {
        notificationService.logException(exception, 'plugin_identity_providers_administration_form_error_save_fail');
      }
    },
  });

  const infoMessage =
    !editing && hasConfigurableProviders ? translate('plugin_identity_providers_administration_form_more_providers_message') : undefined;

  return (
    <Form context={form} disabled={state.isDisabled} contents>
      <TabsState container={authConfigurationFormService.parts} selectedId="options" state={state} lazy>
        <Container noWrap vertical>
          <Container className={s(styles, { topBar: true })} gap keepSize noWrap>
            <Container fill>
              <StatusMessage
                className={s(styles, { statusMessage: true })}
                exception={state.exception}
                message={infoMessage}
                type={ENotificationType.Info}
              />
              <TabList disabled={false} underline big />
            </Container>
            <Container keepSize noWrap center gap compact>
              {onCancel && (
                <Button type="button" disabled={state.isDisabled} variant="secondary" onClick={onCancel}>
                  {translate('ui_processing_cancel')}
                </Button>
              )}
              <Button type="button" disabled={state.isDisabled} loader onClick={() => form.submit()}>
                {translate(editing ? 'ui_processing_save' : 'ui_processing_create')}
              </Button>
            </Container>
          </Container>
          <Container vertical>
            <TabPanelList />
          </Container>
        </Container>
      </TabsState>
    </Form>
  );
});
