/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { UserInfoResource } from '@cloudbeaver/core-authentication';
import { importLazyComponent } from '@cloudbeaver/core-blocks';
import { Bootstrap, injectable } from '@cloudbeaver/core-di';
import { ServerConfigResource } from '@cloudbeaver/core-root';
import { type ITabInfoOptions, TabsContainer } from '@cloudbeaver/core-ui';
import { UserProfileTabsService } from '@cloudbeaver/plugin-user-profile';

/** Server application feature toggled by the "AI Integration" switch in server configuration. */
const AI_FEATURE = 'ai';

const AiUserProfileTabPanel = importLazyComponent(() => import('./AiUserProfileTabPanel.js').then(m => m.AiUserProfileTabPanel));

export enum EAiAdministrationSubTab {
  Settings = 'settings',
  ToolsAndMcp = 'tools-and-mcp',
}

export const AI_SETTINGS_PROFILE_TAB_ID = 'dmp-ai-settings';

/**
 * AI settings are per-user: every authenticated user configures their own engine,
 * URL/keys, language and tools. The settings surface lives in the user profile panel
 * (an "AI" tab) instead of the former #/admin/dmp-ai administration section.
 * This service hosts the inner sub-tabs container (Settings, Tools & MCP).
 */
@injectable(() => [UserProfileTabsService, ServerConfigResource, UserInfoResource])
export class AiAdministrationService extends Bootstrap {
  readonly tabsContainer: TabsContainer;

  constructor(
    private readonly userProfileTabsService: UserProfileTabsService,
    private readonly serverConfigResource: ServerConfigResource,
    private readonly userInfoResource: UserInfoResource,
  ) {
    super();
    this.tabsContainer = new TabsContainer('AI user settings');
  }

  override register(): void {
    this.userProfileTabsService.tabContainer.add({
      key: AI_SETTINGS_PROFILE_TAB_ID,
      name: 'plugin_ai_administration_profile_tab_title',
      order: 5,
      isHidden: () => !this.serverConfigResource.isFeatureEnabled(AI_FEATURE, true) || this.userInfoResource.isAnonymous(),
      panel: () => AiUserProfileTabPanel,
    });
  }

  addSubItem(subItem: ITabInfoOptions): void {
    this.tabsContainer.add(subItem);
  }
}
