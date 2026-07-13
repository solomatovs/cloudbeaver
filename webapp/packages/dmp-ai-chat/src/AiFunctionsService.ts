/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { injectable } from '@cloudbeaver/core-di';

import { AiFunctionsResource, type IAiFunction } from './AiFunctionsResource.js';

/**
 * Executes built-in (system) AI functions on the client (navigation).
 *
 * NOTE (reconstruction): the concrete client handlers (db_openTableDataEditor /
 * db_openSQLEditor) require navigation-tree / sql-editor services and are not wired
 * in this core reconstruction. `executeFunction` validates the function and throws
 * when no client handler is available.
 */
@injectable(() => [AiFunctionsResource])
export class AiFunctionsService {
  constructor(private readonly aiFunctionsResource: AiFunctionsResource) {}

  getFunction(name: string): IAiFunction | undefined {
    return this.aiFunctionsResource.getFunction(name);
  }

  async executeFunction(name: string, _args: Record<string, any>): Promise<void> {
    const fn = this.getFunction(name);

    if (!fn) {
      throw new Error(`Unknown function: ${name}`);
    }

    throw new Error(`No client handler registered for function "${name}"`);
  }
}
