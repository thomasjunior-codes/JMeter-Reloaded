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

/**
 * The AI services the assistant can talk to. Claude uses the Anthropic Messages API; the others offer the OpenAI
 * Chat Completions API, so one client serves them all, and "Custom" reaches any other server that speaks it.
 */
enum AiProvider {
    CLAUDE("Claude (Anthropic)", Protocol.ANTHROPIC, "https://api.anthropic.com/v1", "claude-opus-5-5", // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
            "ANTHROPIC_API_KEY", "https://platform.claude.com/"), // $NON-NLS-1$ // $NON-NLS-2$
    OPENAI("OpenAI", Protocol.OPENAI, "https://api.openai.com/v1", "", // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
            "OPENAI_API_KEY", "https://platform.openai.com/api-keys"), // $NON-NLS-1$ // $NON-NLS-2$
    GEMINI("Google Gemini", Protocol.OPENAI, "https://generativelanguage.googleapis.com/v1beta/openai", "", // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
            "GEMINI_API_KEY", "https://aistudio.google.com/apikey"), // $NON-NLS-1$ // $NON-NLS-2$
    OPENROUTER("OpenRouter", Protocol.OPENAI, "https://openrouter.ai/api/v1", "", // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
            "OPENROUTER_API_KEY", "https://openrouter.ai/keys"), // $NON-NLS-1$ // $NON-NLS-2$
    GROQ("Groq", Protocol.OPENAI, "https://api.groq.com/openai/v1", "", // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
            "GROQ_API_KEY", "https://console.groq.com/keys"), // $NON-NLS-1$ // $NON-NLS-2$
    MISTRAL("Mistral", Protocol.OPENAI, "https://api.mistral.ai/v1", "", // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
            "MISTRAL_API_KEY", "https://console.mistral.ai/api-keys"), // $NON-NLS-1$ // $NON-NLS-2$
    DEEPSEEK("DeepSeek", Protocol.OPENAI, "https://api.deepseek.com/v1", "", // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
            "DEEPSEEK_API_KEY", "https://platform.deepseek.com/api_keys"), // $NON-NLS-1$ // $NON-NLS-2$
    OLLAMA("Ollama (on this computer)", Protocol.OPENAI, "http://localhost:11434/v1", "", // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
            null, "https://ollama.com/download"), // $NON-NLS-1$
    CUSTOM("Custom (OpenAI-compatible)", Protocol.OPENAI, "http://localhost:8000/v1", "", null, null); // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$

    /** The wire protocol of a provider. */
    enum Protocol {
        ANTHROPIC, OPENAI
    }

    private final String label;
    private final Protocol protocol;
    private final String baseUrl;
    private final String defaultModel;
    private final String keyVariable;
    private final String keyPage;

    AiProvider(String label, Protocol protocol, String baseUrl, String defaultModel, String keyVariable, String keyPage) {
        this.label = label;
        this.protocol = protocol;
        this.baseUrl = baseUrl;
        this.defaultModel = defaultModel;
        this.keyVariable = keyVariable;
        this.keyPage = keyPage;
    }

    Protocol protocol() {
        return protocol;
    }

    String baseUrl() {
        return baseUrl;
    }

    String defaultModel() {
        return defaultModel;
    }

    /** @return the environment variable read for the API key, or {@code null} when the provider needs none */
    String keyVariable() {
        return keyVariable;
    }

    /** @return where to create an API key or install the server, or {@code null} */
    String keyPage() {
        return keyPage;
    }

    /** @return whether requests need an API key */
    boolean needsKey() {
        return keyVariable != null;
    }

    @Override
    public String toString() {
        return label;
    }
}
