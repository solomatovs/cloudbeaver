package org.dmp.service.ai.model.inputs;

public record WebAIChatConversationInput(String promptGeneratorId, DataSourceId dataSourceId, String caption, WebAiChatCompletionSettingsInput settings) {
}
