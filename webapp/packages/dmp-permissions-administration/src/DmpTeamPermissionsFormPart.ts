/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { computed, makeObservable, observable, runInAction } from 'mobx';

import { GraphQLService } from '@cloudbeaver/core-sdk';
import { FormPart, type IFormState } from '@cloudbeaver/core-ui';
import type { ITeamFormState } from '@cloudbeaver/plugin-authentication-administration';

import type { IPermissionItem, IPermissionsGroup } from './DmpDefaultPermissionsFormState.js';

export interface ITeamPermissionsState {
  /** permissionId -> enabled, effective value for the team */
  permissions: Record<string, boolean>;
}

/**
 * Form part holding per-team global permission grants (Team form → Permissions tab).
 *
 * Mirrors EE: a team inherits the global defaults unless it has an explicit grant.
 * Saving happens together with the form (Save / Create), there is no separate
 * save button on the tab.
 */
export class DmpTeamPermissionsFormPart extends FormPart<ITeamPermissionsState, ITeamFormState> {
  groups: IPermissionsGroup[];
  /** global defaults — the baseline "Restore to Global Defaults" reverts to */
  globalState: Record<string, boolean>;

  get isGlobalDefaults(): boolean {
    return Object.keys(this.state.permissions).every(id => this.globalState[id] === this.state.permissions[id]);
  }

  constructor(
    formState: IFormState<ITeamFormState>,
    private readonly graphQLService: GraphQLService,
  ) {
    super(formState, { permissions: {} });

    this.groups = [];
    this.globalState = {};

    makeObservable(this, {
      groups: observable.ref,
      globalState: observable,
      isGlobalDefaults: computed,
    });
  }

  setPermission(id: string, enabled: boolean): void {
    this.state.permissions[id] = enabled;
  }

  /** EE: "Restore to Global Defaults" — drop team overrides */
  restoreToGlobalDefaults(): void {
    runInAction(() => {
      for (const id of Object.keys(this.state.permissions)) {
        this.state.permissions[id] = this.globalState[id] ?? true;
      }
    });
  }

  protected override async loader(): Promise<void> {
    const teamId = this.formState.state.teamId;

    const [defaultsResult, stateResult, grantsResult] = await Promise.all([
      this.graphQLService.sdk.dmpGetPermissionsDefaults(),
      this.graphQLService.sdk.dmpGetPermissionsDefaultsState(),
      teamId ? this.graphQLService.sdk.dmpGetPermissionsGrantedToSubject({ subjectId: teamId }) : Promise.resolve(null),
    ]);

    const settings = defaultsResult.settings;

    const permissionMap = new Map<string, IPermissionItem>();
    for (const setting of settings.settings) {
      if (setting.id) {
        permissionMap.set(setting.id, {
          id: setting.id,
          displayName: setting.displayName ?? setting.id,
          description: setting.description ?? '',
          category: setting.category ?? '',
          defaultValue: setting.defaultValue !== false,
        });
      }
    }

    const groups: IPermissionsGroup[] = [];
    for (const group of settings.groups) {
      const groupPermissions = [...permissionMap.values()].filter(item => item.category === group.id);
      if (groupPermissions.length > 0) {
        groupPermissions.sort((a, b) => a.displayName.localeCompare(b.displayName));
        groups.push({ id: group.id, displayName: group.displayName, permissions: groupPermissions });
      }
    }
    groups.sort((a, b) => a.displayName.localeCompare(b.displayName));

    const globalState: Record<string, boolean> = {};
    for (const grant of stateResult.permissions) {
      globalState[grant.permission.id] = grant.permission.enabled;
    }
    for (const item of permissionMap.values()) {
      if (!(item.id in globalState)) {
        globalState[item.id] = item.defaultValue;
      }
    }

    const effective: Record<string, boolean> = { ...globalState };
    for (const grant of grantsResult?.permissions ?? []) {
      effective[grant.permission.id] = grant.permission.enabled;
    }

    runInAction(() => {
      this.groups = groups;
      this.globalState = globalState;
      this.setInitialState({ permissions: effective });
    });
  }

  protected override async saveChanges(): Promise<void> {
    const teamId = this.formState.state.teamId;
    if (!teamId) {
      return;
    }

    const permissions = Object.entries(this.state.permissions).map(([id, enabled]) => ({ id, enabled }));

    await this.graphQLService.sdk.dmpGrantPermissionsToSubject({ subjectId: teamId, permissions });
  }
}
