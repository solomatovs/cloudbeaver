/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import {
  type AdministrationItemContentProps,
  AdministrationItemService,
  AdministrationItemType,
  type IAdministrationItem,
} from '@cloudbeaver/core-administration';
import { importLazyComponent } from '@cloudbeaver/core-blocks';
import { Bootstrap, injectable } from '@cloudbeaver/core-di';
import { ServerConfigResource } from '@cloudbeaver/core-root';
import { type ITabInfoOptions, TabsContainer } from '@cloudbeaver/core-ui';

import { AiSettingsService } from './AiSettingsService.js';

/** Server application feature toggled by the "AI Integration" switch in server configuration. */
const AI_FEATURE = 'ai';

const AIAdministrationPanel = importLazyComponent(() => import('./AIAdministrationPanel.js').then(m => m.AIAdministrationPanel));
const AIDrawerItem = importLazyComponent(() => import('./AIDrawerItem.js').then(m => m.AIDrawerItem));

export enum EAiAdministrationSubTab {
  Settings = 'settings',
  ToolsAndMcp = 'tools-and-mcp',
}

/**
 * Registers the "ai" administration item (AI Assistant) and hosts its sub-tabs.
 * The AI settings form state is created/disposed alongside item activation.
 */
@injectable(() => [AdministrationItemService, AiSettingsService, ServerConfigResource])
export class AiAdministrationService extends Bootstrap {
  static PAGE_NAME = 'dmp-ai';

  readonly tabsContainer: TabsContainer<AdministrationItemContentProps>;
  private administrationItem: IAdministrationItem | null;

  constructor(
    private readonly administrationItemService: AdministrationItemService,
    private readonly aiSettingsService: AiSettingsService,
    private readonly serverConfigResource: ServerConfigResource,
  ) {
    super();
    this.tabsContainer = new TabsContainer('AI administration settings');
    this.administrationItem = null;
  }

  override register(): void {
    this.administrationItem = this.administrationItemService.create({
      name: AiAdministrationService.PAGE_NAME,
      type: AdministrationItemType.Administration,
      order: 11,
      isHidden: () => !this.serverConfigResource.isFeatureEnabled(AI_FEATURE, true),
      defaultSub: EAiAdministrationSubTab.Settings,
      getContentComponent: () => AIAdministrationPanel,
      getDrawerComponent: () => AIDrawerItem,
      onActivate: () => {
        this.aiSettingsService.create();
      },
      onDeActivate: () => {
        this.aiSettingsService.dispose();
      },
    });
  }

  addSubItem(subItem: ITabInfoOptions<AdministrationItemContentProps>): void {
    this.tabsContainer.add(subItem);

    if (this.administrationItem) {
      this.administrationItem.sub = [...this.administrationItem.sub, { name: subItem.key }];
    }
  }
}
