/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { action, computed, makeObservable, observable, runInAction, toJS } from 'mobx';

import { SAVED_VALUE_INDICATOR } from '@cloudbeaver/core-blocks';
import { getObjectPropertyValue } from '@cloudbeaver/core-sdk';

import type { AiSettingsResource } from './AiSettingsResource.js';
import type { EngineProperties, EngineSettingsResource } from './EngineSettingsResource.js';
import type { EnginesResource } from './EnginesResource.js';

const LANGUAGE_MAX_LENGTH = 128;
// Best-effort reconstruction of the language validation pattern (letters/spaces/hyphens).
const LANGUAGE_REGEX = /^[\p{L}\s-]*$/u;

export interface IAiSettingsFormState {
  activeEngineId: string;
  ragEnabled: boolean;
  language: string;
  /** Engine property values keyed by property id (consumed by ObjectPropertyInfoForm). */
  engineProperties: Record<string, any>;
}

/**
 * Controller of the administration AI settings form.
 *
 * Holds the editable state, loads the referenced resources, exposes the active
 * engine property descriptors, recomputes dependent properties via a live preview
 * and persists the diff (only changed properties; masked password fields whose
 * value is still the `SAVED_VALUE_INDICATOR` placeholder are skipped).
 */
export class AiSettingsFormState {
  state: IAiSettingsFormState;

  loading: boolean;
  saving: boolean;
  exception: Error | null;

  get engineProperties(): EngineProperties {
    if (!this.state.activeEngineId) {
      return [];
    }
    return this.engineSettingsResource.get(this.state.activeEngineId) ?? [];
  }

  get engines() {
    return this.enginesResource.data;
  }

  get languageValidationError(): string | null {
    const language = this.state.language;

    if (language.length > LANGUAGE_MAX_LENGTH) {
      return 'plugin_ai_administration_language_length_validation_error';
    }

    if (language.length > 0 && !LANGUAGE_REGEX.test(language)) {
      return 'plugin_ai_administration_language_validation_error';
    }

    return null;
  }

  get isValid(): boolean {
    return this.languageValidationError === null && this.state.activeEngineId.length > 0 && this.isModelValid;
  }

  /** The model is entered manually, so require a non-empty value when the engine declares a `model` property. */
  private get isModelValid(): boolean {
    const hasModelProperty = this.engineProperties.some(property => property.id === 'model');
    return !hasModelProperty || String(this.state.engineProperties['model'] ?? '').trim().length > 0;
  }

  get isChanged(): boolean {
    return this.isSettingsChanged || this.getEnginePropertiesDiff() !== null;
  }

  private get isSettingsChanged(): boolean {
    return this.aiSettingsResource.isChanged({
      activeEngine: this.state.activeEngineId,
      ragEnabled: this.state.ragEnabled,
      language: this.state.language || undefined,
    });
  }

  constructor(
    private readonly aiSettingsResource: AiSettingsResource,
    private readonly enginesResource: EnginesResource,
    private readonly engineSettingsResource: EngineSettingsResource,
  ) {
    this.state = observable({
      activeEngineId: '',
      ragEnabled: false,
      language: '',
      engineProperties: {},
    });
    this.loading = false;
    this.saving = false;
    this.exception = null;

    makeObservable<AiSettingsFormState, 'isSettingsChanged'>(this, {
      loading: observable.ref,
      saving: observable.ref,
      exception: observable.ref,
      engineProperties: computed,
      engines: computed,
      languageValidationError: computed,
      isValid: computed,
      isChanged: computed,
      isSettingsChanged: computed,
      setRagEnabled: action,
      setLanguage: action,
      setEngineProperty: action,
    });
  }

  setRagEnabled(value: boolean): void {
    this.state.ragEnabled = value;
  }

  setLanguage(value: string): void {
    this.state.language = value;
  }

  setEngineProperty(id: string, value: any): void {
    this.state.engineProperties[id] = value;
  }

  async setActiveEngine(engineId: string): Promise<void> {
    if (this.state.activeEngineId === engineId) {
      return;
    }

    runInAction(() => {
      this.state.activeEngineId = engineId;
    });

    await this.loadEngineProperties(engineId);
  }

  /** Recompute dependent engine properties (valid values, visibility) for current input. */
  async previewEngineProperties(): Promise<void> {
    const engineId = this.state.activeEngineId;

    if (!engineId) {
      return;
    }

    try {
      const properties = await this.engineSettingsResource.previewEngineProperties(engineId, toJS(this.state.engineProperties));
      runInAction(() => this.seedPropertiesState(properties, false));
    } catch (exception: any) {
      runInAction(() => (this.exception = exception));
    }
  }

  async load(): Promise<void> {
    this.loading = true;
    this.exception = null;
    try {
      const [settings] = await Promise.all([this.aiSettingsResource.load(), this.enginesResource.load()]);

      const engineId = settings?.activeEngine ?? this.enginesResource.data[0]?.id ?? '';

      runInAction(() => {
        this.state.activeEngineId = engineId;
        this.state.ragEnabled = settings?.ragEnabled ?? false;
        this.state.language = settings?.language ?? '';
      });

      if (engineId) {
        await this.loadEngineProperties(engineId);
      }
    } catch (exception: any) {
      runInAction(() => (this.exception = exception));
    } finally {
      runInAction(() => (this.loading = false));
    }
  }

  async save(): Promise<void> {
    if (!this.isValid) {
      return;
    }

    this.saving = true;
    this.exception = null;
    try {
      if (this.isSettingsChanged) {
        await this.aiSettingsResource.saveSettings({
          activeEngine: this.state.activeEngineId,
          ragEnabled: this.state.ragEnabled,
          language: this.state.language || undefined,
        });
      }

      const diff = this.getEnginePropertiesDiff();
      if (diff !== null) {
        await this.engineSettingsResource.saveEngineSettings(this.state.activeEngineId, diff);
      }
    } catch (exception: any) {
      runInAction(() => (this.exception = exception));
      throw exception;
    } finally {
      runInAction(() => (this.saving = false));
    }
  }

  private async loadEngineProperties(engineId: string): Promise<void> {
    try {
      await this.engineSettingsResource.load(engineId);
      const properties = this.engineSettingsResource.get(engineId) ?? [];
      runInAction(() => {
        this.state.engineProperties = {};
        this.seedPropertiesState(properties, true);
      });
    } catch (exception: any) {
      runInAction(() => (this.exception = exception));
    }
  }

  /** Fill missing state entries from property descriptors (keeps user edits when replace=false). */
  private seedPropertiesState(properties: EngineProperties, replace: boolean): void {
    for (const property of properties) {
      if (!property.id) {
        continue;
      }
      if (replace || !(property.id in this.state.engineProperties)) {
        this.state.engineProperties[property.id] = getObjectPropertyValue(property);
      }
    }
  }

  /**
   * Diff of engine properties to persist: only changed values.
   * Password-feature fields still holding the masked placeholder are not re-sent.
   * Returns null when nothing changed.
   */
  private getEnginePropertiesDiff(): Record<string, any> | null {
    const diff: Record<string, any> = {};
    let changed = false;

    for (const property of this.engineProperties) {
      const id = property.id;
      if (!id) {
        continue;
      }

      const value = this.state.engineProperties[id];
      const isPassword = property.features.includes('password');

      if (isPassword && value === SAVED_VALUE_INDICATOR) {
        continue;
      }

      if (value !== getObjectPropertyValue(property)) {
        diff[id] = value;
        changed = true;
      }
    }

    return changed ? diff : null;
  }
}
