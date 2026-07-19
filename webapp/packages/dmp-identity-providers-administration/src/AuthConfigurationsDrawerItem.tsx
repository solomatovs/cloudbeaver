/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { observer } from 'mobx-react-lite';

import { useTranslate } from '@cloudbeaver/core-blocks';
import { Tab, TabIcon, TabTitle } from '@cloudbeaver/core-ui';

interface Props {
  item: { name: string };
  onSelect: (itemId: string) => void;
  disabled?: boolean;
}

export const AuthConfigurationsDrawerItem = observer<Props>(function AuthConfigurationsDrawerItem({ item, onSelect, disabled }) {
  const translate = useTranslate();

  return (
    <Tab tabId={item.name} disabled={disabled} title={translate('administration_identity_providers_tab_title')} onOpen={() => onSelect(item.name)}>
      <TabIcon icon="/icons/identity_providers.svg" />
      <TabTitle>{translate('administration_identity_providers_tab_title')}</TabTitle>
    </Tab>
  );
});
