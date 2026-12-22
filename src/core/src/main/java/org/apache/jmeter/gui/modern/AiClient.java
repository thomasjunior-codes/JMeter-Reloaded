/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to you under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.apache.jmeter.gui.modern;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.ConnectException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Streams chat replies from the provider the user chose, over the Anthropic Messages API or the OpenAI Chat
 * Completions API, and lists the provider's models. One instance serves one request at a time.
 */
final class AiClient {
    static final String ANTHROPIC_VERSION = "2026-10-21"; // $NON-NLS-1$
    private static final String FALLBACK_BETA = "server-side-fallback-2026-07-01"; // $NON-NLS-1$
    private static final int MAX_TOKENS = 32000;
    private static final ObjectMapper JSON = new ObjectMapper();
    /** Claude models that take output_config.effort. */
    private static final List<String> EFFORT_MODELS = List.of("claude-fable-", "claude-mythos-", "claude-opus-5", // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
            "claude-sonnet-5", "claude-haiku-5", "claude-opus-4-6", "claude-opus-4-7", "claude-opus-4-8", "claude-sonnet-4-6");
    /** Claude models whose declined requests the API can retry on another model. */
    private static final List<String> FALLBACK_MODELS = List.of("claude-fable-5-2", "claude-fable-5-1", // $NON-NLS-1$ // $NON-NLS-2$
            "claude-mythos-5-2", "claude-mythos-5-1", "claude-opus-5-5", "claude-opus-5", "claude-sonnet-5-5");
    private static final HttpClient HTTP = httpClient();

    /** A turn of the conversation; {@code content} keeps a Claude reply's blocks, which must be sent back as they came. */
    record Message(boolean user, String text, JsonNode content) {
    }

    /** A reply as it streamed in. */
    static final class Reply {
        final StringBuilder text = new StringBuilder();
        ArrayNode content;
        String stopReason;

        boolean refused() {
            return "refusal".equals(stopReason); // $NON-NLS-1$
        }
    }

    /** An error the provider reported, worded for the user. */
    static final class AiException extends IOException {
        private static final long serialVersionUID = 1L;

        AiException(String message) {
            super(message);
        }
    }

    @FunctionalInterface
    interface EventHandler {
        void accept(String event, String data) throws IOException;
    }

    private final AiProvider provider;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private volatile InputStream current;
    private volatile boolean cancelled;

    AiClient(AiProvider provider, String baseUrl, String apiKey, String model) {
        this.provider = provider;
        this.baseUrl = baseUrl.replaceAll("/+$", ""); // $NON-NLS-1$ // $NON-NLS-2$
        this.apiKey = apiKey;
        this.model = model;
    }

    static AiClient fromSettings() {
        AiProvider provider = AiSettings.provider();
        return new AiClient(provider, AiSettings.baseUrl(provider), AiSettings.apiKey(provider), AiSettings.model(provider));
    }

    private static HttpClient httpClient() {
        HttpClient.Builder builder = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .followRedirects(HttpClient.Redirect.NORMAL);
        // honors the proxy JMeter was started with
        ProxySelector proxy = ProxySelector.getDefault();
        if (proxy != null) {
            builder.proxy(proxy);
        }
        return builder.build();
    }

    boolean isCancelled() {
        return cancelled;
    }

    /** Stops the request in flight; its {@link #send} ends with an exception. */
    void cancel() {
        cancelled = true;
        InputStream in = current;
        if (in != null) {
            try {
                in.close();
            } catch (IOException e) {
                // closing is all we want
            }
        }
    }

