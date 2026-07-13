/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';

import { ColoredContainer } from '@cloudbeaver/core-blocks';

import { ChatBody } from './ChatBody.js';

export const AIChatPanel = observer(function AIChatPanel() {
  return (
    <ColoredContainer vertical noWrap overflow parent surface>
      <ChatBody />
    </ColoredContainer>
  );
});
