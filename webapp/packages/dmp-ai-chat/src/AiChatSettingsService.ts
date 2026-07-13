/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { injectable } from '@cloudbeaver/core-di';
import { SettingsProvider, SettingsProviderService } from '@cloudbeaver/core-settings';
import { schema, schemaExtra } from '@cloudbeaver/core-utils';

const defaultSettings = schema.object({
  'plugin.ai-chat.disabled': schemaExtra.stringedBoolean().default(false),
});

export type AiChatSettings = schema.infer<typeof defaultSettings>;

@injectable(() => [SettingsProviderService])
export class AiChatSettingsService {
  readonly settings: SettingsProvider<typeof defaultSettings>;

  get disabled(): boolean {
    return this.settings.getValue('plugin.ai-chat.disabled');
  }

  constructor(private readonly settingsProviderService: SettingsProviderService) {
    this.settings = this.settingsProviderService.createSettings(defaultSettings);
  }
}
