/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { importLazyComponent } from '@cloudbeaver/core-blocks';
import { Bootstrap, injectable } from '@cloudbeaver/core-di';
import { SideBarPanelService } from '@cloudbeaver/core-ui';
import { NavigationTabsService } from '@cloudbeaver/plugin-navigation-tabs';

import { AiChatService } from './AiChatService.js';

const AIChatPanel = importLazyComponent(() => import('./Chat/AIChatPanel.js').then(module => module.AIChatPanel));
const WelcomeAiChat = importLazyComponent(() => import('./WelcomeAiChat.js').then(module => module.WelcomeAiChat));

export const AI_CHAT_TAB_ID = 'dmp-ai-chat-tab';

@injectable(() => [SideBarPanelService, NavigationTabsService, AiChatService])
export class AiChatTabService extends Bootstrap {
  constructor(
    private readonly sideBarPanelService: SideBarPanelService,
    private readonly navigationTabsService: NavigationTabsService,
    private readonly aiChatService: AiChatService,
  ) {
    super();
  }

  override register(): void {
    // EE parity: the chat lives in the right side bar (vertical panel), not the bottom tools panel.
    this.sideBarPanelService.tabsContainer.add({
      key: AI_CHAT_TAB_ID,
      order: 1,
      name: 'plugin_ai_chat_label',
      isHidden: () => !this.aiChatService.isActive,
      onClose: () => this.aiChatService.togglePanel(),
      panel: () => AIChatPanel,
    });

    this.navigationTabsService.welcomeContainer.add(WelcomeAiChat, undefined, () => !this.aiChatService.isEnabled);
  }

  selectTab(): void {
    if (!this.aiChatService.isActive) {
      this.aiChatService.togglePanel();
    }
    // NOTE (reconstruction): programmatic focus of the tools-panel tab is handled by the
    // panel's tab persistence; explicit selection is not exposed by ToolsPanelService.
  }
}
