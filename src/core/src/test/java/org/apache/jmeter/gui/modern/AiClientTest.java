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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

class AiClientTest {
    private static final ObjectMapper JSON = new ObjectMapper();

    private static BufferedReader stream(String... lines) {
        return new BufferedReader(new StringReader(String.join("\n", lines) + "\n"));
    }

    @Test
    void readsClaudeStreamWithThinkingAndText() throws IOException {
        List<String> pieces = new ArrayList<>();
        AiClient.Reply reply = AiClient.readAnthropic(stream(
                "event: message_start",
                "data: {\"type\":\"message_start\",\"message\":{\"id\":\"msg_1\"}}",
                "",
                "event: content_block_start",
                "data: {\"type\":\"content_block_start\",\"index\":0,\"content_block\":{\"type\":\"thinking\",\"thinking\":\"\"}}",
                "",
                "data: {\"type\":\"content_block_delta\",\"index\":0,\"delta\":{\"type\":\"thinking_delta\",\"thinking\":\"plan\"}}",
                "",
                "data: {\"type\":\"content_block_delta\",\"index\":0,\"delta\":{\"type\":\"signature_delta\",\"signature\":\"sig\"}}",
                "",
                "data: {\"type\":\"content_block_start\",\"index\":1,\"content_block\":{\"type\":\"text\",\"text\":\"\"}}",
                "",
                "event: ping",
                "data: {\"type\":\"ping\"}",
                "",
                "data: {\"type\":\"content_block_delta\",\"index\":1,\"delta\":{\"type\":\"text_delta\",\"text\":\"Hello\"}}",
                "",
                "data: {\"type\":\"content_block_delta\",\"index\":1,\"delta\":{\"type\":\"text_delta\",\"text\":\" world\"}}",
                "",
                "data: {\"type\":\"message_delta\",\"delta\":{\"stop_reason\":\"end_turn\"}}",
                "",
                "data: {\"type\":\"message_stop\"}"), pieces::add);
        assertEquals("Hello world", reply.text.toString());
        assertEquals(List.of("Hello", " world"), pieces);
        assertEquals("end_turn", reply.stopReason);
        assertEquals(2, reply.content.size());
        assertEquals("plan", reply.content.get(0).path("thinking").asText());
        assertEquals("sig", reply.content.get(0).path("signature").asText());
        assertEquals("Hello world", reply.content.get(1).path("text").asText());
        assertFalse(reply.refused());
    }

    @Test
    void reportsRefusal() throws IOException {
        AiClient.Reply reply = AiClient.readAnthropic(stream(
                "data: {\"type\":\"message_delta\",\"delta\":{\"stop_reason\":\"refusal\"}}"), s -> { });
        assertTrue(reply.refused());
    }

    @Test
    void streamErrorBecomesException() {
        AiClient.AiException e = assertThrows(AiClient.AiException.class, () -> AiClient.readAnthropic(stream(
                "event: error",
                "data: {\"type\":\"error\",\"error\":{\"type\":\"overloaded_error\",\"message\":\"Overloaded\"}}"), s -> { }));
        assertEquals("Overloaded", e.getMessage());
    }

    @Test
    void readsOpenAiStream() throws IOException {
        StringBuilder seen = new StringBuilder();
        AiClient.Reply reply = AiClient.readOpenAi(stream(
                "data: {\"choices\":[{\"delta\":{\"role\":\"assistant\"}}]}",
                "",
                "data: {\"choices\":[{\"delta\":{\"content\":\"Hi\"}}]}",
                "",
                "data: {\"choices\":[{\"delta\":{\"content\":\" there\"},\"finish_reason\":\"stop\"}]}",
                "",
                "data: [DONE]"), seen::append);
        assertEquals("Hi there", reply.text.toString());
        assertEquals("Hi there", seen.toString());
        assertEquals("stop", reply.stopReason);
    }

    @Test
    void joinsMultiLineData() throws IOException {
        List<String> data = new ArrayList<>();
        AiClient.readEvents(stream("event: x", "data: one", "data: two", "", ": comment", "data:three"),
                (event, d) -> data.add(event + "=" + d));
        assertEquals(List.of("x=one\ntwo", "null=three"), data);
    }

    @Test
    void replaysWholeReplyWithoutFallback() throws IOException {
        JsonNode content = JSON.readTree("[{\"type\":\"thinking\",\"thinking\":\"\",\"signature\":\"s\"},{\"type\":\"text\",\"text\":\"a\"}]");
        assertEquals(content, AiClient.replayable(content));
    }

    @Test
    void dropsThinkingBeforeFallbackBlock() throws IOException {
        JsonNode content = JSON.readTree("[{\"type\":\"thinking\",\"thinking\":\"\",\"signature\":\"s\"},"
                + "{\"type\":\"text\",\"text\":\"partial\"},{\"type\":\"fallback\",\"model\":\"claude-opus-4-8\"},"
                + "{\"type\":\"thinking\",\"thinking\":\"\",\"signature\":\"t\"},{\"type\":\"text\",\"text\":\"rest\"}]");
        ArrayNode replay = AiClient.replayable(content);
        assertEquals(4, replay.size());
        assertEquals("text", replay.get(0).path("type").asText());
        assertEquals("fallback", replay.get(1).path("type").asText());
        assertEquals("thinking", replay.get(2).path("type").asText());
    }

    @Test
    void claudeBodyUsesFallbacksAndReplaysContent() throws IOException {
        JsonNode blocks = JSON.readTree("[{\"type\":\"text\",\"text\":\"reply\"}]");
        ObjectNode body = AiClient.anthropicBody("claude-opus-5-5", "system", List.of(
                new AiClient.Message(true, "hi", null),
                new AiClient.Message(false, "reply", blocks),
                new AiClient.Message(true, "more", null)));
        assertEquals("default", body.path("fallbacks").asText());
        assertEquals("high", body.path("output_config").path("effort").asText());
        assertFalse(body.has("thinking"));
        assertFalse(body.has("temperature"));
        assertEquals(blocks, body.path("messages").get(1).path("content"));
        assertEquals("more", body.path("messages").get(2).path("content").asText());
    }

    @Test
    void claudeBodyLeavesOutFallbacksForHaiku() {
        ObjectNode body = AiClient.anthropicBody("claude-haiku-5-5", "system", List.of(new AiClient.Message(true, "hi", null)));
        assertFalse(body.has("fallbacks"));
    }

    @Test
    void errorMessageReadsBothShapes() {
        assertEquals("HTTP 401: invalid x-api-key Check the API key in the assistant settings.",
                AiClient.errorMessage(401, "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\",\"message\":\"invalid x-api-key\"}}"));
        assertEquals("HTTP 404: model not found",
                AiClient.errorMessage(404, "{\"error\":{\"message\":\"model not found\",\"type\":\"invalid_request_error\"}}"));
        assertEquals("HTTP 400: bad", AiClient.errorMessage(400, "[{\"error\":{\"code\":400,\"message\":\"bad\"}}]"));
        assertEquals("HTTP 502: Bad Gateway", AiClient.errorMessage(502, "Bad Gateway"));
    }
}
