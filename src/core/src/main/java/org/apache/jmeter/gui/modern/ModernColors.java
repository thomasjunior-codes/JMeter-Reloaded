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

import java.awt.Color;

import javax.swing.UIManager;

import org.apache.jmeter.gui.action.LookAndFeelCommand;

/**
 * Colors of the modern window. The Soft themes define them as {@code Modern.*} UI defaults; any other look and
 * feel gets values derived from its own panel and label colors, so the window stays usable with classic themes.
 */
final class ModernColors {
    static final String BLUE = "Modern.blue"; // $NON-NLS-1$
    static final String GREEN = "Modern.green"; // $NON-NLS-1$
    static final String AMBER = "Modern.amber"; // $NON-NLS-1$
    static final String VIOLET = "Modern.violet"; // $NON-NLS-1$
    static final String TEAL = "Modern.teal"; // $NON-NLS-1$
    static final String RED = "Modern.red"; // $NON-NLS-1$
    static final String ORANGE = "Modern.orange"; // $NON-NLS-1$

    private ModernColors() {
    }

    static boolean isDark() {
        return LookAndFeelCommand.isDark();
    }

    /** Background of the title bar, the tool rail and the status bar. */
    static Color chrome() {
        return lookup("Modern.chromeBackground", shade(panel(), isDark() ? -0.18f : -0.06f)); // $NON-NLS-1$
    }

    /** Background of the explorer panel and of the editor tab strip. */
    static Color explorer() {
        return lookup("Modern.explorerBackground", shade(panel(), isDark() ? -0.08f : 0.03f)); // $NON-NLS-1$
    }

    /** Background behind the element editors. */
    static Color editor() {
        return lookup("Modern.editorBackground", panel()); // $NON-NLS-1$
    }

    static Color separator() {
        Color c = UIManager.getColor("Modern.separatorColor"); // $NON-NLS-1$
        if (c == null) {
            c = UIManager.getColor("Component.borderColor"); // $NON-NLS-1$
        }
        return c != null ? c : mix(foreground(), panel(), 0.15f);
    }

    static Color hover() {
        return lookup("Modern.hoverBackground", mix(foreground(), explorer(), 0.07f)); // $NON-NLS-1$
    }

    static Color foreground() {
        return lookup("Label.foreground", Color.DARK_GRAY); // $NON-NLS-1$
    }

    static Color muted() {
        return lookup("Modern.mutedForeground", mix(foreground(), panel(), 0.62f)); // $NON-NLS-1$
    }

    static Color accent() {
        Color c = UIManager.getColor("Modern.accent"); // $NON-NLS-1$
        if (c == null) {
            c = UIManager.getColor("Component.accentColor"); // $NON-NLS-1$
        }
        if (c == null) {
            c = UIManager.getColor("Tree.selectionBackground"); // $NON-NLS-1$
        }
        return c != null ? c : new Color(0x3466D6);
    }

    /** One of the palette colors ({@link #BLUE}, {@link #GREEN}, ...), readable on the current theme. */
    static Color palette(String key) {
        Color c = UIManager.getColor(key);
        if (c != null) {
            return c;
        }
        boolean dark = isDark();
        return switch (key) {
            case GREEN -> new Color(dark ? 0x4CC38A : 0x1E8A55);
            case AMBER -> new Color(dark ? 0xE3B341 : 0xA86B00);
            case VIOLET -> new Color(dark ? 0xA78BFA : 0x6D4FD6);
            case TEAL -> new Color(dark ? 0x3CC9B5 : 0x0B7A6E);
            case RED -> new Color(dark ? 0xF2777A : 0xC93A3F);
            case ORANGE -> new Color(dark ? 0xF5A25D : 0xB85A0B);
            default -> new Color(dark ? 0x6EA0FF : 0x2F6BD8);
        };
    }

    static Color panel() {
        return lookup("Panel.background", Color.LIGHT_GRAY); // $NON-NLS-1$
    }

    static Color lookup(String key, Color fallback) {
        Color c = UIManager.getColor(key);
        return c != null ? c : fallback;
    }

    /** Mixes {@code a} into {@code b}: {@code ratio} 1 gives {@code a}, 0 gives {@code b}. */
    static Color mix(Color a, Color b, float ratio) {
        float r = Math.max(0f, Math.min(1f, ratio));
        return new Color(
                Math.round(a.getRed() * r + b.getRed() * (1 - r)),
                Math.round(a.getGreen() * r + b.getGreen() * (1 - r)),
                Math.round(a.getBlue() * r + b.getBlue() * (1 - r)));
    }

    /** Lightens ({@code amount} &gt; 0) or darkens ({@code amount} &lt; 0) a color. */
    static Color shade(Color c, float amount) {
        return amount >= 0 ? mix(Color.WHITE, c, amount) : mix(Color.BLACK, c, -amount);
    }

    static Color withAlpha(Color c, int alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
    }
}
