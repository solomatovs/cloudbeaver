/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { ActionIconButton, s, useS, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { Popover, usePopoverStore } from '@dbeaver/ui-kit';

import { AiChatConversationsService } from '../AiChatConversationsService.js';
import type { IAiChatConversation } from '../types.js';
import style from './ChatConversationsHistory.module.css';

const DAY_MS = 24 * 60 * 60 * 1000;

interface IConversationsGroup {
  key: string;
  titleToken: string;
  conversations: IAiChatConversation[];
}

/**
 * Splits conversations into the EE date groups: "Today" / "Last 7 days" /
 * "Over a week ago" (see `docs/dmp-ai/ee-parity/screenshots/ee-07-history-popup.png`).
 * Empty groups are not rendered.
 */
function groupConversationsByDate(conversations: IAiChatConversation[]): IConversationsGroup[] {
  const startOfToday = new Date();
  startOfToday.setHours(0, 0, 0, 0);

  const todayTime = startOfToday.getTime();
  const weekAgoTime = todayTime - 7 * DAY_MS;

  const today: IConversationsGroup = { key: 'today', titleToken: 'plugin_ai_chat_conversation_history_date_group_today', conversations: [] };
  const last7Days: IConversationsGroup = {
    key: 'last-7-days',
    titleToken: 'plugin_ai_chat_conversation_history_date_group_last_7_days',
    conversations: [],
  };
  const older: IConversationsGroup = {
    key: 'over-week-ago',
    titleToken: 'plugin_ai_chat_conversation_history_date_group_over_week_ago',
    conversations: [],
  };

  for (const conversation of conversations) {
    const time = new Date(conversation.time).getTime();

    if (time >= todayTime) {
      today.conversations.push(conversation);
    } else if (time >= weekAgoTime) {
      last7Days.conversations.push(conversation);
    } else {
      older.conversations.push(conversation);
    }
  }

  return [today, last7Days, older].filter(group => group.conversations.length > 0);
}

/**
 * "Conversations history" popup (GAP-03), structured after the EE reference
 * (`docs/dmp-ai/ee-parity/screenshots/ee-07-history-popup.png`):
 * the header button opens a popup with conversations grouped by date
 * ("Today" / "Last 7 days" / older), the current conversation is marked with
 * the "Current" hint, a click switches the conversation. The list is already
 * filtered by the selected connection (AiChatConversationsService.contextConversations,
 * conversations are sorted newest-first there). The button is disabled while
 * there are no conversations.
 */
export const ChatConversationsHistory = observer(function ChatConversationsHistory() {
  const translate = useTranslate();
  const styles = useS(style);
  const aiChatConversationsService = useService(AiChatConversationsService);
  const popover = usePopoverStore({ placement: 'bottom-end' });

  const conversations = aiChatConversationsService.contextConversations;
  const currentConversationId = aiChatConversationsService.currentConversationId;
  const groups = groupConversationsByDate(conversations);

  function selectConversation(conversationId: string) {
    aiChatConversationsService.selectConversation(conversationId);
    popover.hide();
  }

  return (
    <Popover store={popover}>
      <Popover.PopoverDisclosure
        render={
          <ActionIconButton
            name="/icons/chat_history.svg#root"
            viewBox="0 0 24 24"
            disabled={conversations.length === 0}
            title={translate('plugin_ai_chat_conversations_history')}
            aria-label={translate('plugin_ai_chat_conversations_history')}
          />
        }
      />
      <Popover.PopoverContent
        className={s(styles, { content: true })}
        gutter={4}
        aria-label={translate('plugin_ai_chat_conversations_history')}
        hideOnInteractOutside
      >
        {groups.map(group => (
          <div key={group.key} className={s(styles, { group: true })}>
            <div className={s(styles, { groupTitle: true })}>{translate(group.titleToken)}</div>
            {group.conversations.map(conversation => {
              const current = conversation.id === currentConversationId;

              return (
                <button
                  key={conversation.id}
                  type="button"
                  className={s(styles, { item: true })}
                  title={conversation.caption}
                  aria-current={current}
                  onClick={() => selectConversation(conversation.id)}
                >
                  <span className={s(styles, { itemCaption: true })}>{conversation.caption}</span>
                  {current && <span className={s(styles, { currentMark: true })}>{translate('plugin_ai_chat_current_conversation_hint')}</span>}
                </button>
              );
            })}
          </div>
        ))}
      </Popover.PopoverContent>
    </Popover>
  );
});
