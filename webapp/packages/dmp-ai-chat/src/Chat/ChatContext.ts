/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { createContext } from 'react';

import type { IAiChatDataSourceId } from '../types.js';

export interface IChatContext {
  connectionKey: IAiChatDataSourceId | null;
  catalog?: string;
  schema?: string;
  disabled: boolean;
}

export const ChatContext = createContext<IChatContext>({
  connectionKey: null,
  disabled: false,
});
