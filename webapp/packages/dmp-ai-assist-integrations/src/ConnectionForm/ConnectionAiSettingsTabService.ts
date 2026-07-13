/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import React from 'react';

import { Bootstrap, injectable } from '@cloudbeaver/core-di';
import { ConnectionFormService } from '@cloudbeaver/plugin-connections';

const ConnectionAiSettings = React.lazy(async () => {
  const { ConnectionAiSettings } = await import('./ConnectionAiSettings.js');
  return { default: ConnectionAiSettings };
});

@injectable(() => [ConnectionFormService])
export class ConnectionAiSettingsTabService extends Bootstrap {
  constructor(private readonly connectionFormService: ConnectionFormService) {
    super();
  }

  override register(): void {
    this.connectionFormService.parts.add({
      key: 'ai',
      name: 'plugin_ai_assist_integrations_settings_title',
      order: 6,
      panel: () => ConnectionAiSettings,
    });
  }
}
