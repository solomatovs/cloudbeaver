/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
package org.dmp.ai.engine.engine.openai;

import java.util.List;
import org.dmp.ai.engine.engine.openai.client.OpenAIChatClientPro;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.engine.openai.OpenAIClientResponses;
import org.jkiss.dbeaver.model.ai.engine.openai.OpenAIRequestFilter;

/**
 * OpenAI-compatible engine that talks the classic Chat Completions API directly,
 * instead of the Responses API used by {@link OpenAIEnginePro}. Registered as a
 * separate, selectable engine ("OpenAI (Chat Completions)") so it can be chosen for
 * providers (e.g. Requesty) whose Responses streaming breaks on function calls —
 * removing the need for the external cbxlate proxy. Reuses {@link OpenAIPropertiesPro}
 * (same {@code gpt.*} keys) and all of {@link OpenAIEnginePro}'s audio/embedding support;
 * only the underlying client differs.
 */
public class OpenAIChatEnginePro<PROPERTIES extends OpenAIBaseProProperties> extends OpenAIEnginePro<PROPERTIES> {
    public OpenAIChatEnginePro(PROPERTIES properties) {
        super(properties);
    }

    @Override
    protected OpenAIClientResponses createClient() throws DBException {
        String token = ((OpenAIBaseProProperties) this.properties).getToken();
        if (token == null || token.isEmpty()) {
            throw new DBException("OpenAI API token is not set");
        }
        String baseUrl = ((OpenAIBaseProProperties) this.properties).getBaseUrl();
        if (baseUrl == null || baseUrl.isEmpty()) {
            baseUrl = "https://api.openai.com/v1/";
        }
        return new OpenAIChatClientPro(baseUrl, List.of(new OpenAIRequestFilter(token)));
    }
}
