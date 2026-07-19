/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { action, computed, makeObservable, observable, runInAction, toJS } from 'mobx';

import { AuthConfigurationParametersResource, AuthConfigurationsResource, AuthProvidersResource } from '@cloudbeaver/core-authentication';
import type { AdminAuthProviderConfiguration } from '@cloudbeaver/core-sdk';

export interface IAuthConfigurationFormModel {
  providerId: string;
  id: string;
  displayName: string;
  description: string;
  iconURL: string;
  disabled: boolean;
  parameters: Record<string, any>;
  signInLink: string;
  signOutLink: string;
  redirectLink: string;
  acsLink: string;
  entityIdLink: string;
  metadataLink: string;
}

export type AuthConfigurationFormMode = 'edit' | 'create';

/**
 * Observable form state for identity provider configuration.
 * Bound directly to form controls (Combobox, InputField, FieldCheckbox, etc.)
 * via `state={this.state} name="key"`.
 */
export class AuthConfigurationFormState {
  state: IAuthConfigurationFormModel;
  loading: boolean;
  saving: boolean;
  exception: Error | null;
  mode: AuthConfigurationFormMode;

  private originalState: IAuthConfigurationFormModel;

  constructor(
    private readonly authConfigurationsResource: AuthConfigurationsResource,
    private readonly authProvidersResource: AuthProvidersResource,
    private readonly authConfigurationParametersResource: AuthConfigurationParametersResource,
  ) {
    this.state = observable({
      providerId: '',
      id: '',
      displayName: '',
      description: '',
      iconURL: '',
      disabled: false,
      parameters: {},
      signInLink: '',
      signOutLink: '',
      redirectLink: '',
      acsLink: '',
      entityIdLink: '',
      metadataLink: '',
    });
    this.loading = false;
    this.saving = false;
    this.exception = null;
    this.mode = 'create';
    this.originalState = toJS(this.state);

    makeObservable<AuthConfigurationFormState, 'originalState'>(this, {
      originalState: observable.ref,
      state: observable,
      loading: observable.ref,
      saving: observable.ref,
      exception: observable.ref,
      mode: observable.ref,
      isChanged: computed,
      isDisabled: computed,
      load: action,
      setMode: action,
      handleProviderSelect: action,
    });
  }

  get isDisabled(): boolean {
    return this.loading || this.saving;
  }

  get isChanged(): boolean {
    return (
      this.originalState?.providerId !== this.state.providerId ||
      this.originalState?.id !== this.state.id ||
      this.originalState?.displayName !== this.state.displayName ||
      this.originalState?.description !== this.state.description ||
      this.originalState?.iconURL !== this.state.iconURL ||
      this.originalState?.disabled !== this.state.disabled
    );
  }

  setMode(mode: AuthConfigurationFormMode): void {
    this.mode = mode;
  }

  async handleProviderSelect(providerId: string): Promise<void> {
    this.state.providerId = providerId;
    this.state.parameters = {};

    if (this.mode === 'create') {
      // Apply template configuration defaults
      const provider = this.authProvidersResource.enabledConfigurableAuthProviders.find(p => p.id === providerId);
      if (provider?.templateConfiguration) {
        const template = provider.templateConfiguration;
        // template.id is a raw placeholder like "{configuration_id}" — EE leaves the field empty
        if (template.id && !template.id.includes('{')) {
          this.state.id = template.id;
        }
        this.state.signInLink = template.signInLink || '';
        this.state.signOutLink = template.signOutLink || '';
        this.state.redirectLink = template.redirectLink || '';
        this.state.acsLink = template.acsLink || '';
        this.state.entityIdLink = template.entityIdLink || '';
        this.state.metadataLink = template.metadataLink || '';
      }
    }

    await this.authConfigurationParametersResource.load(providerId);
    const parameters = this.authConfigurationParametersResource.get(providerId);

    if (parameters) {
      for (const param of parameters) {
        if (param.id && !param.id.startsWith('#')) {
          this.state.parameters[param.id] = param.value ?? param.defaultValue ?? '';
        }
      }
    }
  }

  async load(id: string): Promise<void> {
    this.loading = true;
    this.exception = null;

    try {
      const configuration = await this.authConfigurationsResource.load(id);

      if (configuration) {
        runInAction(() => {
          this.state.providerId = configuration.providerId || '';
          this.state.id = configuration.id || '';
          this.state.displayName = configuration.displayName || '';
          this.state.description = configuration.description || '';
          this.state.iconURL = configuration.iconURL || '';
          this.state.disabled = configuration.disabled || false;
          this.state.parameters = { ...(configuration.parameters || {}) };
          this.state.signInLink = configuration.signInLink || '';
          this.state.signOutLink = configuration.signOutLink || '';
          this.state.redirectLink = configuration.redirectLink || '';
          this.state.acsLink = configuration.acsLink || '';
          this.state.entityIdLink = configuration.entityIdLink || '';
          this.state.metadataLink = configuration.metadataLink || '';
        });

        // Load parameter metadata without wiping saved values (unlike handleProviderSelect):
        // only fill keys the configuration doesn't define yet.
        const providerId = configuration.providerId || '';
        if (providerId) {
          await this.authConfigurationParametersResource.load(providerId);
          const parameters = this.authConfigurationParametersResource.get(providerId);

          if (parameters) {
            runInAction(() => {
              for (const param of parameters) {
                if (param.id && !param.id.startsWith('#') && !(param.id in this.state.parameters)) {
                  this.state.parameters[param.id] = param.value ?? param.defaultValue ?? '';
                }
              }
            });
          }
        }

        runInAction(() => {
          this.originalState = toJS(this.state);
        });
      }
    } catch (exception: any) {
      runInAction(() => {
        this.exception = exception;
      });
      throw exception;
    } finally {
      runInAction(() => {
        this.loading = false;
      });
    }
  }

  async save(): Promise<AdminAuthProviderConfiguration> {
    this.saving = true;
    this.exception = null;

    try {
      // Send only the fields the GQL mutation accepts (signInLink etc. are response-only)
      await this.authConfigurationsResource.saveConfiguration({
        providerId: this.state.providerId,
        id: this.state.id,
        displayName: this.state.displayName,
        disabled: this.state.disabled,
        description: this.state.description || undefined,
        iconURL: this.state.iconURL || undefined,
        parameters: this.state.parameters,
      } as any);

      const configuration = this.authConfigurationsResource.get(this.state.id);

      runInAction(() => {
        this.originalState = toJS(this.state);
      });

      return configuration!;
    } catch (exception: any) {
      runInAction(() => {
        this.exception = exception;
      });
      throw exception;
    } finally {
      runInAction(() => {
        this.saving = false;
      });
    }
  }
}
