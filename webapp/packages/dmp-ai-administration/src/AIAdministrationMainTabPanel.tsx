/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import { useEffect } from 'react';

import type { AdministrationItemContentProps } from '@cloudbeaver/core-administration';
import {
  ColoredContainer,
  Combobox,
  Container,
  Form,
  Group,
  GroupTitle,
  Loader,
  ObjectPropertyInfoForm,
  s,
  ToolsAction,
  ToolsPanel,
  useForm,
  useS,
  useTranslate,
} from '@cloudbeaver/core-blocks';
import { useService } from '@cloudbeaver/core-di';
import { NotificationService } from '@cloudbeaver/core-events';
import type { TabContainerPanelComponent } from '@cloudbeaver/core-ui';

import style from './AIAdministrationMainTabPanel.module.css';
import { AiSettingsService } from './AiSettingsService.js';

/** Same native-name language list as the EE AI settings form. */
const AI_RESPONSE_LANGUAGES = ['Deutsch', 'English', 'Español', 'Français', 'Português', 'Русский', 'العربية', 'हिन्दी', '中文', '日本語'];

const MODEL_PROPERTY_ID = 'model';

export const AIAdministrationMainTabPanel: TabContainerPanelComponent<AdministrationItemContentProps> = observer(function AIAdministrationMainTabPanel() {
  const translate = useTranslate();
  const styles = useS(style);
  const aiSettingsService = useService(AiSettingsService);
  const notificationService = useService(NotificationService);
  const formState = aiSettingsService.formState;

  useEffect(() => {
    formState?.load();
  }, [formState]);

  const form = useForm({
    async onSubmit() {
      try {
        await formState?.save();
      } catch (exception: any) {
        notificationService.logException(exception, 'ui_error');
      }
    },
  });

  if (!formState) {
    return null;
  }

  const languageError = formState.languageValidationError;
  const activeEngine = formState.engines.find(engine => engine.id === formState.state.activeEngineId);
  const engineName = activeEngine?.name ?? '';

  const modelProperty = formState.engineProperties.find(property => property.id === MODEL_PROPERTY_ID);
  const modelValues = [...(modelProperty?.validValues ?? [])].map(String).sort();
  const engineProperties = formState.engineProperties.filter(property => property.id !== MODEL_PROPERTY_ID);

  const changed = formState.isChanged;

  return (
    <Loader loading={formState.loading}>
      <ColoredContainer vertical wrap gap parent>
        <Group box keepSize>
          <ToolsPanel rounded>
            <ToolsAction
              title={translate('ui_processing_save')}
              icon="admin-save"
              viewBox="0 0 24 24"
              disabled={!formState.isValid || !changed || formState.saving}
              onClick={() => form.submit()}
            >
              {translate('ui_processing_save')}
            </ToolsAction>
            <ToolsAction
              title={translate('ui_processing_cancel')}
              icon="admin-cancel"
              viewBox="0 0 24 24"
              disabled={formState.saving || !changed}
              onClick={() => formState.load()}
            >
              {translate('ui_processing_cancel')}
            </ToolsAction>
          </ToolsPanel>
        </Group>

        <Container overflow gap wrap>
          <Form context={form} contents>
            <Container wrap gap grid medium>
              <Group gap>
                <GroupTitle>{translate('plugin_ai_administration_settings_group_title')}</GroupTitle>
                <div className={s(styles, { description: true })}>
                  {translate('plugin_ai_administration_settings_group_description', undefined, { engine: engineName })}
                </div>
                <Container wrap gap>
                  <Combobox
                    small
                    required
                    value={formState.state.activeEngineId}
                    items={formState.engines}
                    keySelector={engine => engine.id}
                    valueSelector={engine => engine.name}
                    description={translate('plugin_ai_administration_engine_description')}
                    onSelect={engineId => formState.setActiveEngine(engineId)}
                  >
                    {translate('plugin_ai_administration_engine_label')}
                  </Combobox>
                  <Combobox
                    small
                    allowCustomValue
                    allowClear
                    value={formState.state.language}
                    items={AI_RESPONSE_LANGUAGES}
                    keySelector={language => language}
                    valueSelector={language => language}
                    description={languageError ? translate(languageError) : translate('plugin_ai_administration_language_description')}
                    onSelect={language => formState.setLanguage(language ?? '')}
                    onChange={language => formState.setLanguage(language ?? '')}
                  >
                    {translate('plugin_ai_administration_language_label')}
                  </Combobox>
                </Container>
              </Group>

              <Group gap overflow>
                <GroupTitle>{translate('plugin_ai_administration_engine_properties_group_title')}</GroupTitle>
                {modelProperty && (
                  <Combobox
                    allowCustomValue
                    required
                    value={String(formState.state.engineProperties[MODEL_PROPERTY_ID] ?? '')}
                    items={modelValues}
                    keySelector={model => model}
                    valueSelector={model => model}
                    onSelect={model => formState.setEngineProperty(MODEL_PROPERTY_ID, model)}
                    onChange={model => formState.setEngineProperty(MODEL_PROPERTY_ID, model ?? '')}
                  >
                    {translate('plugin_ai_administration_model_label')}
                  </Combobox>
                )}
                <ObjectPropertyInfoForm properties={engineProperties} state={formState.state.engineProperties} canShowPassword hideEmptyPlaceholder />
              </Group>
            </Container>
          </Form>
        </Container>
      </ColoredContainer>
    </Loader>
  );
});
