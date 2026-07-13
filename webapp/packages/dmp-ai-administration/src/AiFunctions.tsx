/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { Cell, Container, Group, GroupTitle, IconOrImage, Switch, TextPlaceholder, useResource, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';

import { AiFunctionsResource } from './AiFunctionsResource.js';

/**
 * Global AI functions/MCP toggle and the list of available functions.
 */
export const AiFunctions = observer(function AiFunctions() {
  const translate = useTranslate();
  const functionsResource = useService(AiFunctionsResource);
  const functions = useResource(AiFunctions, functionsResource, undefined);

  return (
    <Group box medium overflow gap>
      <GroupTitle>{translate('plugin_ai_administration_functions_title')}</GroupTitle>
      <Switch
        id="ai-functions-enabled"
        checked={functionsResource.functionsEnabled}
        description={translate('plugin_ai_administration_functions_enable_description')}
        onChange={checked => functionsResource.setFunctionsEnabled(checked)}
      >
        {translate('plugin_ai_administration_functions_enable')}
      </Switch>
      {functions.data.length === 0 ? (
        <TextPlaceholder>{translate('plugin_ai_administration_functions_empty')}</TextPlaceholder>
      ) : (
        <Container vertical dense>
          {functions.data.map(fn => (
            <Cell key={fn.id} ripple={false} before={fn.icon ? <IconOrImage icon={fn.icon} /> : undefined} description={fn.description}>
              {fn.name}
            </Cell>
          ))}
        </Container>
      )}
    </Group>
  );
});
