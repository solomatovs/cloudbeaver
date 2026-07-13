/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import type { AdministrationItemDrawerProps } from '@cloudbeaver/core-administration';
import { Translate } from '@cloudbeaver/core-blocks';
import { Tab, TabIcon, TabTitle } from '@cloudbeaver/core-ui';

export const ToolsAndMcpDrawerItem: React.FC<AdministrationItemDrawerProps> = observer(function ToolsAndMcpDrawerItem({ item, onSelect, disabled }) {
  return (
    <Tab tabId={item.name} disabled={disabled} onOpen={() => onSelect(item.name)}>
      <TabIcon icon="/icons/settings_cog_sm.svg" />
      <TabTitle>
        <Translate token="plugin_tools_and_mcp_tab_title" />
      </TabTitle>
    </Tab>
  );
});
