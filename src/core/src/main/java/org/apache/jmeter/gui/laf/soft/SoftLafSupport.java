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

package org.apache.jmeter.gui.laf.soft;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

import javax.swing.UIDefaults;

/**
 * Defaults shared by the three Soft UI look and feels.
 * <p>
 * Each look and feel loads, in order:
 * <ol>
 *     <li>FlatLaf's own properties, then its own {@code Soft*Laf.properties} (colors and shadow tones)</li>
 *     <li>{@code SoftCommon.properties} (shape: arcs, insets, row heights)</li>
 *     <li>the accent color variables</li>
 *     <li>FlatLaf global extra defaults, if an application set any</li>
 * </ol>
 * The neumorphic borders are installed from code, so they do not depend on class loading by name.
 */
final class SoftLafSupport {
    enum Variant {
        LIGHT, DARK, HIGH_CONTRAST
    }

    private static final String COMMON_PROPERTIES = "SoftCommon.properties"; // $NON-NLS-1$

    private SoftLafSupport() {
    }

    static Properties additionalDefaults(Variant variant, Properties base) {
        Properties properties = new Properties();
        try (InputStream in = SoftLafSupport.class.getResourceAsStream(COMMON_PROPERTIES)) {
            if (in != null) {
                properties.load(in);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to load " + COMMON_PROPERTIES, e);
        }
        putAccent(properties, variant, SoftThemes.getAccent());
        if (base != null) {
            properties.putAll(base);
        }
        return properties;
    }

    private static void putAccent(Properties properties, Variant variant, SoftAccent accent) {
        // High contrast: bright accent fill with dark text on it (FlatLaf picks the contrasting text)
        String fill = variant == Variant.HIGH_CONTRAST ? accent.getDarkText() : accent.getFill();
        String text = variant == Variant.LIGHT ? accent.getLightText() : accent.getDarkText();
        properties.put("@accentColor", fill); // $NON-NLS-1$
        properties.put("@softAccentText", text); // $NON-NLS-1$
        // Accent-colored text and lines must stay readable on the theme background
        properties.put("@accentLinkColor", text); // $NON-NLS-1$
        properties.put("@accentFocusColor", text); // $NON-NLS-1$
        properties.put("@accentUnderlineColor", text); // $NON-NLS-1$
    }

    static void installDefaults(UIDefaults defaults) {
        defaults.put("Button.border", (UIDefaults.LazyValue) t -> new SoftButtonBorder()); // $NON-NLS-1$
        defaults.put("ToggleButton.border", (UIDefaults.LazyValue) t -> new SoftButtonBorder()); // $NON-NLS-1$
        defaults.put("TextField.border", (UIDefaults.LazyValue) t -> new SoftTextBorder()); // $NON-NLS-1$
        defaults.put("FormattedTextField.border", (UIDefaults.LazyValue) t -> new SoftTextBorder()); // $NON-NLS-1$
        defaults.put("PasswordField.border", (UIDefaults.LazyValue) t -> new SoftTextBorder()); // $NON-NLS-1$
        defaults.put("ComboBox.border", (UIDefaults.LazyValue) t -> new SoftRoundBorder()); // $NON-NLS-1$
        defaults.put("Spinner.border", (UIDefaults.LazyValue) t -> new SoftRoundBorder()); // $NON-NLS-1$
        // Titled panels become raised cards, with the title above the card
        defaults.put("TitledBorder.border", (UIDefaults.LazyValue) t -> new SoftCardBorder()); // $NON-NLS-1$
        defaults.put("TitledBorder.position", "ABOVE_TOP"); // $NON-NLS-1$ $NON-NLS-2$
    }
}
