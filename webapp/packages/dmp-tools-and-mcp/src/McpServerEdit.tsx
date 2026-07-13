/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useState } from 'react';

import {
  Button,
  ColoredContainer,
  Container,
  Group,
  GroupBack,
  GroupTitle,
  InputField,
  Switch,
  Text,
  Textarea,
  TextPlaceholder,
  useTranslate,
} from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { NotificationService } from '@cloudbeaver/core-events';
import { type AiToolboxSettingsInput, type AiToolSettingsInput } from '@cloudbeaver/core-sdk';
import { Tab, TabList, TabPanel, TabsState, TabTitle } from '@cloudbeaver/core-ui';

import { McpServersResource } from './McpServersResource.js';

interface Props {
  serverId: string | null;
  onClose: () => void;
}

enum ServerFormTab {
  Options = 'options',
  Headers = 'headers',
  Tools = 'tools',
}

interface IToolState {
  id: string;
  name: string;
  description?: string;
  enabled: boolean;
}

function stringifyHeaders(configuration: any): string {
  const headers = configuration?.headers;
  if (!headers) {
    return '{}';
  }
  try {
    return JSON.stringify(headers, null, 2);
  } catch {
    return '{}';
  }
}

export const McpServerEdit = observer<Props>(function McpServerEdit({ serverId, onClose }) {
  const translate = useTranslate();
  const notificationService = useService(NotificationService);
  const mcpServersResource = useService(McpServersResource);

  const isCreate = serverId === null;
  const server = serverId !== null ? mcpServersResource.getServer(serverId) : undefined;
  const internal = server?.internal ?? false;

  const [id, setId] = useState<string>(server?.id ?? '');
  const [url, setUrl] = useState<string>((server?.configuration as any)?.url ?? '');
  const [enabled, setEnabled] = useState<boolean>(server?.enabled ?? true);
  const [headersText, setHeadersText] = useState<string>(stringifyHeaders(server?.configuration));
  const [tools, setTools] = useState<IToolState[]>(
    (server?.tools ?? []).map(tool => ({ id: tool.id, name: tool.name, description: tool.description ?? undefined, enabled: tool.enabled })),
  );
  const [selectedTab, setSelectedTab] = useState<string>(ServerFormTab.Options);

  function setToolEnabled(toolId: string, value: boolean) {
    setTools(current => current.map(tool => (tool.id === toolId ? { ...tool, enabled: value } : tool)));
  }

  async function handleSave() {
    if (isCreate) {
      if (!id.trim()) {
        notificationService.logError({ title: translate('plugin_tools_and_mcp_form_options_id_validation') });
        return;
      }
      if (mcpServersResource.isNameUsed(id.trim())) {
        notificationService.logError({ title: translate('plugin_tools_and_mcp_form_name_exists') });
        return;
      }
    }

    if (!internal && !url.trim()) {
      notificationService.logError({ title: translate('plugin_tools_and_mcp_form_url_required') });
      return;
    }

    let headers: { [key: string]: any } = {};
    if (!internal) {
      try {
        headers = headersText.trim() ? JSON.parse(headersText) : {};
      } catch {
        notificationService.logError({ title: translate('plugin_tools_and_mcp_form_json_invalid_message') });
        return;
      }
    }

    const toolsInput: AiToolSettingsInput[] = tools.map(tool => ({ id: tool.id, enabled: tool.enabled }));

    const config: AiToolboxSettingsInput = {
      id: (isCreate ? id.trim() : server?.id) ?? id.trim(),
      enabled,
      configuration: internal ? undefined : { url: url.trim(), headers },
      tools: isCreate ? undefined : toolsInput,
    };

    try {
      if (isCreate) {
        await mcpServersResource.create(config);
        notificationService.logSuccess({ title: translate('plugin_tools_and_mcp_form_created') });
      } else {
        await mcpServersResource.update(config);
        notificationService.logSuccess({ title: translate('plugin_tools_and_mcp_form_updated') });
      }
      onClose();
    } catch (exception: any) {
      notificationService.logException(exception, 'plugin_tools_and_mcp_form_error_save_fail');
    }
  }

  const title = isCreate
    ? translate('plugin_tools_and_mcp_server_create')
    : `${translate('ui_edit')} "${server?.name || server?.id || ''}"`;

  return (
    <ColoredContainer aria-label={title} vertical parent noWrap surface gap compact>
      <GroupTitle header keepSize>
        <GroupBack onClick={onClose}>
          <Text truncate>{title}</Text>
        </GroupBack>
      </GroupTitle>

      <Group medium gap overflow keepSize>
        <TabsState selectedId={selectedTab} onChange={data => setSelectedTab(String(data.tabId))}>
            <TabList underline>
              <Tab tabId={ServerFormTab.Options}>
                <TabTitle>{translate('plugin_tools_and_mcp_form_tab_options')}</TabTitle>
              </Tab>
              {!internal && (
                <Tab tabId={ServerFormTab.Headers}>
                  <TabTitle>{translate('plugin_tools_and_mcp_form_tab_headers')}</TabTitle>
                </Tab>
              )}
              {!isCreate && (
                <Tab tabId={ServerFormTab.Tools}>
                  <TabTitle>{translate('ui_tools')}</TabTitle>
                </Tab>
              )}
            </TabList>

            <TabPanel tabId={ServerFormTab.Options} contents>
              <Container vertical gap>
                <InputField name="id" value={id} readOnly={!isCreate} onChange={value => setId(value)}>
                  {translate('plugin_tools_and_mcp_form_options_id')}
                </InputField>
                {!internal && (
                  <InputField name="url" value={url} onChange={value => setUrl(value)}>
                    {translate('plugin_tools_and_mcp_form_options_configuration_url')}
                  </InputField>
                )}
                <Switch checked={enabled} disabled={internal} mod={['primary']} onChange={value => setEnabled(value)}>
                  {translate('plugin_tools_and_mcp_form_options_enabled')}
                </Switch>
                {!isCreate && (
                  <>
                    <GroupTitle>{translate('plugin_tools_and_mcp_form_options_group_status')}</GroupTitle>
                    <InputField name="status" value={server?.status ?? ''} readOnly>
                      {translate('plugin_tools_and_mcp_column_status')}
                    </InputField>
                    {server?.statusMessage ? (
                      <InputField name="statusMessage" value={server.statusMessage} readOnly>
                        {translate('plugin_tools_and_mcp_form_options_status_message')}
                      </InputField>
                    ) : null}
                  </>
                )}
              </Container>
            </TabPanel>

            {!internal && (
              <TabPanel tabId={ServerFormTab.Headers} contents>
                <Container vertical gap>
                  <Textarea name="headers" value={headersText} onChange={value => setHeadersText(value)}>
                    {translate('plugin_tools_and_mcp_form_tab_headers')}
                  </Textarea>
                </Container>
              </TabPanel>
            )}

            {!isCreate && (
              <TabPanel tabId={ServerFormTab.Tools} contents>
                <Container vertical gap>
                  {tools.length === 0 ? (
                    <TextPlaceholder>{translate('plugin_tools_and_mcp_tools_empty')}</TextPlaceholder>
                  ) : (
                    tools.map(tool => (
                      <Switch
                        key={tool.id}
                        checked={tool.enabled}
                        description={tool.description}
                        mod={['primary']}
                        onChange={value => setToolEnabled(tool.id, value)}
                      >
                        {tool.name || tool.id}
                      </Switch>
                    ))
                  )}
                </Container>
              </TabPanel>
            )}
          </TabsState>

        <Container gap keepSize noWrap>
          <Button variant="primary" onClick={handleSave}>
            {translate('ui_processing_save')}
          </Button>
          <Button variant="secondary" onClick={onClose}>
            {translate('ui_processing_cancel')}
          </Button>
        </Container>
      </Group>
    </ColoredContainer>
  );
});
