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

import java.awt.Color;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import javax.swing.UIManager;

/**
 * Colors of the dashboard page taken from JMeter's look and feel, so the live view matches the editors around it:
 * the page, card, text, line and accent colors become the CSS custom properties of the dashboard template.
 * The sequential ramp, used for the percentiles, follows the accent; the status and series colors stay the
 * template's own, as they mean the same in every theme.
 */
final class LiveTheme {
    private LiveTheme() {
    }

    /**
     * Whether the look and feel is dark.
     *
     * @return {@code true} for a dark background
     */
    static boolean isDark() {
        return luminance(page()) < 0.5;
    }

    /**
     * The CSS custom properties of the page as a JSON object, such as {@code {"--page":"#262a32", ...}}.
     *
     * @return the properties
     */
    static String colors() {
        Color page = page();
        boolean dark = luminance(page) < 0.5;
        Color text = color("Label.foreground", dark ? Color.WHITE : Color.DARK_GRAY); // $NON-NLS-1$
        Color muted = color("Modern.mutedForeground", mix(text, page, 0.62)); // $NON-NLS-1$
        Color line = color("Modern.separatorColor", color("Component.borderColor", mix(text, page, 0.15))); // $NON-NLS-1$ // $NON-NLS-2$
        // the accent as the theme shows it on text and lines, readable on the page; Modern.accent is the button fill
        Color accent = color("Component.linkColor", // $NON-NLS-1$
                color("Modern.accent", color("Component.accentColor", new Color(0x2F6BD8)))); // $NON-NLS-1$ // $NON-NLS-2$

        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("--page", hex(page)); // $NON-NLS-1$
        vars.put("--sidebar", hex(color("Modern.explorerBackground", page))); // $NON-NLS-1$ // $NON-NLS-2$
        vars.put("--card", hex(dark ? mix(text, page, 0.035) : mix(Color.WHITE, page, 0.45))); // $NON-NLS-1$
        vars.put("--card-raised", hex(dark ? mix(text, page, 0.06) : mix(Color.WHITE, page, 0.65))); // $NON-NLS-1$
        vars.put("--inset", hex(dark ? mix(Color.BLACK, page, 0.12) : mix(Color.BLACK, page, 0.035))); // $NON-NLS-1$
        vars.put("--text", hex(text)); // $NON-NLS-1$
        vars.put("--text-2", hex(muted)); // $NON-NLS-1$
        vars.put("--text-3", hex(mix(muted, page, 0.75))); // $NON-NLS-1$
        vars.put("--line", hex(line)); // $NON-NLS-1$
        vars.put("--grid", hex(mix(line, page, 0.6))); // $NON-NLS-1$
        vars.put("--accent", hex(accent)); // $NON-NLS-1$
        vars.put("--accent-soft", String.format(Locale.ROOT, "rgba(%d, %d, %d, 0.16)", // $NON-NLS-1$ // $NON-NLS-2$
                accent.getRed(), accent.getGreen(), accent.getBlue()));
        vars.put("--ramp", String.join(",", ramp(accent, dark))); // $NON-NLS-1$ // $NON-NLS-2$

        StringBuilder json = new StringBuilder("{"); // $NON-NLS-1$
        vars.forEach((name, value) -> {
            if (json.length() > 1) {
                json.append(',');
            }
            json.append('"').append(name).append("\":\"").append(value).append('"'); // $NON-NLS-1$
        });
        return json.append('}').toString();
    }

    /**
     * Six steps of the accent, for values that grow, such as min to max: from dark to light on a dark page, from
     * light to dark on a light one, so the largest value stands out.
     */
    static String[] ramp(Color accent, boolean dark) {
        Color[] steps = dark
                ? new Color[] {mix(accent, Color.BLACK, 0.55), mix(accent, Color.BLACK, 0.72),
                        mix(accent, Color.BLACK, 0.88), accent, mix(accent, Color.WHITE, 0.6), mix(accent, Color.WHITE, 0.35)}
                : new Color[] {mix(accent, Color.WHITE, 0.35), mix(accent, Color.WHITE, 0.6),
                        mix(accent, Color.WHITE, 0.85), accent, mix(accent, Color.BLACK, 0.8), mix(accent, Color.BLACK, 0.6)};
        String[] hex = new String[steps.length];
        for (int i = 0; i < steps.length; i++) {
            hex[i] = hex(steps[i]);
        }
        return hex;
    }

    private static Color page() {
        return color("Modern.editorBackground", color("Panel.background", Color.WHITE)); // $NON-NLS-1$ // $NON-NLS-2$
    }

    private static Color color(String key, Color fallback) {
        Color c = UIManager.getColor(key);
        return c != null ? c : fallback;
    }

    /** {@code a} and {@code b} mixed; {@code ratio} is the weight of {@code a}. */
    static Color mix(Color a, Color b, double ratio) {
        return new Color(
                (int) Math.round(a.getRed() * ratio + b.getRed() * (1 - ratio)),
                (int) Math.round(a.getGreen() * ratio + b.getGreen() * (1 - ratio)),
                (int) Math.round(a.getBlue() * ratio + b.getBlue() * (1 - ratio)));
    }

    static String hex(Color c) {
        return String.format(Locale.ROOT, "#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue()); // $NON-NLS-1$
    }

    private static double luminance(Color c) {
        return (0.2126 * c.getRed() + 0.7152 * c.getGreen() + 0.0722 * c.getBlue()) / 255;
    }
}
