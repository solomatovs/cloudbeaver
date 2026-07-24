/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { importLazyComponent } from '@cloudbeaver/core-blocks';
import { Bootstrap, injectable } from '@cloudbeaver/core-di';
import { TeamsAdministrationFormService, type TeamFormProps } from '@cloudbeaver/plugin-authentication-administration';

const DmpTeamGlobalPermissions = importLazyComponent(() => import('./DmpTeamGlobalPermissions.js').then(m => m.DmpTeamGlobalPermissions));

export const TEAM_PERMISSIONS_TAB = 'permissions';
const ADMIN_TEAM_ID = 'admin';

/**
 * Registers the "Permissions" tab in the Team form via the public
 * FormBaseService.parts container — no upstream modification required.
 *
 * Mirrors EE: the tab is hidden for the admin team (administrators always
 * hold every permission), and for other teams it only renders a hint
 * pointing to the Global Permissions screen.
 */
@injectable(() => [TeamsAdministrationFormService])
export class DmpTeamGlobalPermissionsBootstrap extends Bootstrap {
  constructor(private readonly teamsAdministrationFormService: TeamsAdministrationFormService) {
    super();
  }

  override register(): void {
    this.teamsAdministrationFormService.parts.add({
      key: TEAM_PERMISSIONS_TAB,
      name: 'plugin_dmp_permissions_administration_team_permissions_tab_name',
      title: 'plugin_dmp_permissions_administration_team_permissions_tab_tooltip',
      order: 4,
      panel: () => DmpTeamGlobalPermissions,
      isHidden: (_tabId: string, props?: TeamFormProps) => props?.formState.state.teamId === ADMIN_TEAM_ID,
    });
  }
}
