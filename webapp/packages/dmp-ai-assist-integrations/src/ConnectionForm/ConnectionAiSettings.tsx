/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { Container, Form, Group, GroupTitle, Switch, useAutoLoad, useTranslate } from '@cloudbeaver/core-blocks';
import type { TabContainerPanelComponent } from '@cloudbeaver/core-ui';
import type { IConnectionFormProps } from '@cloudbeaver/plugin-connections';

import { getConnectionFormAiPart } from './getConnectionFormAiPart.js';

export const ConnectionAiSettings: TabContainerPanelComponent<IConnectionFormProps> = observer(function ConnectionAiSettings(props) {
  const translate = useTranslate();
  const aiPart = getConnectionFormAiPart(props.formState);
  const disabled = props.formState.isDisabled || props.formState.isReadOnly;

  useAutoLoad(ConnectionAiSettings, aiPart);

  return (
    <Form>
      <Container>
        <Group gap form large vertical>
          <GroupTitle>{translate('plugin_ai_assist_integrations_settings_title')}</GroupTitle>
          <Switch id="ai-mcp-enabled-switch" name="mcpEnabled" state={aiPart.state} mod={['primary']} disabled={disabled}>
            {translate('plugin_ai_assist_integrations_settings_mcp_enabled')}
          </Switch>
          <Switch id="ai-meta-transfer-switch" name="metaTransferConfirmed" state={aiPart.state} mod={['primary']} disabled={disabled}>
            {translate('plugin_ai_assist_integrations_settings_meta_transfer_confirmed')}
          </Switch>
        </Group>
      </Container>
    </Form>
  );
});
