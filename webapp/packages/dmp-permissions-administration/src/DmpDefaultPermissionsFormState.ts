/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { computed, makeObservable, observable, runInAction } from 'mobx';

import { GraphQLService } from '@cloudbeaver/core-sdk';

export interface IPermissionItem {
  id: string;
  displayName: string;
  description: string;
  category: string;
  /** enabledByDefault from the registry — the value "Restore defaults" reverts to */
  defaultValue: boolean;
}

export interface IPermissionsGroup {
  id: string;
  displayName: string;
  permissions: IPermissionItem[];
}

/**
 * Form state for the Default Permissions administration panel.
 *
 * Holds the editable state (maps permissionId -> enabled), tracks dirty state
 * against the original server snapshot, and provides save/restore via GraphQL.
 * The `state` object is a plain Record<string, boolean> used directly by FieldCheckbox.
 */
export class DmpDefaultPermissionsFormState {
  state: Record<string, boolean | undefined>;
  private originalState: Record<string, boolean | undefined>;

  loading: boolean;
  saving: boolean;
  exception: Error | null;

  groups: IPermissionsGroup[];

  get isEdited(): boolean {
    const keys = Object.keys(this.state);
    if (keys.length === 0) {
      return false;
    }
    for (const id of keys) {
      if (this.originalState[id] !== this.state[id]) {
        return true;
      }
    }
    return false;
  }

  constructor(private readonly graphQLService: GraphQLService) {
    this.state = {};
    this.originalState = {};
    this.loading = false;
    this.saving = false;
    this.exception = null;
    this.groups = [];

    makeObservable<DmpDefaultPermissionsFormState, 'isEdited'>(this, {
      state: observable,
      loading: observable.ref,
      saving: observable.ref,
      exception: observable.ref,
      groups: observable.ref,
      isEdited: computed,
    });
  }

  setPermission(id: string, enabled: boolean): void {
    this.state[id] = enabled;
  }

  revertChanges(): void {
    for (const id of Object.keys(this.state)) {
      this.state[id] = this.originalState[id];
    }
  }

  async load(): Promise<void> {
    this.loading = true;
    this.exception = null;
    try {
      const [defaultsResult, stateResult] = await Promise.all([
        this.graphQLService.sdk.dmpGetPermissionsDefaults(),
        this.graphQLService.sdk.dmpGetPermissionsDefaultsState(),
      ]);

      const settings = defaultsResult.settings;
      const currentState = stateResult.permissions;

      // Build groups from settings groups, assigning permissions by category
      const permissionMap = new Map<string, IPermissionItem>();
      for (const setting of settings.settings) {
        if (setting.id) {
          const item: IPermissionItem = {
            id: setting.id,
            displayName: setting.displayName ?? setting.id,
            description: setting.description ?? '',
            category: setting.category ?? '',
            defaultValue: setting.defaultValue !== false,
          };
          permissionMap.set(setting.id, item);
        }
      }

      // EE orders both the groups and the permissions inside them by display name
      const groups: IPermissionsGroup[] = [];
      for (const group of settings.groups) {
        const groupPermissions: IPermissionItem[] = [];
        for (const [, item] of permissionMap) {
          if (item.category === group.id) {
            groupPermissions.push(item);
          }
        }
        if (groupPermissions.length > 0) {
          groupPermissions.sort((a, b) => a.displayName.localeCompare(b.displayName));
          groups.push({
            id: group.id,
            displayName: group.displayName,
            permissions: groupPermissions,
          });
        }
      }
      groups.sort((a, b) => a.displayName.localeCompare(b.displayName));

      // Build state from current state response
      const newOriginalState: Record<string, boolean | undefined> = {};
      const newState: Record<string, boolean> = {};
      for (const grant of currentState) {
        newOriginalState[grant.permission.id] = grant.permission.enabled;
        newState[grant.permission.id] = grant.permission.enabled;
      }

      runInAction(() => {
        this.groups = groups;
        this.originalState = newOriginalState;
        this.state = observable.object(newState);
      });
    } catch (exception: any) {
      runInAction(() => {
        this.exception = exception;
      });
    } finally {
      runInAction(() => {
        this.loading = false;
      });
    }
  }

  async save(): Promise<void> {
    if (!this.isEdited) {
      return;
    }

    this.saving = true;
    this.exception = null;
    try {
      // Build diff for changed permissions
      const changedPermissions: Array<{ id: string; enabled: boolean }> = [];
      for (const id of Object.keys(this.state)) {
        if (this.originalState[id] !== this.state[id]) {
          changedPermissions.push({ id, enabled: this.state[id] ?? false });
        }
      }

      if (changedPermissions.length === 0) {
        return;
      }

      await this.graphQLService.sdk.dmpSetPermissionsDefaults({
        permissions: changedPermissions,
      });

      // Update original state
      runInAction(() => {
        for (const perm of changedPermissions) {
          this.originalState[perm.id] = perm.enabled;
        }
      });
    } catch (exception: any) {
      runInAction(() => {
        this.exception = exception;
      });
      throw exception;
    } finally {
      runInAction(() => {
        this.saving = false;
      });
    }
  }

  /**
   * Reverts the editable state to the registry-declared enabledByDefault values.
   * The change stays local until saved, so Save/Cancel light up as in EE.
   */
  restoreDefaults(): void {
    runInAction(() => {
      for (const group of this.groups) {
        for (const permission of group.permissions) {
          this.state[permission.id] = permission.defaultValue;
        }
      }
    });
  }
}
