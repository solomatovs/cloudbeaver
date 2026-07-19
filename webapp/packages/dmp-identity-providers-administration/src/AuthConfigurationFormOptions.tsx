/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */

import { observer } from 'mobx-react-lite';
import { useCallback } from 'react';

import {
  Combobox,
  Container,
  FieldCheckbox,
  Group,
  GroupTitle,
  InputField,
  Link,
  ObjectPropertyInfoForm,
  Textarea,
  useClipboard,
  useResource,
  useTranslate,
} from '@cloudbeaver/core-blocks';
import { AuthConfigurationParametersResource, AuthProvidersResource } from '@cloudbeaver/core-authentication';
import { CachedMapAllKey } from '@cloudbeaver/core-resource';
import type { IObjectPropertyInfo } from '@cloudbeaver/core-sdk';

import type { AuthConfigurationFormState } from './AuthConfigurationFormState.js';
import { KERBEROS_ROLE_MAP_PARAM, KerberosRoleMapTable } from './KerberosRoleMapTable.js';

function getPropertyCategories(properties: Array<{ category?: string | null }>): {
  categories: string[];
  isUncategorizedExists: boolean;
} {
  const categorySet = new Set<string>();
  let isUncategorizedExists = false;

  for (const prop of properties) {
    if (prop.category) {
      categorySet.add(prop.category);
    } else {
      isUncategorizedExists = true;
    }
  }

  return {
    categories: Array.from(categorySet),
    isUncategorizedExists,
  };
}

interface Props {
  state: AuthConfigurationFormState;
  className?: string;
  tabId?: string;
}

