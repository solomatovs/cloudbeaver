/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
package org.dmp.ai.engine.engine.openai.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.jkiss.code.NotNull;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.engine.AIEngineResponseChunk;
import org.jkiss.dbeaver.model.ai.engine.AIEngineResponseConsumer;
import org.jkiss.dbeaver.model.ai.engine.openai.OpenAiUtils;
import org.jkiss.dbeaver.model.ai.engine.openai.dto.OAIMessage;
import org.jkiss.dbeaver.model.ai.engine.openai.dto.OAIMessageContent;
import org.jkiss.dbeaver.model.ai.engine.openai.dto.OAIResponsesRequest;
import org.jkiss.dbeaver.model.ai.engine.openai.dto.OAIResponsesResponse;
import org.jkiss.dbeaver.model.ai.engine.openai.dto.OAITool;
import org.jkiss.dbeaver.model.ai.engine.openai.dto.OAIToolParameters;
import org.jkiss.dbeaver.model.ai.utils.AIHttpUtils;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.utils.RuntimeUtils;
import org.jkiss.utils.CommonUtils;

/**
 * OpenAI-compatible client that speaks the classic Chat Completions API
 * ({@code /v1/chat/completions}) instead of the Responses API. It accepts the same
 * internal {@link OAIResponsesRequest} the engine builds and re-maps it to the Chat
 * Completions wire format (messages, {@code tool_calls}, tool results, {@code tools}),
 * then translates the Chat Completions SSE stream back into the engine's
 * {@link AIEngineResponseConsumer} calls.
 * <p>
 * This is a faithful in-engine port of the external {@code cbxlate} Responses→Chat
 * proxy: with it the engine can talk to providers (e.g. Requesty) whose Responses
 * implementation drops the stream on function calls, without any external shim.
 */
public class OpenAIChatClientPro extends OpenAIClientPro {
    private static final Log log = Log.getLog(OpenAIChatClientPro.class);

    private static final Duration STREAM_TIMEOUT = Duration.ofSeconds(300);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(180);

    /** Total number of attempts, including the first one. */
    private static final int MAX_ATTEMPTS = 4;
    /** Backoff before attempt N+1; the last value is reused if it runs out. */
    private static final long[] RETRY_DELAYS_MS = {1000L, 3000L, 7000L};

    public OpenAIChatClientPro(@NotNull String baseUrl, @NotNull List<HttpRequestFilter> requestFilters) {
        super(baseUrl, requestFilters);
    }

    @NotNull
    @Override
    public OAIResponsesResponse createChatCompletion(
        @NotNull DBRProgressMonitor monitor,
        @NotNull OAIResponsesRequest completionRequest
    ) throws DBException {
        String payload = buildChatRequest(completionRequest, false);
        String responseJson = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            HttpRequest request = HttpRequest.newBuilder()
                .uri(AIHttpUtils.resolve(baseUrl, "chat/completions"))
                .POST(BodyPublishers.ofString(payload))
                .timeout(REQUEST_TIMEOUT)
                .build();
            try {
                responseJson = client.send(monitor, applyFilters(request));
                break;
            } catch (DBException e) {
                if (attempt >= MAX_ATTEMPTS || monitor.isCanceled() || !isRetryable(e)) {
                    throw e;
                }
                long delay = retryDelay(attempt);
                log.warn("AI provider request failed (attempt " + attempt + " of " + MAX_ATTEMPTS
                    + "), retrying in " + delay + "ms: " + e.getMessage());
                RuntimeUtils.pause((int) delay);
            }
        }

        JsonObject cc = JsonParser.parseString(responseJson).getAsJsonObject();

        List<OAIMessage> output = new ArrayList<>();
        JsonArray choices = cc.has("choices") ? cc.getAsJsonArray("choices") : null;
        if (choices != null && !choices.isEmpty()) {
            JsonObject message = choices.get(0).getAsJsonObject().getAsJsonObject("message");
            if (message != null) {
                if (message.has("tool_calls") && message.get("tool_calls").isJsonArray()) {
                    for (JsonElement e : message.getAsJsonArray("tool_calls")) {
                        JsonObject tc = e.getAsJsonObject();
                        JsonObject fn = tc.getAsJsonObject("function");
                        OAIMessage m = new OAIMessage();
                        m.type = OAIMessage.TYPE_FUNCTION_CALL;
                        m.status = "completed";
                        m.name = asString(fn, "name");
                        m.callId = asString(tc, "id");
                        m.arguments = CommonUtils.isEmpty(asString(fn, "arguments")) ? "{}" : asString(fn, "arguments");
                        output.add(m);
                    }
                }
                String content = asString(message, "content");
                if (!CommonUtils.isEmpty(content)) {
                    OAIMessage m = new OAIMessage();
                    m.type = OAIMessage.TYPE_MESSAGE;
                    m.role = "assistant";
                    m.status = "completed";
                    m.content = List.of(new OAIMessageContent(false, content));
                    output.add(m);
                }
            }
        }

