/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { injectable } from '@cloudbeaver/core-di';
import { SettingsSource } from '@cloudbeaver/core-settings';
import type { IEditableSettingsSource } from '@cloudbeaver/core-settings';
import { SessionPermissionsResource } from '@cloudbeaver/core-root';

/**
 * Port of EE SessionPermissionsSource (from plugins-DoQPpHL0.beautified.js:35535-35612).
 *
 * Publishes permission.* keys as settings in the HIGHEST_SETTINGS_LAYER,
 * bridging the backend-computed sessionPermissions to CE override resolvers
 * that already exist in DataViewerSettingsService, DataImportSettingsService,
 * SqlEditorSettingsService, and SqlEditorScreenSettingsService.
 */
@injectable(() => [SessionPermissionsResource])
export class DmpSessionPermissionsSource extends SettingsSource implements IEditableSettingsSource {
  private cachedSnapshot: Record<string, boolean>;

  constructor(private sessionPermissionsResource: SessionPermissionsResource) {
    super();
    this.cachedSnapshot = {};
    this.sessionPermissionsResource.onDataUpdate.addHandler(this.refreshConfig.bind(this));
  }

  has(key: any): boolean {
    return String(key).startsWith('permission.') || this.sessionPermissionsResource.has(key);
  }

  getValue(key: any): any {
    return this.sessionPermissionsResource.has(key);
  }

  isOverrideDefaults(): boolean {
    return this.sessionPermissionsResource.data.size > 0;
  }

  isReadOnly(key: any): boolean {
    return true;
  }

  isEdited(key?: any): boolean {
    return false;
  }

  clear(): void {
    // no-op: read-only source, no local edits
  }

  getEditedValue(key: any): any | undefined {
    return this.getValue(key);
  }

  setValue(key: any, value: any): void {
    // no-op: read-only source
  }

  resetValue(key: any): void {
    // no-op: read-only source
  }

  async save(): Promise<void> {
    // no-op: permissions are set server-side
  }

  protected getSnapshot(): Record<string, any> {
    return this.cachedSnapshot;
  }

  private refreshConfig(): void {
    this.update(() => {
      this.cachedSnapshot = Object.fromEntries(
        Array.from(this.sessionPermissionsResource.data.values()).map(k => [k, true as any]),
      );
    });
  }
}