    /**
     * Sends the conversation and streams the reply.
     *
     * @param system the instructions for the model
     * @param history the conversation, ending with the user's new message
     * @param onText called with each piece of text as it arrives, on the calling thread
     * @return the whole reply
     * @throws IOException when the provider cannot be reached or reports an error
     * @throws InterruptedException when the thread is interrupted
     */
    Reply send(String system, List<Message> history, Consumer<String> onText) throws IOException, InterruptedException {
        boolean anthropic = provider.protocol() == AiProvider.Protocol.ANTHROPIC;
        HttpRequest request = anthropic ? anthropicRequest(system, history) : openAiRequest(system, history);
        HttpResponse<InputStream> response = call(request);
        try (InputStream in = response.body()) {
            current = in;
            if (response.statusCode() / 100 != 2) {
                throw new AiException(errorMessage(response.statusCode(), new String(in.readAllBytes(), StandardCharsets.UTF_8)));
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            return anthropic ? readAnthropic(reader, onText) : readOpenAi(reader, onText);
        } finally {
            current = null;
        }
    }

    /**
     * Lists the provider's models, which also checks the server and the key.
     *
     * @return the model ids, sorted
     * @throws IOException when the provider cannot be reached or reports an error
     * @throws InterruptedException when the thread is interrupted
     */
    List<String> models() throws IOException, InterruptedException {
        boolean anthropic = provider.protocol() == AiProvider.Protocol.ANTHROPIC;
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(anthropic ? "/models?limit=1000" : "/models")) // $NON-NLS-1$ // $NON-NLS-2$
                .timeout(Duration.ofSeconds(30)).GET();
        authorize(builder, anthropic);
        HttpResponse<InputStream> response = call(builder.build());
        try (InputStream in = response.body()) {
            String body = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            if (response.statusCode() / 100 != 2) {
                throw new AiException(errorMessage(response.statusCode(), body));
            }
            List<String> ids = new ArrayList<>();
            for (JsonNode item : JSON.readTree(body).path("data")) { // $NON-NLS-1$
                String id = item.path("id").asText(""); // $NON-NLS-1$ // $NON-NLS-2$
                if (!id.isEmpty()) {
                    ids.add(id.startsWith("models/") ? id.substring(7) : id); // $NON-NLS-1$
                }
            }
            ids.sort(null);
            return ids;
        }
    }

    private HttpResponse<InputStream> call(HttpRequest request) throws IOException, InterruptedException {
        try {
            return HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (ConnectException e) {
            String hint = provider == AiProvider.OLLAMA ? " Is Ollama running?" : ""; // $NON-NLS-1$ // $NON-NLS-2$
            throw new AiException("Cannot reach " + baseUrl + "." + hint); // $NON-NLS-1$ // $NON-NLS-2$
        }
    }

    private URI uri(String path) throws AiException {
        try {
            return URI.create(baseUrl + path);
        } catch (IllegalArgumentException e) {
            throw new AiException("The server address is not valid: " + baseUrl); // $NON-NLS-1$
        }
    }

    private void authorize(HttpRequest.Builder builder, boolean anthropic) {
        if (anthropic) {
            builder.header("x-api-key", apiKey); // $NON-NLS-1$
            builder.header("anthropic-version", ANTHROPIC_VERSION); // $NON-NLS-1$
        } else if (!apiKey.isEmpty()) {
            builder.header("Authorization", "Bearer " + apiKey); // $NON-NLS-1$ // $NON-NLS-2$
        }
    }

    private HttpRequest anthropicRequest(String system, List<Message> history) throws IOException {
        ObjectNode body = anthropicBody(model, system, history);
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri("/messages")) // $NON-NLS-1$
                .header("Content-Type", "application/json") // $NON-NLS-1$ // $NON-NLS-2$
                .header("Accept", "text/event-stream") // $NON-NLS-1$ // $NON-NLS-2$
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        authorize(builder, true);
        if (body.has("fallbacks")) { // $NON-NLS-1$
            builder.header("anthropic-beta", FALLBACK_BETA); // $NON-NLS-1$
        }
        return builder.build();
    }

