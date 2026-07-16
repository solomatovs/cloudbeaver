/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useContext } from 'react';

import { Combobox, ConnectionImageWithMask, getComputed, Icon, s, useResource, useS, useTranslate } from '@cloudbeaver/core-blocks';
import {
  type Connection,
  ConnectionInfoActiveProjectKey,
  ConnectionInfoResource,
  ConnectionsManagerService,
  createConnectionParam,
  DBDriverResource,
  serializeConnectionParam,
} from '@cloudbeaver/core-connections';
import { useService } from '@cloudbeaver/core-di';
import { CachedMapAllKey } from '@cloudbeaver/core-resource';

import { AiChatContextService } from '../AiChatContextService.js';
import style from './ChatConnectionSelector.module.css';
import { ChatContext } from './ChatContext.js';

const NO_CONNECTION_KEY = 'no-connection';

interface IConnectionSelectorItem {
  key: string;
  name: string;
  connection?: Connection;
}

/**
 * Connection selector of the AI chat panel header (GAP-01).
 * Lists "No connection" + user connections of active projects with the driver icon
 * and connected-state mark. Selection is written to AiChatContextService, which drives
 * conversations filtering and the dataSourceId of newly created conversations.
 */
export const ChatConnectionSelector = observer(function ChatConnectionSelector() {
  const translate = useTranslate();
  const styles = useS(style);
  const context = useContext(ChatContext);
  const aiChatContextService = useService(AiChatContextService);
  const connectionsManagerService = useService(ConnectionsManagerService);

  const connections = useResource(ChatConnectionSelector, ConnectionInfoResource, ConnectionInfoActiveProjectKey);
  const drivers = useResource(ChatConnectionSelector, DBDriverResource, CachedMapAllKey);

  const items = getComputed<IConnectionSelectorItem[]>(() => [
    { key: NO_CONNECTION_KEY, name: translate('plugin_ai_chat_connection_no_connection') },
    ...connectionsManagerService.projectConnections.map(connection => ({
      key: serializeConnectionParam(createConnectionParam(connection)),
      name: connection.name,
      connection,
    })),
  ]);

  const currentKey = context.connectionKey
    ? serializeConnectionParam({ projectId: context.connectionKey.projectId, connectionId: context.connectionKey.connectionId })
    : NO_CONNECTION_KEY;

  function iconSelector(item: IConnectionSelectorItem): React.ReactElement {
    if (!item.connection) {
      return (
        <div className={s(styles, { icon: true })}>
          <Icon className={s(styles, { databaseIcon: true })} name="database" viewBox="0 0 32 32" />
        </div>
      );
    }

    const driverIcon = drivers.resource.get(item.connection.driverId)?.icon;

    return (
      <div className={s(styles, { icon: true })}>
        <ConnectionImageWithMask
          icon={driverIcon}
          connected={item.connection.connected}
          maskId={`ai-chat-connection-${item.connection.projectId}-${item.connection.id}`}
          size={16}
          paddingSize={0}
        />
      </div>
    );
  }

  function handleSelect(key: string) {
    const item = items.find(item => item.key === key);

    if (!item?.connection) {
      aiChatContextService.setContext(null);
      return;
    }

    aiChatContextService.setContext({
      connectionKey: {
        projectId: item.connection.projectId,
        connectionId: item.connection.id,
      },
    });
  }

  return (
    <Combobox<string, IConnectionSelectorItem>
      className={s(styles, { selector: true })}
      items={items}
      value={currentKey}
      keySelector={item => item.key}
      valueSelector={item => item.name}
      iconSelector={iconSelector}
      loading={connections.isLoading() || drivers.isLoading()}
      title={translate('plugin_ai_chat_connection_selector')}
      aria-label={translate('plugin_ai_chat_connection_selector')}
      disabled={context.disabled}
      onSelect={handleSelect}
    />
  );
});
