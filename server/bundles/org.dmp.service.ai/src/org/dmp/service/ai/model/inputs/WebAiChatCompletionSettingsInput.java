package org.dmp.service.ai.model.inputs;

import org.jkiss.dbeaver.model.ai.AIDatabaseScope;

public record WebAiChatCompletionSettingsInput(Boolean metaTransferConfirmed, AIDatabaseScope scope, String[] customObjectIds, Boolean mcpEnabled) {
}
