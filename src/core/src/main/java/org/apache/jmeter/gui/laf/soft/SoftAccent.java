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

import java.util.Locale;

import org.apiguardian.api.API;

/**
 * Accent colors available for the Soft UI themes.
 * <p>
 * Every accent has three shades, chosen so that text keeps a contrast ratio of at least 4.5:1:
 * <ul>
 *     <li>{@code fill}: background of default buttons, selections and switches (white text on top)</li>
 *     <li>{@code lightText}: accent-colored text on the light theme background</li>
 *     <li>{@code darkText}: accent-colored text on dark backgrounds; also the fill in the high contrast theme</li>
 * </ul>
 */
@API(since = "6.0", status = API.Status.EXPERIMENTAL)
public enum SoftAccent {
    BLUE("#3466D6", "#2D5BC4", "#8EB1FF"),
    VIOLET("#6B4FD6", "#5F43C9", "#B9A6FF"),
    TEAL("#0B7A6E", "#0A6E63", "#5FD4C4"),
    ORANGE("#B4520C", "#A64B0B", "#FFAE6B");

    private final String fill;
    private final String lightText;
    private final String darkText;

    SoftAccent(String fill, String lightText, String darkText) {
        this.fill = fill;
        this.lightText = lightText;
        this.darkText = darkText;
    }

    /**
     * @return the identifier used in properties and preferences, for instance {@code blue}
     */
    public String getId() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * @return the key of the localized accent name in the JMeter resource bundle
     */
    public String getResourceKey() {
        return "laf_accent_" + getId(); // $NON-NLS-1$
    }

    public String getFill() {
        return fill;
    }

    public String getLightText() {
        return lightText;
    }

    public String getDarkText() {
        return darkText;
    }

    /**
     * Finds the accent with the given id, ignoring case.
     * @param id accent id, for instance {@code teal}
     * @param defaultAccent accent to return when id is null or unknown
     * @return the accent
     */
    public static SoftAccent fromId(String id, SoftAccent defaultAccent) {
        if (id == null) {
            return defaultAccent;
        }
        for (SoftAccent accent : values()) {
            if (accent.getId().equalsIgnoreCase(id.trim())) {
                return accent;
            }
        }
        return defaultAccent;
    }
}
