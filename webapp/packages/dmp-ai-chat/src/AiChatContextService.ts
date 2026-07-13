/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { makeObservable, observable } from 'mobx';

import { UserInfoResource } from '@cloudbeaver/core-authentication';
import { injectable } from '@cloudbeaver/core-di';
import { type ISyncExecutor, SyncExecutor } from '@cloudbeaver/core-executor';
import type { DataSourceIdInput } from '@cloudbeaver/core-sdk';

export interface IAiChatContext {
  connectionKey: DataSourceIdInput | null;
  catalog?: string;
  schema?: string;
}

/**
 * Current database context (connection/catalog/schema) used by the AI chat.
 *
 * NOTE (reconstruction): in EE this is synchronized with the editor active execution
 * context via connectionSchemaManagerService. Here it is a light holder that can be
 * set explicitly and resets on user change.
 */
@injectable(() => [UserInfoResource])
export class AiChatContextService {
  readonly onContextChange: ISyncExecutor<IAiChatContext | null>;

  private context: IAiChatContext | null;

  get currentContext(): IAiChatContext | null {
    return this.context;
  }

  constructor(private readonly userInfoResource: UserInfoResource) {
    this.context = null;
    this.onContextChange = new SyncExecutor();

    makeObservable<this, 'context'>(this, {
      context: observable.ref,
    });

    this.userInfoResource.onUserChange.addHandler(() => {
      this.setContext(null);
    });
  }

  getContext(): IAiChatContext | null {
    return this.context;
  }

  setContext(context: IAiChatContext | null): void {
    this.context = context;
    this.onContextChange.execute(context);
  }
}
