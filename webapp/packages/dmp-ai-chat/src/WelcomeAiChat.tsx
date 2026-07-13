/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { Cell, IconOrImage, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';

import { AiChatService } from './AiChatService.js';

export const WelcomeAiChat = observer(function WelcomeAiChat() {
  const aiChatService = useService(AiChatService);
  const translate = useTranslate();

  function openChat() {
    if (!aiChatService.isActive) {
      aiChatService.togglePanel();
    }
  }

  return (
    <Cell
      before={<IconOrImage icon="/icons/ai_sm.svg" />}
      description={translate('plugin_ai_chat_welcome_description')}
      className="tw:cursor-pointer tw:rounded-sm tw:overflow-hidden"
      aria-label={translate('plugin_ai_chat_welcome_description')}
      big
      onClick={openChat}
    >
      {translate('plugin_ai_chat_label')}
    </Cell>
  );
});
