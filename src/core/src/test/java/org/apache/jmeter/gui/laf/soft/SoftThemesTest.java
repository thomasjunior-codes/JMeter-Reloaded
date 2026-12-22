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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;

import javax.swing.LookAndFeel;
import javax.swing.UIDefaults;

import org.junit.jupiter.api.Test;

class SoftThemesTest {

    private static Color hex(String value) {
        return Color.decode(value);
    }

    private static UIDefaults defaults(LookAndFeel laf) {
        UIDefaults defaults = laf.getDefaults();
        assertNotNull(defaults, () -> laf.getName() + " defaults");
        return defaults;
    }

    @Test
    void lightThemeHasSoftShadowsAndAccent() {
        UIDefaults defaults = defaults(new SoftLightLaf());
        assertEquals(hex("#E4E9F0"), new Color(defaults.getColor("Panel.background").getRGB()), "Panel.background");
        assertTrue(defaults.getBoolean("Soft.shadowsEnabled"), "Soft.shadowsEnabled");
        assertNotNull(defaults.getColor("Soft.shadowDarkColor"), "Soft.shadowDarkColor");
        assertNotNull(defaults.getColor("Soft.shadowLightColor"), "Soft.shadowLightColor");
        assertEquals(hex(SoftThemes.getAccent().getFill()),
                new Color(defaults.getColor("Button.default.background").getRGB()), "Button.default.background");
    }

    @Test
    void darkThemeIsDark() {
        SoftDarkLaf laf = new SoftDarkLaf();
        assertTrue(laf.isDark(), "Soft Dark must report a dark look and feel");
        UIDefaults defaults = defaults(laf);
        assertEquals(hex("#262A32"), new Color(defaults.getColor("Panel.background").getRGB()), "Panel.background");
        assertTrue(defaults.getBoolean("Soft.shadowsEnabled"), "Soft.shadowsEnabled");
    }

    @Test
    void highContrastUsesOutlinesInsteadOfShadows() {
        SoftHighContrastLaf laf = new SoftHighContrastLaf();
        assertTrue(laf.isDark(), "Soft High Contrast must report a dark look and feel");
        UIDefaults defaults = defaults(laf);
        assertFalse(defaults.getBoolean("Soft.shadowsEnabled"), "Soft.shadowsEnabled");
        assertNotNull(defaults.getColor("Soft.cardOutlineColor"), "Soft.cardOutlineColor");
        assertEquals(hex(SoftThemes.getAccent().getDarkText()),
                new Color(defaults.getColor("Button.default.background").getRGB()), "Button.default.background");
    }

    @Test
    void commonShapesAreLoaded() {
        UIDefaults defaults = defaults(new SoftLightLaf());
        assertEquals(14, defaults.getInt("Button.arc"), "Button.arc from SoftCommon.properties");
        assertEquals(16, defaults.getInt("Soft.cardArc"), "Soft.cardArc from SoftCommon.properties");
    }

    @Test
    void softBordersAreInstalled() {
        UIDefaults defaults = defaults(new SoftLightLaf());
        assertInstanceOf(SoftButtonBorder.class, defaults.getBorder("Button.border"));
        assertInstanceOf(SoftTextBorder.class, defaults.getBorder("TextField.border"));
        assertInstanceOf(SoftRoundBorder.class, defaults.getBorder("ComboBox.border"));
        assertInstanceOf(SoftCardBorder.class, defaults.getBorder("TitledBorder.border"));
    }

    @Test
    void lookAndFeelsAreRecognized() {
        assertEquals(6, SoftThemes.getLookAndFeels().size());
        assertEquals(SoftThemes.DARK_LAF_CLASS, SoftThemes.DEFAULT_LAF_CLASS, "Soft Dark is the default");
        assertEquals(SoftAccent.TEAL, SoftThemes.DEFAULT_ACCENT, "teal is the default accent");
        assertTrue(SoftThemes.isSoftLaf(SoftThemes.DEFAULT_LAF_CLASS));
        assertTrue(SoftThemes.isSoftLaf(SoftThemes.DARK_TEAL_LAF_CLASS));
        assertFalse(SoftThemes.isSoftLaf("com.github.weisj.darklaf.DarkLaf"));
    }

    @Test
    void darkVariantsKeepSoftDarkShapesWithTheirOwnSurfaces() {
        assertEquals(hex("#141416"), new Color(defaults(new SoftFullDarkLaf()).getColor("Panel.background").getRGB()), "Full Dark");
        assertEquals(hex("#2A231E"), new Color(defaults(new SoftWarmBrownLaf()).getColor("Panel.background").getRGB()), "Warm Brown");
        UIDefaults teal = defaults(new SoftDarkTealLaf());
        assertEquals(hex("#182A2C"), new Color(teal.getColor("Panel.background").getRGB()), "Dark Teal");
        assertTrue(teal.getBoolean("Soft.shadowsEnabled"), "Soft.shadowsEnabled");
        assertEquals(30, teal.getInt("Modern.tableRowHeight"), "Modern.tableRowHeight");
    }

    @Test
    void accentIdsRoundTrip() {
        for (SoftAccent accent : SoftAccent.values()) {
            assertEquals(accent, SoftAccent.fromId(accent.getId().toUpperCase(java.util.Locale.ROOT), null));
        }
        assertEquals(SoftAccent.TEAL, SoftAccent.fromId("unknown", SoftAccent.TEAL));
        assertEquals(SoftAccent.TEAL, SoftAccent.fromId(null, SoftAccent.TEAL));
    }
}
