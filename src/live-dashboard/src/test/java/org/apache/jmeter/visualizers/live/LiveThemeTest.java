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

package org.apache.jmeter.visualizers.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;

import javax.swing.UIManager;

import org.junit.jupiter.api.Test;

class LiveThemeTest {
    @Test
    void colorsFollowTheLookAndFeel() {
        UIManager.put("Modern.editorBackground", new Color(0x262A32));
        UIManager.put("Modern.accent", new Color(0x3CC9B5));
        try {
            String json = LiveTheme.colors();
            assertTrue(json.startsWith("{\"--page\":\"#262a32\","), json);
            assertTrue(json.contains("\"--accent\":\"#3cc9b5\""), json);
            assertTrue(json.contains("\"--accent-soft\":\"rgba(60, 201, 181, 0.16)\""), json);
            assertTrue(json.endsWith("}"), json);
            assertTrue(LiveTheme.isDark());
        } finally {
            UIManager.put("Modern.editorBackground", null);
            UIManager.put("Modern.accent", null);
        }
    }

    @Test
    void rampGrowsTowardsTheContrast() {
        String[] dark = LiveTheme.ramp(new Color(0x5FD4C4), true);
        assertEquals(6, dark.length);
        assertEquals("#5fd4c4", dark[3]);
        assertTrue(dark[0].compareTo(dark[5]) < 0, "dark page: from dark to light");
        String[] light = LiveTheme.ramp(new Color(0x0A6E63), false);
        assertEquals("#0a6e63", light[3]);
        assertTrue(light[0].compareTo(light[5]) > 0, "light page: from light to dark");
    }

    @Test
    void mixWeighsTheFirstColor() {
        assertEquals("#bfbfbf", LiveTheme.hex(LiveTheme.mix(Color.WHITE, Color.BLACK, 0.75)));
    }
}