        OAIResponsesResponse response = new OAIResponsesResponse();
        response.output = output;
        return response;
    }

    @Override
    public void createChatCompletionStream(
        @NotNull DBRProgressMonitor monitor,
        @NotNull OAIResponsesRequest completionRequest,
        @NotNull AIEngineResponseConsumer listener
    ) throws DBException {
        sendStreamAttempt(monitor, buildChatRequest(completionRequest, true), listener, 1);
    }

    /**
     * Sends one streaming attempt and, on a transient failure, reschedules itself with a backoff.
     * <p>
     * Retrying is only safe while nothing has been emitted downstream yet: a provider HTTP error is
     * detected from the status code before the body is consumed, so a retry cannot duplicate content.
     * Once the consumer has forwarded a chunk the error is reported as is.
     */
    private void sendStreamAttempt(
        @NotNull DBRProgressMonitor monitor,
        @NotNull String payload,
        @NotNull AIEngineResponseConsumer listener,
        int attempt
    ) throws DBException {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(AIHttpUtils.resolve(baseUrl, "chat/completions"))
            .POST(BodyPublishers.ofString(payload))
            .timeout(STREAM_TIMEOUT)
            .build();

        HttpRequest modifiedRequest = applyFilters(request);
        ChatStreamConsumer consumer = new ChatStreamConsumer(listener);
        // MonitoredHttpClient runs the completion handler even after the error handler, so a
        // scheduled retry has to suppress it — otherwise the block is closed before the retry answers
        AtomicBoolean retryScheduled = new AtomicBoolean();
        // flush any buffered tool calls before completeBlock, so downstream sees them
        client.sendAsync(modifiedRequest, consumer, error -> {
            // never let this handler throw: the caller only learns the stream is over through the
            // listener, so an escaping exception would hang the chat waiting for a response forever
            try {
                if (consumer.hasEmitted() || attempt >= MAX_ATTEMPTS || isCancelled(monitor) || !isRetryable(error)) {
                    listener.error(error);
                    return;
                }
                long delay = retryDelay(attempt);
                log.warn("AI provider stream failed (attempt " + attempt + " of " + MAX_ATTEMPTS
                    + "), retrying in " + delay + "ms: " + error.getMessage());
                retryScheduled.set(true);
                CompletableFuture.runAsync(
                    () -> {
                        try {
                            sendStreamAttempt(monitor, payload, listener, attempt + 1);
                        } catch (Throwable e) {
                            listener.error(e);
                        }
                    },
                    CompletableFuture.delayedExecutor(delay, TimeUnit.MILLISECONDS)
                );
            } catch (Throwable e) {
                log.error("Error handling AI provider stream failure", e);
                listener.error(error);
            }
        }, () -> {
            if (retryScheduled.get()) {
                return;
            }
            consumer.finish();
            listener.completeBlock();
        });
    }

    /** Cancellation check that never throws: it is called from async callbacks where nothing catches. */
    private static boolean isCancelled(@NotNull DBRProgressMonitor monitor) {
        try {
            return monitor.isCanceled();
        } catch (Throwable e) {
            log.debug("Cannot check monitor cancellation state: " + e.getMessage());
            return false;
        }
    }

    private static long retryDelay(int attempt) {
        return RETRY_DELAYS_MS[Math.min(attempt - 1, RETRY_DELAYS_MS.length - 1)];
    }

    /**
     * Transient provider/network failures: retryable HTTP statuses and dropped or timed out connections.
     */
    private static boolean isRetryable(@NotNull Throwable error) {
        for (Throwable e = error; e != null; e = e.getCause()) {
            if (e instanceof AIProviderHttpException providerError) {
                return providerError.isRetryable();
            }
            if (e instanceof IOException) {
                return true;
            }
            if (e.getCause() == e) {
                break;
            }
        }
        return false;
    }

    @NotNull
    @Override
    protected DBException mapHttpError(int statusCode, @NotNull String body) {
        // keep the status code and the full provider payload instead of just error.message
        log.debug("AI provider request failed: " + statusCode + ", " + body);
        return new AIProviderHttpException(statusCode, body);
    }

    // ── Responses request → Chat Completions request ──────────────────────────

    @NotNull
    private String buildChatRequest(@NotNull OAIResponsesRequest req, boolean stream) {
        JsonObject root = new JsonObject();
        root.addProperty("model", req.model);
        root.addProperty("stream", stream);
        if (req.temperature != null) {
            root.addProperty("temperature", req.temperature);
        }
        if (req.maxOutputTokens != null) {
            root.addProperty("max_tokens", req.maxOutputTokens);
        }

        JsonArray messages = new JsonArray();
        List<JsonObject> pendingToolCalls = new ArrayList<>();

        for (OAIMessage om : req.input == null ? List.<OAIMessage>of() : req.input) {
            String type = om.type == null ? OAIMessage.TYPE_MESSAGE : om.type;
            switch (type) {
                case OAIMessage.TYPE_FUNCTION_CALL -> {
                    JsonObject tc = new JsonObject();
                    tc.addProperty("id", firstNonEmpty(om.callId, om.id));
                    tc.addProperty("type", "function");
                    JsonObject fn = new JsonObject();
                    fn.addProperty("name", CommonUtils.notEmpty(om.name));
                    fn.addProperty("arguments", CommonUtils.isEmpty(om.arguments) ? "{}" : om.arguments);
                    tc.add("function", fn);
                    pendingToolCalls.add(tc);
                }
                case OAIMessage.TYPE_FUNCTION_CALL_OUTPUT -> {
                    flushToolCalls(messages, pendingToolCalls);
                    JsonObject m = new JsonObject();
                    m.addProperty("role", "tool");
                    m.addProperty("tool_call_id", firstNonEmpty(om.callId, om.id));
                    m.addProperty("content", CommonUtils.notEmpty(om.output));
                    messages.add(m);
                }
                case OAIMessage.TYPE_FUNCTION_REASONING -> {
                    // reasoning items are internal to the Responses API; drop them for Chat Completions
                }
                default -> {
                    flushToolCalls(messages, pendingToolCalls);
                    JsonObject m = new JsonObject();
                    m.addProperty("role", CommonUtils.isEmpty(om.role) ? "user" : om.role);
                    m.addProperty("content", textOf(om.content));
                    messages.add(m);
                }
            }
        }
        flushToolCalls(messages, pendingToolCalls);
        root.add("messages", messages);

        if (req.tools != null && !req.tools.isEmpty()) {
            JsonArray tools = new JsonArray();
            for (OAITool tool : req.tools) {
                if (tool.type != null && !OAITool.TYPE_FUNCTION.equals(tool.type)) {
                    continue;
                }
                JsonObject fn = new JsonObject();
                fn.addProperty("name", tool.name);
                if (!CommonUtils.isEmpty(tool.description)) {
                    fn.addProperty("description", tool.description);
                }
                fn.add("parameters", GSON.toJsonTree(tool.parameters != null ? tool.parameters : new OAIToolParameters()));
                JsonObject wrapper = new JsonObject();
                wrapper.addProperty("type", "function");
                wrapper.add("function", fn);
                tools.add(wrapper);
            }
            if (!tools.isEmpty()) {
                root.add("tools", tools);
            }
        }

        return GSON.toJson(root);
    }

    private static void flushToolCalls(@NotNull JsonArray messages, @NotNull List<JsonObject> pendingToolCalls) {
        if (pendingToolCalls.isEmpty()) {
            return;
        }
        JsonObject assistant = new JsonObject();
        assistant.addProperty("role", "assistant");
        assistant.add("content", JsonNull.INSTANCE);
        JsonArray toolCalls = new JsonArray();
        pendingToolCalls.forEach(toolCalls::add);
        assistant.add("tool_calls", toolCalls);
        messages.add(assistant);
        pendingToolCalls.clear();
    }

    @NotNull
    private static String textOf(List<OAIMessageContent> content) {
        if (content == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (OAIMessageContent c : content) {
            if (c != null && c.text != null) {
                sb.append(c.text);
            }
        }
        return sb.toString();
    }

    @NotNull
    private static String firstNonEmpty(String a, String b) {
        if (!CommonUtils.isEmpty(a)) {
            return a;
        }
        return CommonUtils.notEmpty(b);
    }

    private static String asString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) {
            return null;
        }
        return obj.get(key).getAsString();
    }

    // ── Chat Completions SSE stream → engine listener ─────────────────────────

    private static final class ChatStreamConsumer implements Consumer<String> {
        private final AIEngineResponseConsumer listener;
        private final Map<Integer, ToolAccumulator> toolCalls = new LinkedHashMap<>();
        private boolean flushed;
        private volatile boolean emitted;

        ChatStreamConsumer(@NotNull AIEngineResponseConsumer listener) {
            this.listener = listener;
        }

        @Override
        public void accept(String line) {
            if (CommonUtils.isEmptyTrimmed(line)) {
                return;
            }
            String data = line.startsWith("data:") ? line.substring("data:".length()).trim() : line.trim();
            if ("[DONE]".equals(data)) {
                return;
            }
            JsonObject chunk;
            try {
                chunk = JsonParser.parseString(data).getAsJsonObject();
            } catch (Exception e) {
                return;
            }
            if (chunk.has("error") && !chunk.get("error").isJsonNull()) {
                listener.error(new DBException("AI provider error: " + chunk.get("error")));
                return;
            }
            JsonArray choices = chunk.has("choices") ? chunk.getAsJsonArray("choices") : null;
            if (choices == null || choices.isEmpty()) {
                return;
            }
            JsonObject choice = choices.get(0).getAsJsonObject();
            JsonObject delta = choice.has("delta") ? choice.getAsJsonObject("delta") : null;
            if (delta == null) {
                return;
            }
            if (delta.has("tool_calls") && delta.get("tool_calls").isJsonArray()) {
                for (JsonElement e : delta.getAsJsonArray("tool_calls")) {
                    JsonObject tcd = e.getAsJsonObject();
                    int idx = tcd.has("index") && !tcd.get("index").isJsonNull() ? tcd.get("index").getAsInt() : 0;
                    ToolAccumulator acc = toolCalls.computeIfAbsent(idx, k -> new ToolAccumulator());
                    String id = asString(tcd, "id");
                    if (!CommonUtils.isEmpty(id)) {
                        acc.id = id;
                    }
                    if (tcd.has("function") && tcd.get("function").isJsonObject()) {
                        JsonObject fn = tcd.getAsJsonObject("function");
                        String name = asString(fn, "name");
                        if (!CommonUtils.isEmpty(name)) {
                            acc.name = name;
                        }
                        String args = asString(fn, "arguments");
                        if (args != null) {
                            acc.arguments.append(args);
                        }
                    }
                }
            }
            String reasoning = asString(delta, "reasoning_content");
            if (!CommonUtils.isEmpty(reasoning)) {
                emitted = true;
                listener.nextChunk(AIEngineResponseChunk.ofReasoning(reasoning));
            }
            String content = asString(delta, "content");
            if (!CommonUtils.isEmpty(content)) {
                emitted = true;
                listener.nextChunk(new AIEngineResponseChunk(List.of(content)));
            }
        }

        /** Whether anything was already forwarded downstream, which makes a retry unsafe. */
        boolean hasEmitted() {
            return emitted || !toolCalls.isEmpty();
        }

        /** Emit the buffered tool calls as function-call chunks. Called once, before completeBlock. */
        void finish() {
            if (flushed) {
                return;
            }
            flushed = true;
            for (ToolAccumulator acc : toolCalls.values()) {
                try {
                    OAIMessage message = new OAIMessage();
                    message.type = OAIMessage.TYPE_FUNCTION_CALL;
                    message.name = acc.name;
                    message.callId = acc.id;
                    message.arguments = acc.arguments.length() == 0 ? "{}" : acc.arguments.toString();
                    listener.nextChunk(new AIEngineResponseChunk(OpenAiUtils.createFunctionCall(message)));
                } catch (DBException e) {
                    log.error("Error building function call from chat stream", e);
                    listener.error(e);
                }
            }
        }

        private static final class ToolAccumulator {
            private String id = "";
            private String name = "";
            private final StringBuilder arguments = new StringBuilder();
        }
    }
}
