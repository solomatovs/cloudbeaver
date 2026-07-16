/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { ActionIconButton, Checkbox, s, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { Popover } from '@dbeaver/ui-kit';

import { AiChatService } from '../AiChatService.js';
import style from './ChatSettings.module.css';

/**
 * "Chat settings" popup (GAP-05), structured after the EE reference
 * (`docs/dmp-ai/ee-parity/screenshots/ee-03-chat-settings.png`):
 * the gear button of the panel header opens a popup titled "AI Chat"
 * with the "Enable metrics" checkbox. The metrics flag is the per-user
 * setting owned by AiChatService.
 */
export const ChatSettings = observer(function ChatSettings() {
  const translate = useTranslate();
  const styles = useS(style);
  const aiChatService = useService(AiChatService);

  return (
    <Popover placement="bottom-end">
      <Popover.PopoverDisclosure
        render={
          <ActionIconButton
            name="settings"
            viewBox="0 0 28 28"
            title={translate('plugin_ai_chat_settings')}
            aria-label={translate('plugin_ai_chat_settings')}
          />
        }
      />
      <Popover.PopoverContent className={s(styles, { content: true })} gutter={4} hideOnInteractOutside>
        <Popover.PopoverHeading className={s(styles, { heading: true })}>{translate('plugin_ai_chat_label')}</Popover.PopoverHeading>
        <Checkbox
          name="dmp-ai-chat-metrics-enabled"
          label={translate('plugin_ai_chat_settings_metrics_enable')}
          checked={aiChatService.metrics}
          onChange={() => aiChatService.toggleMetrics()}
        />
      </Popover.PopoverContent>
    </Popover>
  );
});
