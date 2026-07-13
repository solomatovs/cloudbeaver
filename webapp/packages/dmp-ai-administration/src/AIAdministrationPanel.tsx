/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { type AdministrationItemContentComponent, type AdministrationItemContentProps } from '@cloudbeaver/core-administration';
import { s, SContext, type StyleRegistry, ToolsPanel, useS } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { type ITabData, TabList, TabPanelList, TabPanelStyles, TabsState, TabStyles, TabTitleStyles } from '@cloudbeaver/core-ui';

import { AiAdministrationNavigationService } from './AiAdministrationNavigationService.js';
import { AiAdministrationService } from './AiAdministrationService.js';
import style from './AIAdministrationPanel.module.css';
import tabStyle from './AIAdministrationTab.module.css';
import tabPanelStyle from './AIAdministrationTabPanel.module.css';
import tabTitleStyle from './AIAdministrationTabTitle.module.css';

const mainTabsRegistry: StyleRegistry = [
  [TabStyles, { mode: 'append', styles: [tabStyle] }],
  [TabTitleStyles, { mode: 'append', styles: [tabTitleStyle] }],
];

const tabPanelRegistry: StyleRegistry = [[TabPanelStyles, { mode: 'append', styles: [tabPanelStyle] }]];

export const AIAdministrationPanel: AdministrationItemContentComponent = observer(function AIAdministrationPanel({
  item,
  configurationWizard,
  sub,
}) {
  const aiAdministrationService = useService(AiAdministrationService);
  const navigationService = useService(AiAdministrationNavigationService);
  const styles = useS(style, tabStyle);

  function openSub(data: ITabData<AdministrationItemContentProps>) {
    navigationService.navigateToSub({ sub: data.tabId });
  }

  return (
    <TabsState
      currentTabId={sub?.name}
      item={item}
      configurationWizard={configurationWizard}
      container={aiAdministrationService.tabsContainer}
      lazy
      onChange={openSub}
    >
      <ToolsPanel bottomBorder>
        <SContext registry={mainTabsRegistry}>
          <TabList className={s(styles, { tabList: true, administrationTabs: true })} aria-label="AI Administration pages" underline />
        </SContext>
      </ToolsPanel>
      <SContext registry={tabPanelRegistry}>
        <TabPanelList />
      </SContext>
    </TabsState>
  );
});