export const AuthConfigurationFormOptions = observer<Props>(function AuthConfigurationFormOptions({ state: formState, className }) {
  const translate = useTranslate();
  const copy = useClipboard();

  const isEdit = formState.mode === 'edit';
  const authProvidersLoader = useResource(AuthConfigurationFormOptions, AuthProvidersResource, CachedMapAllKey);
  const authProviders = authProvidersLoader.data as Array<{
    id: string;
    label?: string;
    icon?: string;
    description?: string;
    configurable?: boolean;
    templateConfiguration?: any;
  }>;

  const parametersLoader = useResource(
    AuthConfigurationFormOptions,
    AuthConfigurationParametersResource,
    formState.state.providerId || null,
  );

  const allParametersData = (parametersLoader.data ?? []) as readonly IObjectPropertyInfo[];
  // krb-role-map is a key-value map rendered with a dedicated PropertiesTable below,
  // not as a plain string input in the generic parameters form.
  const roleMapProperty = allParametersData.find(p => p.id === KERBEROS_ROLE_MAP_PARAM);
  const parametersData = roleMapProperty ? allParametersData.filter(p => p.id !== KERBEROS_ROLE_MAP_PARAM) : allParametersData;

  const { categories, isUncategorizedExists } = getPropertyCategories(parametersData as any[]);
  const hasConfigurableProviders = authProviders.some(p => p.configurable);

  const availableProviders = isEdit
    ? authProviders.filter(p => p.id === formState.state.providerId)
    : authProvidersLoader.resource.enabledConfigurableAuthProviders;

  // Recompute links when provider changes
  const recomputeLinks = useCallback(() => {
    const provider = authProviders.find(p => p.id === formState.state.providerId);
    const template = provider?.templateConfiguration;
    if (!template) {
      return;
    }

    const replaceId = (link: string | null | undefined) => {
      if (!link) {
        return '';
      }
      return link.replace(template.id || '', formState.state.id);
    };

    formState.state.signInLink = replaceId(template.signInLink);
    formState.state.signOutLink = replaceId(template.signOutLink);
    formState.state.acsLink = replaceId(template.acsLink);
    formState.state.entityIdLink = replaceId(template.entityIdLink);
    formState.state.redirectLink = replaceId(template.redirectLink);
  }, [formState.state, authProviders]);

  const handleProviderSelect = useCallback(
    async (providerId: string) => {
      await formState.handleProviderSelect(providerId);
      recomputeLinks();
    },
    [formState, recomputeLinks],
  );

  const handleIdChange = useCallback(
    (value: string) => {
      formState.state.id = value;
      recomputeLinks();
    },
    [formState, recomputeLinks],
  );

  const hasLinks = !!(formState.state.metadataLink ||
    formState.state.signInLink ||
    formState.state.signOutLink ||
    formState.state.acsLink ||
    formState.state.entityIdLink);

  return (
    <Container className={className} wrap gap overflow>
      <Group small gap vertical>
        <Combobox
          name="providerId"
          state={formState.state}
          items={availableProviders}
          keySelector={(p: any) => p.id}
          valueSelector={(p: any) => p.label}
          iconSelector={(p: any) => p.icon}
          titleSelector={(p: any) => p.description}
          placeholder={translate(
            hasConfigurableProviders
              ? 'administration_identity_providers_choose_provider_placeholder'
              : 'administration_identity_providers_choose_provider_placeholder_empty',
          )}
          readOnly={isEdit}
          required
          onSelect={handleProviderSelect}
        >
          {translate('administration_identity_providers_provider')}
        </Combobox>

        <InputField
          name="id"
          state={formState.state}
          readOnly={isEdit}
          required
          onChange={handleIdChange}
        >
          {translate('administration_identity_providers_provider_id')}
        </InputField>

        <InputField
          name="displayName"
          state={formState.state}
          minLength={1}
          required
        >
          {translate('administration_identity_providers_provider_configuration_name')}
        </InputField>

        <Textarea
          name="description"
          state={formState.state}
        >
          {translate('administration_identity_providers_provider_configuration_description')}
        </Textarea>

        <InputField
          name="iconURL"
          state={formState.state}
        >
          {translate('administration_identity_providers_provider_configuration_icon_url')}
        </InputField>

        <FieldCheckbox
          id={isEdit ? formState.state.id : 'AuthConfigurationDisabled'}
          name="disabled"
          state={formState.state}
        >
          {translate('administration_identity_providers_provider_configuration_disabled')}
        </FieldCheckbox>
      </Group>

      {parametersLoader.isLoaded() && parametersData.length > 0 && (
        <>
          {isUncategorizedExists && (
            <Group small gap vertical>
              <GroupTitle keepSize>
                {translate('administration_identity_providers_provider_configuration_parameters')}
              </GroupTitle>
              <ObjectPropertyInfoForm
                state={formState.state.parameters}
                properties={parametersData as any}
                category={null}
                autocompleteSectionName="identity-provider-uncategorized-parameters"
                autocompletePasswordType="new-password"
              />
            </Group>
          )}
          {categories.map(category => (
            <Group key={category} small gap vertical>
              <GroupTitle keepSize>
                {category}
              </GroupTitle>
              <ObjectPropertyInfoForm
                state={formState.state.parameters}
                properties={parametersData as any}
                category={category}
                autocompleteSectionName="identity-provider-categorized-parameters"
                autocompletePasswordType="new-password"
                keepSize
              />
            </Group>
          ))}
          {roleMapProperty && (
            // medium (не small): PropertiesTable шире 390px-колонки — в small-группе таблица
            // вылезала за границы и перекрывалась соседними секциями; medium вмещает обе
            // колонки, а при нехватке ширины группа целиком переносится на следующую строку.
            <Group medium gap vertical overflow title={roleMapProperty.description ?? undefined}>
              <GroupTitle keepSize>
                {roleMapProperty.displayName}
              </GroupTitle>
              <KerberosRoleMapTable key={formState.state.providerId || 'no-provider'} parameters={formState.state.parameters} />
            </Group>
          )}
        </>
      )}

      {hasLinks && (
        <Group small gap vertical>
          <GroupTitle keepSize>
            {translate('administration_identity_providers_provider_configuration_links')}
          </GroupTitle>

          {formState.state.signInLink && (
            <InputField
              name="signInLink"
              state={formState.state}
              title={formState.state.signInLink}
              readOnly
              onCustomCopy={() => copy(formState.state.signInLink, true)}
            >
              Sign in
            </InputField>
          )}
          {formState.state.signOutLink && (
            <InputField
              name="signOutLink"
              state={formState.state}
              title={formState.state.signOutLink}
              readOnly
              onCustomCopy={() => copy(formState.state.signOutLink, true)}
            >
              Sign out
            </InputField>
          )}
          {formState.state.redirectLink && (
            <InputField
              name="redirectLink"
              state={formState.state}
              title={formState.state.redirectLink}
              readOnly
              onCustomCopy={() => copy(formState.state.redirectLink, true)}
            >
              Redirect
            </InputField>
          )}
          {formState.state.acsLink && (
            <InputField
              name="acsLink"
              state={formState.state}
              title={formState.state.acsLink}
              readOnly
              onCustomCopy={() => copy(formState.state.acsLink, true)}
            >
              ACS
            </InputField>
          )}
          {formState.state.entityIdLink && (
            <InputField
              name="entityIdLink"
              state={formState.state}
              title={formState.state.entityIdLink}
              readOnly
              onCustomCopy={() => copy(formState.state.entityIdLink, true)}
            >
              Entity ID
            </InputField>
          )}
          {formState.state.metadataLink && (
            <Link
              href={formState.state.metadataLink}
              target="_blank"
              rel="noopener noreferrer"
            >
              {translate('administration_identity_providers_provider_configuration_links_metadata')}
            </Link>
          )}
        </Group>
      )}
    </Container>
  );
});