    static ObjectNode anthropicBody(String model, String system, List<Message> history) {
        ObjectNode body = JSON.createObjectNode();
        body.put("model", model); // $NON-NLS-1$
        body.put("max_tokens", MAX_TOKENS); // $NON-NLS-1$
        body.put("stream", true); // $NON-NLS-1$
        body.put("system", system); // $NON-NLS-1$
        // caches the instructions and the conversation so far for the next turn
        body.putObject("cache_control").put("type", "ephemeral"); // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
        if (EFFORT_MODELS.stream().anyMatch(model::startsWith)) {
            body.putObject("output_config").put("effort", "high"); // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
        }
        if (FALLBACK_MODELS.contains(model)) {
            // a request the safety classifiers decline is run again on the model Anthropic recommends
            body.put("fallbacks", "default"); // $NON-NLS-1$ // $NON-NLS-2$
        }
        ArrayNode messages = body.putArray("messages"); // $NON-NLS-1$
        for (Message m : history) {
            ObjectNode node = messages.addObject();
            node.put("role", m.user() ? "user" : "assistant"); // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
            if (!m.user() && m.content() != null && m.content().size() > 0) {
                node.set("content", replayable(m.content())); // $NON-NLS-1$
            } else {
                node.put("content", m.text()); // $NON-NLS-1$
            }
        }
        return body;
    }

    /**
     * A Claude reply as it must be sent back: whole, except that after a fallback in the middle of the reply only the
     * text blocks before the last fallback block are kept.
     */
    static ArrayNode replayable(JsonNode content) {
        int boundary = -1;
        for (int i = 0; i < content.size(); i++) {
            if ("fallback".equals(content.get(i).path("type").asText())) { // $NON-NLS-1$ // $NON-NLS-2$
                boundary = i;
            }
        }
        ArrayNode blocks = JSON.createArrayNode();
        for (int i = 0; i < content.size(); i++) {
            JsonNode block = content.get(i);
            if (i < boundary && !"text".equals(block.path("type").asText())) { // $NON-NLS-1$ // $NON-NLS-2$
                continue;
            }
            blocks.add(block);
        }
        return blocks;
    }

