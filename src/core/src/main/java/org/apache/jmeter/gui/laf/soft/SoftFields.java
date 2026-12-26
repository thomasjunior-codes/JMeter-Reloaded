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

import java.awt.Color;
import java.util.function.Consumer;

import javax.swing.UIManager;

/**
 * Look shared by text fields, combo boxes and spinners.
 */
final class SoftFields {
    /**
     * Lines of a field.
     *
     * @param border color of the outline
     * @param focus color of the ring around the focused field
     * @param focusWidth width of that ring, before scaling
     */
    record Style(Color border, Color focus, int focusWidth) {
    }

    private SoftFields() {
    }

    /** Passes on the look of fields, unless the theme draws solid outlines instead (high contrast). */
    static void style(Consumer<Style> field) {
        Color border = UIManager.getColor("Soft.fieldBorderColor"); // $NON-NLS-1$
        Color focus = UIManager.getColor("Soft.fieldFocusColor"); // $NON-NLS-1$
        if (border != null && focus != null && SoftShadows.fromUIManager().enabled) {
            field.accept(new Style(border, focus, SoftShadows.getInt("Soft.fieldFocusWidth", 2))); // $NON-NLS-1$
        }
    }
}
