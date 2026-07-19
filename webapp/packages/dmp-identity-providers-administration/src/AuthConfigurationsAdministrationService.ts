/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { AdministrationItemService, AdministrationItemType } from '@cloudbeaver/core-administration';
import { AuthConfigurationsResource, AuthProviderService, AuthProvidersResource } from '@cloudbeaver/core-authentication';
import { importLazyComponent, PlaceholderContainer } from '@cloudbeaver/core-blocks';
import { Bootstrap, injectable } from '@cloudbeaver/core-di';
import { NotificationService } from '@cloudbeaver/core-events';
import { CachedMapAllKey, getCachedMapResourceLoaderState } from '@cloudbeaver/core-resource';
import type { AdminAuthProviderConfiguration } from '@cloudbeaver/core-sdk';

import { AuthConfigurationsNavigationService } from './AuthConfigurationsNavigationService.js';

const AuthConfigurationsAdministration = importLazyComponent(() =>
  import('./AuthConfigurationsAdministration.js').then(m => m.AuthConfigurationsAdministration),
);
const AuthConfigurationsDrawerItem = importLazyComponent(() => import('./AuthConfigurationsDrawerItem.js').then(m => m.AuthConfigurationsDrawerItem));
const IdentityProvidersServiceLink = importLazyComponent(() => import('./IdentityProvidersServiceLink.js').then(m => m.IdentityProvidersServiceLink));

export interface IAuthConfigurationDetailsPlaceholderProps {
  configuration: AdminAuthProviderConfiguration;
}

@injectable(() => [AdministrationItemService, NotificationService, AuthProvidersResource, AuthConfigurationsResource, AuthProviderService])
export class AuthConfigurationsAdministrationService extends Bootstrap {
  readonly configurationDetailsPlaceholder: PlaceholderContainer<IAuthConfigurationDetailsPlaceholderProps>;

  constructor(
    private readonly administrationItemService: AdministrationItemService,
    private readonly notificationService: NotificationService,
    private readonly authProvidersResource: AuthProvidersResource,
    private readonly authConfigurationsResource: AuthConfigurationsResource,
    private readonly authProviderService: AuthProviderService,
  ) {
    super();
    this.configurationDetailsPlaceholder = new PlaceholderContainer();
  }

  override register(): void {
    this.authProviderService.addServiceDescriptionLink({
      isSupported: provider => provider.configurable,
      description: () => IdentityProvidersServiceLink,
    });

    this.administrationItemService.create({
      name: AuthConfigurationsNavigationService.ROOT_ITEM,
      type: AdministrationItemType.Administration,
      order: 9,
      configurationWizardOptions: {
        description: 'administration_identity_providers_wizard_description',
      },
      sub: [
        {
          name: AuthConfigurationsNavigationService.CREATE_SUB,
        },
      ],
      getLoader: () => getCachedMapResourceLoaderState(this.authProvidersResource, () => CachedMapAllKey),
      isHidden: () => !this.authProvidersResource.values.some(provider => provider.configurable),
      getContentComponent: () => AuthConfigurationsAdministration,
      getDrawerComponent: () => AuthConfigurationsDrawerItem,
      onActivate: this.loadConfigurations.bind(this),
      onDeActivate: (configurationWizard, outside) => {
        if (outside) {
          this.authConfigurationsResource.cleanNewFlags();
        }
      },
    });
  }

  private async loadConfigurations(): Promise<void> {
    try {
      await this.authConfigurationsResource.load(CachedMapAllKey);
    } catch (exception: any) {
      this.notificationService.logException(exception, 'Error occurred while loading configurations');
    }
  }
}
