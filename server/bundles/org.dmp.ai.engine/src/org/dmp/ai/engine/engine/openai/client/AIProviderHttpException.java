/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
package org.dmp.ai.engine.engine.openai.client;

import org.jkiss.code.NotNull;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.utils.AIHttpUtils;
import org.jkiss.utils.CommonUtils;

/**
 * An HTTP error returned by the AI provider, carrying the original status code and response body.
 * <p>
 * The stock {@code OpenAiClientBase#mapHttpError} keeps only the parsed {@code error.message} and drops
 * the status code together with every other field the provider sent (e.g. Requesty's {@code origin}),
 * which makes it impossible to tell a routing failure from a model failure by looking at the chat.
 * This exception renders the whole payload so the user sees exactly what came back over the wire.
 */
public class AIProviderHttpException extends DBException {
    private static final int MAX_BODY_LENGTH = 4000;

    private final int statusCode;
    private final String responseBody;

    public AIProviderHttpException(int statusCode, @NotNull String responseBody) {
        super(buildMessage(statusCode, responseBody));
        this.statusCode = statusCode;
        this.responseBody = responseBody;
    }

    public int getStatusCode() {
        return statusCode;
    }

    @NotNull
    public String getResponseBody() {
        return responseBody;
    }

    /**
     * Transient failures worth retrying: rate limits, gateway/router hiccups and upstream stream drops.
     */
    public boolean isRetryable() {
        return switch (statusCode) {
            case 408, 409, 425, 429, 500, 502, 503, 504 -> true;
            default -> false;
        };
    }

    @NotNull
    private static String buildMessage(int statusCode, @NotNull String responseBody) {
        String parsed = CommonUtils.notEmpty(AIHttpUtils.parseOpenAIStyleErrorMessage(responseBody)).strip();
        String raw = responseBody.strip();

        StringBuilder message = new StringBuilder("AI provider request failed (HTTP ").append(statusCode).append(")");
        if (!parsed.isEmpty()) {
            message.append(": ").append(parsed);
        }
        // parseOpenAIStyleErrorMessage falls back to the whole body when it is not an OpenAI-style error
        if (!raw.isEmpty() && !raw.equals(parsed)) {
            message.append("\nProvider response: ").append(truncate(raw));
        }
        return message.toString();
    }

    @NotNull
    private static String truncate(@NotNull String body) {
        if (body.length() <= MAX_BODY_LENGTH) {
            return body;
        }
        return body.substring(0, MAX_BODY_LENGTH) + "… (" + body.length() + " bytes total)";
    }
}
