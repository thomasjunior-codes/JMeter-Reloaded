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

import java.util.Arrays;
import java.util.List;
import java.util.prefs.Preferences;

import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import javax.swing.UIManager.LookAndFeelInfo;

import org.apache.jmeter.util.JMeterUtils;
import org.apiguardian.api.API;

/**
 * Entry point for the Soft UI (neumorphic) look and feels built on top of FlatLaf.
 * <p>
 * Properties:
 * <ul>
 *     <li>{@code jmeter.laf.accent}: default accent color ({@code blue}, {@code violet}, {@code teal}
 *     or {@code orange}); a choice made in the Options menu takes precedence</li>
 *     <li>{@code jmeter.laf.classic_themes}: when {@code true}, the Options &gt; Look and Feel menu also lists
 *     the classic Darklaf and Swing look and feels</li>
 * </ul>
 */
@API(since = "6.0", status = API.Status.EXPERIMENTAL)
public final class SoftThemes {
    /** Class name of the Soft Light look and feel. */
    public static final String LIGHT_LAF_CLASS = SoftLightLaf.class.getName();
    /** Class name of the Soft Dark look and feel. */
    public static final String DARK_LAF_CLASS = SoftDarkLaf.class.getName();
    /** Class name of the Soft High Contrast look and feel. */
    public static final String HIGH_CONTRAST_LAF_CLASS = SoftHighContrastLaf.class.getName();
    /** Class name of the Full Dark look and feel. */
    public static final String FULL_DARK_LAF_CLASS = SoftFullDarkLaf.class.getName();
    /** Class name of the Warm Brown look and feel. */
    public static final String WARM_BROWN_LAF_CLASS = SoftWarmBrownLaf.class.getName();
    /** Class name of the Dark Teal look and feel. */
    public static final String DARK_TEAL_LAF_CLASS = SoftDarkTealLaf.class.getName();
    /** Look and feel used when nothing else is configured. */
    public static final String DEFAULT_LAF_CLASS = DARK_LAF_CLASS;
    /** Accent used when nothing else is configured. */
    public static final SoftAccent DEFAULT_ACCENT = SoftAccent.TEAL;

    private static final String ACCENT_PROPERTY = "jmeter.laf.accent"; // $NON-NLS-1$
    private static final String CLASSIC_THEMES_PROPERTY = "jmeter.laf.classic_themes"; // $NON-NLS-1$
    private static final String ACCENT_PREFS_KEY = "soft.accent"; // $NON-NLS-1$
    private static final String FLATLAF_NATIVE_LIBRARY = "flatlaf.useNativeLibrary"; // $NON-NLS-1$

    private static final Preferences PREFS = Preferences.userNodeForPackage(SoftThemes.class);
    // Note: Windows user preferences are stored relative to: HKEY_CURRENT_USER\Software\JavaSoft\Prefs

    private static final List<LookAndFeelInfo> LOOK_AND_FEELS = Arrays.asList(
            new LookAndFeelInfo(SoftLightLaf.NAME, LIGHT_LAF_CLASS),
            new LookAndFeelInfo(SoftDarkLaf.NAME, DARK_LAF_CLASS),
            new LookAndFeelInfo(SoftFullDarkLaf.NAME, FULL_DARK_LAF_CLASS),
            new LookAndFeelInfo(SoftWarmBrownLaf.NAME, WARM_BROWN_LAF_CLASS),
            new LookAndFeelInfo(SoftDarkTealLaf.NAME, DARK_TEAL_LAF_CLASS),
            new LookAndFeelInfo(SoftHighContrastLaf.NAME, HIGH_CONTRAST_LAF_CLASS)
    );

    private static boolean installed;

    private SoftThemes() {
    }

    /**
     * @return the Soft UI look and feels, in menu order
     */
    public static List<LookAndFeelInfo> getLookAndFeels() {
        return LOOK_AND_FEELS;
    }

    /**
     * Registers the Soft UI look and feels with {@link UIManager}. Calling it more than once is harmless.
     */
    public static synchronized void install() {
        if (installed) {
            return;
        }
        installed = true;
        // Like darklaf.allowNativeCode, FlatLaf native code (custom window decorations) is opt-in:
        // pass -Dflatlaf.useNativeLibrary=true to enable it.
        if (System.getProperty(FLATLAF_NATIVE_LIBRARY) == null) {
            System.setProperty(FLATLAF_NATIVE_LIBRARY, "false"); // $NON-NLS-1$
        }
        for (LookAndFeelInfo info : LOOK_AND_FEELS) {
            UIManager.installLookAndFeel(info);
        }
    }

    /**
     * @param className look and feel class name
     * @return true if the class name is one of the Soft UI look and feels
     */
    public static boolean isSoftLaf(String className) {
        for (LookAndFeelInfo info : LOOK_AND_FEELS) {
            if (info.getClassName().equals(className)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return true if the current look and feel is one of the Soft UI look and feels
     */
    public static boolean isSoftLafActive() {
        LookAndFeel laf = UIManager.getLookAndFeel();
        return laf != null && isSoftLaf(laf.getClass().getName());
    }

    /**
     * @return true if the classic (non-Soft UI) look and feels should be listed in the menu
     */
    public static boolean showClassicThemes() {
        return JMeterUtils.getPropDefault(CLASSIC_THEMES_PROPERTY, false);
    }

    /**
     * Returns the accent chosen by the user, then the one from {@code jmeter.laf.accent}, then teal.
     * @return the accent color to use
     */
    public static SoftAccent getAccent() {
        SoftAccent configured = SoftAccent.fromId(
                JMeterUtils.getPropDefault(ACCENT_PROPERTY, null), DEFAULT_ACCENT);
        return SoftAccent.fromId(PREFS.get(ACCENT_PREFS_KEY, null), configured);
    }

    /**
     * Stores the accent in the user preferences. The new accent applies the next time a Soft UI look and feel
     * is installed.
     * @param accent accent color
     */
    public static void setAccent(SoftAccent accent) {
        PREFS.put(ACCENT_PREFS_KEY, accent.getId());
    }
}