    private HttpRequest openAiRequest(String system, List<Message> history) throws IOException {
        ObjectNode body = JSON.createObjectNode();
        body.put("model", model); // $NON-NLS-1$
        body.put("stream", true); // $NON-NLS-1$
        ArrayNode messages = body.putArray("messages"); // $NON-NLS-1$
        messages.addObject().put("role", "system").put("content", system); // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
        for (Message m : history) {
            messages.addObject().put("role", m.user() ? "user" : "assistant").put("content", m.text());
        }
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri("/chat/completions")) // $NON-NLS-1$
                .header("Content-Type", "application/json") // $NON-NLS-1$ // $NON-NLS-2$
                .header("Accept", "text/event-stream") // $NON-NLS-1$ // $NON-NLS-2$
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        authorize(builder, false);
        return builder.build();
    }

    /** Reads server-sent events: calls the handler with each event's name (or null) and its joined data lines. */
    static void readEvents(BufferedReader reader, EventHandler handler) throws IOException {
        String event = null;
        StringBuilder data = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.isEmpty()) {
                if (data.length() > 0) {
                    handler.accept(event, data.toString());
                }
                event = null;
                data.setLength(0);
            } else if (line.startsWith("event:")) { // $NON-NLS-1$
                event = line.substring(6).trim();
            } else if (line.startsWith("data:")) { // $NON-NLS-1$
                if (data.length() > 0) {
                    data.append('\n');
                }
                String value = line.substring(5);
                data.append(value.startsWith(" ") ? value.substring(1) : value); // $NON-NLS-1$
            }
        }
        if (data.length() > 0) {
            handler.accept(event, data.toString());
        }
    }

    static Reply readAnthropic(BufferedReader reader, Consumer<String> onText) throws IOException {
        Reply reply = new Reply();
        Map<Integer, ObjectNode> blocks = new TreeMap<>();
        Map<Integer, StringBuilder> texts = new TreeMap<>();
        Map<Integer, StringBuilder> thinking = new TreeMap<>();
        readEvents(reader, (event, data) -> {
            JsonNode node = JSON.readTree(data);
            int index = node.path("index").asInt(); // $NON-NLS-1$
            switch (node.path("type").asText()) { // $NON-NLS-1$
                case "content_block_start" -> { // $NON-NLS-1$
                    if (node.path("content_block") instanceof ObjectNode block) { // $NON-NLS-1$
                        blocks.put(index, block.deepCopy());
                    }
                }
                case "content_block_delta" -> { // $NON-NLS-1$
                    JsonNode delta = node.path("delta"); // $NON-NLS-1$
                    switch (delta.path("type").asText()) { // $NON-NLS-1$
                        case "text_delta" -> { // $NON-NLS-1$
                            String text = delta.path("text").asText(""); // $NON-NLS-1$ // $NON-NLS-2$
                            texts.computeIfAbsent(index, i -> new StringBuilder()).append(text);
                            reply.text.append(text);
                            onText.accept(text);
                        }
                        case "thinking_delta" -> // $NON-NLS-1$
                                thinking.computeIfAbsent(index, i -> new StringBuilder()).append(delta.path("thinking").asText(""));
                        case "signature_delta" -> { // $NON-NLS-1$
                            ObjectNode block = blocks.get(index);
                            if (block != null) {
                                block.put("signature", delta.path("signature").asText("")); // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
                            }
                        }
                        default -> {
                            // other deltas belong to features the assistant does not use
                        }
                    }
                }
                case "message_delta" -> { // $NON-NLS-1$
                    JsonNode reason = node.path("delta").path("stop_reason"); // $NON-NLS-1$ // $NON-NLS-2$
                    if (reason.isTextual()) {
                        reply.stopReason = reason.asText();
                    }
                }
                case "error" -> throw new AiException(node.path("error").path("message").asText("The provider reported an error."));
                default -> {
                    // message_start, content_block_stop, message_stop, ping
                }
            }
        });
        ArrayNode content = JSON.createArrayNode();
        for (Map.Entry<Integer, ObjectNode> entry : blocks.entrySet()) {
            ObjectNode block = entry.getValue();
            StringBuilder text = texts.get(entry.getKey());
            if (text != null) {
                block.put("text", block.path("text").asText("") + text); // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
            }
            StringBuilder thought = thinking.get(entry.getKey());
            if (thought != null) {
                block.put("thinking", block.path("thinking").asText("") + thought); // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
            }
            content.add(block);
        }
        reply.content = content;
        return reply;
    }

    static Reply readOpenAi(BufferedReader reader, Consumer<String> onText) throws IOException {
        Reply reply = new Reply();
        readEvents(reader, (event, data) -> {
            if ("[DONE]".equals(data)) { // $NON-NLS-1$
                return;
            }
            JsonNode node = JSON.readTree(data);
            if (node.has("error")) { // $NON-NLS-1$
                throw new AiException(messageOf(node, data));
            }
            JsonNode choice = node.path("choices").path(0); // $NON-NLS-1$
            JsonNode text = choice.path("delta").path("content"); // $NON-NLS-1$ // $NON-NLS-2$
            if (text.isTextual()) {
                reply.text.append(text.asText());
                onText.accept(text.asText());
            }
            JsonNode reason = choice.path("finish_reason"); // $NON-NLS-1$
            if (reason.isTextual()) {
                reply.stopReason = reason.asText();
            }
        });
        return reply;
    }

    static String errorMessage(int status, String body) {
        String message;
        try {
            JsonNode node = JSON.readTree(body);
            message = messageOf(node.isArray() && node.size() > 0 ? node.get(0) : node, body);
        } catch (IOException e) {
            message = body;
        }
        if (message == null || message.isBlank()) {
            message = "no details"; // $NON-NLS-1$
        }
        if (message.length() > 400) {
            message = message.substring(0, 400) + "..."; // $NON-NLS-1$
        }
        String hint = status == 401 || status == 403 ? " Check the API key in the assistant settings." : ""; // $NON-NLS-1$ // $NON-NLS-2$
        return "HTTP " + status + ": " + message + hint; // $NON-NLS-1$ // $NON-NLS-2$
    }

    private static String messageOf(JsonNode node, String fallback) {
        JsonNode error = node.path("error"); // $NON-NLS-1$
        if (error.isTextual()) {
            return error.asText();
        }
        String message = error.path("message").asText(null); // $NON-NLS-1$
        if (message == null) {
            message = node.path("message").asText(null); // $NON-NLS-1$
        }
        return message != null ? message : fallback;
    }
}
