/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2026 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { action, observable } from 'mobx';

import { AuthConfigurationsResource } from '@cloudbeaver/core-authentication';
import { ConfirmationDialogDelete, useObservableRef, useTranslate } from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { CommonDialogService, DialogueStateResult } from '@cloudbeaver/core-dialogs';
import { NotificationService } from '@cloudbeaver/core-events';
import { CachedMapAllKey, resourceKeyList } from '@cloudbeaver/core-resource';
import type { ITableSelection } from '@cloudbeaver/plugin-data-grid';

interface State {
  processing: boolean;
  authConfigurationsResource: AuthConfigurationsResource;
  selection: ITableSelection;
  update: () => Promise<void>;
  delete: () => Promise<void>;
}

export function useAuthConfigurationsTable(selection: ITableSelection): Readonly<State> {
  const notificationService = useService(NotificationService);
  const dialogService = useService(CommonDialogService);
  const authConfigurationsResource = useService(AuthConfigurationsResource);

  const translate = useTranslate();

  return useObservableRef<State>(
    () => ({
      processing: false,
      async update() {
        if (this.processing) {
          return;
        }

        try {
          this.processing = true;
          await this.authConfigurationsResource.refresh(CachedMapAllKey);
          notificationService.logSuccess({ title: 'administration_identity_providers_configuration_list_update_success' });
        } catch (exception: any) {
          notificationService.logException(exception, 'administration_identity_providers_configuration_list_update_fail');
        } finally {
          this.processing = false;
        }
      },
      async delete() {
        if (this.processing) {
          return;
        }

        const deletionList = this.selection.list;

        if (deletionList.length === 0) {
          return;
        }

        const configurationNames = deletionList
          .map(id => this.authConfigurationsResource.get(id)?.displayName)
          .filter(Boolean)
          .map(name => `"${name}"`)
          .join(', ');
        const message = `${translate('administration_identity_providers_delete_confirmation')}${configurationNames}. ${translate('ui_are_you_sure')}`;
        const { status } = await dialogService.open(ConfirmationDialogDelete, {
          title: 'ui_data_delete_confirmation',
          message,
          confirmActionText: 'ui_delete',
        });

        if (status === DialogueStateResult.Rejected) {
          return;
        }

        try {
          this.processing = true;
          await this.authConfigurationsResource.deleteConfiguration(resourceKeyList(deletionList));

          this.selection.clear();
        } catch (exception: any) {
          notificationService.logException(exception, 'Configurations delete failed');
        } finally {
          this.processing = false;
        }
      },
    }),
    {
      processing: observable.ref,
      selection: observable.ref,
      update: action.bound,
      delete: action.bound,
    },
    { authConfigurationsResource, selection },
  );
}
