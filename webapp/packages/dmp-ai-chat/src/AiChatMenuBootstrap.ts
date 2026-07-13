/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { Bootstrap, injectable } from '@cloudbeaver/core-di';
import { ActionService, menuExtractItems, MenuService } from '@cloudbeaver/core-view';
import { MENU_TOOLS } from '@cloudbeaver/plugin-tools-panel';

import { ACTION_AI_CHAT_TOGGLE } from './Actions/ACTION_AI_CHAT_TOGGLE.js';
import { AiChatService } from './AiChatService.js';

@injectable(() => [MenuService, ActionService, AiChatService])
export class AiChatMenuBootstrap extends Bootstrap {
  constructor(
    private readonly menuService: MenuService,
    private readonly actionService: ActionService,
    private readonly aiChatService: AiChatService,
  ) {
    super();
  }

  override register(): void {
    this.menuService.addCreator({
      menus: [MENU_TOOLS],
      getItems: (context, items) => [...items, ACTION_AI_CHAT_TOGGLE],
      orderItems: (context, items) => {
        items.push(...menuExtractItems(items, [ACTION_AI_CHAT_TOGGLE]));
        return items;
      },
    });

    this.actionService.addHandler({
      id: 'dmp-ai-chat-base',
      actions: [ACTION_AI_CHAT_TOGGLE],
      isChecked: () => this.aiChatService.isActive,
      isHidden: () => !this.aiChatService.isEnabled,
      handler: (context, action) => {
        switch (action) {
          case ACTION_AI_CHAT_TOGGLE:
            this.aiChatService.togglePanel();
            break;
        }
      },
    });
  }
}
