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

import java.util.EnumMap;
import java.util.Map;
import java.util.prefs.Preferences;

/**
 * The assistant's settings: provider, model, server and API keys. Keys are kept for the session, saved in the user's
 * preferences only when the user asks to remember them, and otherwise read from the provider's environment variable.
 */
final class AiSettings {
    private static final Preferences PREFS = Preferences.userRoot().node("org/apache/jmeter/gui/modern/ai"); // $NON-NLS-1$
    private static final String PROVIDER = "provider"; // $NON-NLS-1$
    private static final String SHARE_PLAN = "share.plan"; // $NON-NLS-1$
    private static final Map<AiProvider, String> SESSION_KEYS = new EnumMap<>(AiProvider.class);

    private AiSettings() {
    }

    static AiProvider provider() {
        try {
            return AiProvider.valueOf(PREFS.get(PROVIDER, AiProvider.CLAUDE.name()));
        } catch (IllegalArgumentException e) {
            return AiProvider.CLAUDE;
        }
    }

    static void setProvider(AiProvider provider) {
        PREFS.put(PROVIDER, provider.name());
    }

    static String model(AiProvider provider) {
        return PREFS.get(provider.name() + ".model", provider.defaultModel()); // $NON-NLS-1$
    }

    static void setModel(AiProvider provider, String model) {
        PREFS.put(provider.name() + ".model", model.trim()); // $NON-NLS-1$
    }

    static String baseUrl(AiProvider provider) {
        return PREFS.get(provider.name() + ".url", provider.baseUrl()); // $NON-NLS-1$
    }

    static void setBaseUrl(AiProvider provider, String url) {
        String trimmed = url.trim().replaceAll("/+$", ""); // $NON-NLS-1$ // $NON-NLS-2$
        if (trimmed.isEmpty() || trimmed.equals(provider.baseUrl())) {
            PREFS.remove(provider.name() + ".url"); // $NON-NLS-1$
        } else {
            PREFS.put(provider.name() + ".url", trimmed); // $NON-NLS-1$
        }
    }

    /** @return the key typed this session, else the remembered one, else the environment variable's, else "" */
    static synchronized String apiKey(AiProvider provider) {
        String key = SESSION_KEYS.get(provider);
        if (key == null) {
            key = PREFS.get(provider.name() + ".key", null); // $NON-NLS-1$
        }
        if ((key == null || key.isEmpty()) && provider.keyVariable() != null) {
            key = System.getenv(provider.keyVariable());
        }
        return key == null ? "" : key.trim(); // $NON-NLS-1$
    }

    /** @return the key typed in the settings, without the environment variable's */
    static synchronized String typedKey(AiProvider provider) {
        String key = SESSION_KEYS.get(provider);
        return key != null ? key : PREFS.get(provider.name() + ".key", ""); // $NON-NLS-1$ // $NON-NLS-2$
    }

    static boolean isKeyRemembered(AiProvider provider) {
        return PREFS.get(provider.name() + ".key", null) != null; // $NON-NLS-1$
    }

    static synchronized void setApiKey(AiProvider provider, String key, boolean remember) {
        String trimmed = key.trim();
        SESSION_KEYS.put(provider, trimmed);
        if (remember && !trimmed.isEmpty()) {
            PREFS.put(provider.name() + ".key", trimmed); // $NON-NLS-1$
        } else {
            PREFS.remove(provider.name() + ".key"); // $NON-NLS-1$
        }
    }

    /** @return whether the provider can be called: it needs no key, or one is set */
    static boolean isReady(AiProvider provider) {
        return (!provider.needsKey() || !apiKey(provider).isEmpty()) && !model(provider).isBlank();
    }

    static boolean sharePlan() {
        return PREFS.getBoolean(SHARE_PLAN, true);
    }

    static void setSharePlan(boolean share) {
        PREFS.putBoolean(SHARE_PLAN, share);
    }
}
