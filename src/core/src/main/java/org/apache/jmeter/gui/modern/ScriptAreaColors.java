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

import org.apiguardian.api.API;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.RSyntaxUtilities;
import org.fife.ui.rtextarea.Gutter;

/**
 * Gives script and body editors the surfaces of the Soft themes: line numbers on the background of the text, and a
 * faint band on the current line, instead of the white, yellow and gray ones of the syntax themes.
 */
@API(since = "6.0", status = API.Status.INTERNAL)
public final class ScriptAreaColors {
    private ScriptAreaColors() {
    }

    /**
     * Applies the colors, if the current look and feel is a Soft theme.
     *
     * @param area the text area, after its syntax theme was applied
     */
    public static void apply(RSyntaxTextArea area) {
        if (UIManager.getColor("Modern.editorBackground") == null) { // $NON-NLS-1$
            return;
        }
        Color background = area.getBackground();
        area.setCurrentLineHighlightColor(ModernColors.mix(ModernColors.foreground(), background, 0.06f));
        area.setCaretColor(ModernColors.foreground());
        Gutter gutter = RSyntaxUtilities.getGutter(area);
        if (gutter != null) {
            gutter.setBackground(background);
            gutter.setBorderColor(ModernColors.separator());
            gutter.setLineNumberColor(ModernColors.muted());
            gutter.setFoldBackground(background);
            gutter.setFoldIndicatorForeground(ModernColors.muted());
        }
    }
}
