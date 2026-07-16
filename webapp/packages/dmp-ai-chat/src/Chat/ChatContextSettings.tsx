/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useContext, useEffect, useState } from 'react';

import { ActionIconButton, Radio, RadioGroup, s, useResource, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { ConnectionInfoResource, ContainerResource, createConnectionParam } from '@cloudbeaver/core-connections';
import { useService } from '@cloudbeaver/core-di';
import { NotificationService } from '@cloudbeaver/core-events';
import { AiDatabaseScope } from '@cloudbeaver/core-sdk';
import { Popover } from '@dbeaver/ui-kit';

import { AiChatConversationScopeResource } from '../AiChatConversationScopeResource.js';
import { AiChatConversationsService } from '../AiChatConversationsService.js';
import { ChatContext } from './ChatContext.js';
import style from './ChatContextSettings.module.css';

/**
 * "Configure AI context" popup (GAP-04), structured after the EE reference
 * (`docs/dmp-ai/ee-parity/screenshots/ee-04-ai-context-scope.png`):
 * the button is shown in the panel header only when a connection is selected and
 * opens a popup with the conversation scope radio group: Connection /
 * Current database (<name>) / Current schema (<name>) / Custom.
 *
 * The scope is read through AiChatConversationScopeResource
 * (`dmpGetChatConversationScope.gql`) and written through the same resource
 * (`dmpUpdateChatConversation`). Current database/schema names come from the
 * selected connection context with a fallback to the connection default
 * catalog/schema (`navGetStructContainers`).
 */
export const ChatContextSettings = observer(function ChatContextSettings() {
  const translate = useTranslate();
  const styles = useS(style);
  const context = useContext(ChatContext);
  const notificationService = useService(NotificationService);
  const aiChatConversationsService = useService(AiChatConversationsService);
  const [pendingScope, setPendingScope] = useState<AiDatabaseScope | null>(null);

  const connectionKey = context.connectionKey;
  const conversationId = aiChatConversationsService.currentConversationId;

  const connection = useResource(
    ChatContextSettings,
    ConnectionInfoResource,
    connectionKey ? createConnectionParam(connectionKey.projectId, connectionKey.connectionId) : null,
  );
  const containers = useResource(
    ChatContextSettings,
    ContainerResource,
    connectionKey && connection.tryGetData?.connected
      ? { projectId: connectionKey.projectId, connectionId: connectionKey.connectionId, catalogId: context.catalog }
      : null,
  );
  const scopeData = useResource(ChatContextSettings, AiChatConversationScopeResource, conversationId);

  // EE parity: selecting a connection for the chat shows its current database/schema name in the
  // scope labels, but those come from navGetStructContainers, which needs an active execution
  // context. Initiate the connection when it is loaded but not yet connected so the names resolve;
  // failures (e.g. the connection needs credentials) leave the generic labels — same as before.
  const connectionData = connection.tryGetData;
  useEffect(() => {
    if (connectionKey && connectionData && !connectionData.connected) {
      connection.resource.init({ projectId: connectionKey.projectId, connectionId: connectionKey.connectionId }).catch(() => {});
    }
  }, [connectionKey?.projectId, connectionKey?.connectionId, connectionData?.connected]);

  if (!connectionKey) {
    return null;
  }

  const containersData = containers.tryGetData;
  const catalogName = context.catalog ?? containersData?.defaultCatalog;
  const schemaName = context.schema ?? containersData?.defaultSchema;

  // mirrors the server-side default resolution (AIUtils.updateScopeSettingsIfNeeded):
  // CURRENT_DATABASE when the connection has a default catalog or supports catalog change,
  // CURRENT_DATASOURCE otherwise
  const defaultScope =
    !containersData || containersData.defaultCatalog || containersData.supportsCatalogChange
      ? AiDatabaseScope.CurrentDatabase
      : AiDatabaseScope.CurrentDatasource;
  const scope = pendingScope ?? scopeData.tryGetData?.scope ?? defaultScope;

  const databaseLabel = catalogName
    ? `${translate('plugin_ai_chat_scope_database')} (${catalogName})`
    : translate('plugin_ai_chat_scope_database');
  const schemaLabel = schemaName ? `${translate('plugin_ai_chat_scope_schema')} (${schemaName})` : translate('plugin_ai_chat_scope_schema');

  async function changeScope(scope: AiDatabaseScope): Promise<void> {
    try {
      let id = conversationId;

      if (!id) {
        const conversation = await aiChatConversationsService.createConversation(connectionKey);
        id = conversation.id;
      }

      const customObjectIds = scope === AiDatabaseScope.Custom ? (scopeData.tryGetData?.customObjectIds ?? []) : undefined;
      await scopeData.resource.updateScope(id, scope, customObjectIds);
    } catch (exception: any) {
      notificationService.logException(exception, 'plugin_ai_chat_scope_change_fail');
    }
  }

  function handleScopeChange(value: AiDatabaseScope) {
    setPendingScope(value);
    changeScope(value).finally(() => setPendingScope(null));
  }

  return (
    <Popover placement="bottom-end">
      <Popover.PopoverDisclosure
        render={
          <ActionIconButton
            name="database"
            viewBox="0 0 32 32"
            title={translate('plugin_ai_chat_context_configure')}
            aria-label={translate('plugin_ai_chat_context_configure')}
          />
        }
      />
      <Popover.PopoverContent className={s(styles, { content: true })} gutter={4} hideOnInteractOutside>
        <Popover.PopoverHeading className={s(styles, { heading: true })}>{translate('plugin_ai_chat_context_configure')}</Popover.PopoverHeading>
        <RadioGroup<AiDatabaseScope>
          name="dmp-ai-chat-context-scope"
          aria-label={translate('plugin_ai_chat_context_configure')}
          value={scope}
          vertical
          onChange={handleScopeChange}
        >
          <Radio value={AiDatabaseScope.CurrentDatasource}>{translate('plugin_ai_chat_scope_connection')}</Radio>
          <Radio value={AiDatabaseScope.CurrentDatabase}>{databaseLabel}</Radio>
          <Radio value={AiDatabaseScope.CurrentSchema}>{schemaLabel}</Radio>
          <Radio value={AiDatabaseScope.Custom}>{translate('plugin_ai_chat_scope_custom')}</Radio>
        </RadioGroup>
      </Popover.PopoverContent>
    </Popover>
  );
});
