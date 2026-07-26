/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useEffect } from 'react';

import { Container, Group, s, SContext, type StyleRegistry, useS } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { TabList, TabPanelList, TabPanelStyles, TabsState, TabStyles, TabTitleStyles, type TabContainerPanelComponent } from '@cloudbeaver/core-ui';

import { AiAdministrationService } from './AiAdministrationService.js';
import style from './AIAdministrationPanel.module.css';
import tabStyle from './AIAdministrationTab.module.css';
import tabPanelStyle from './AIAdministrationTabPanel.module.css';
import tabTitleStyle from './AIAdministrationTabTitle.module.css';
import { AiSettingsService } from './AiSettingsService.js';

const mainTabsRegistry: StyleRegistry = [
  [TabStyles, { mode: 'append', styles: [tabStyle] }],
  [TabTitleStyles, { mode: 'append', styles: [tabTitleStyle] }],
];

const tabPanelRegistry: StyleRegistry = [[TabPanelStyles, { mode: 'append', styles: [tabPanelStyle] }]];

/**
 * "AI" tab of the user profile panel: hosts the per-user AI settings sub-tabs
 * (Settings, Tools & MCP). The settings form state lives while the tab is mounted.
 * Layout mirrors UserProfileOptionsPanel: tab list in its own group, panels below.
 */
export const AiUserProfileTabPanel: TabContainerPanelComponent = observer(function AiUserProfileTabPanel() {
  const aiAdministrationService = useService(AiAdministrationService);
  const aiSettingsService = useService(AiSettingsService);
  const styles = useS(style, tabStyle);

  useEffect(() => {
    aiSettingsService.create();
    return () => aiSettingsService.dispose();
  }, [aiSettingsService]);

  return (
    <Container overflow parent compact vertical noWrap maximum>
      <TabsState container={aiAdministrationService.tabsContainer} lazy>
        <Group overflow box keepSize>
          <SContext registry={mainTabsRegistry}>
            <TabList className={s(styles, { tabList: true, administrationTabs: true })} aria-label="AI settings pages" underline />
          </SContext>
        </Group>
        <Container overflow vertical noWrap>
          <SContext registry={tabPanelRegistry}>
            <TabPanelList />
          </SContext>
        </Container>
      </TabsState>
    </Container>
  );
});
