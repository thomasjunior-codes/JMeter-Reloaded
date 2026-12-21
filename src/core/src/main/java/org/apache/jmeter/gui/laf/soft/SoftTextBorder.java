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

import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;

import com.formdev.flatlaf.ui.FlatTextBorder;
import com.formdev.flatlaf.ui.FlatUIUtils;
import com.formdev.flatlaf.util.UIScale;

/**
 * Text field border that makes text fields look pressed into the surface.
 */
public class SoftTextBorder extends FlatTextBorder {
    private final SoftShadows shadows = SoftShadows.fromUIManager();
    private final int insetSize = SoftShadows.getInt("Soft.insetShadowWidth", 4); // $NON-NLS-1$

    @Override
    public void paintBorder(Component c, Graphics g, int x, int y, int width, int height) {
        super.paintBorder(c, g, x, y, width, height);
        if (shadows.enabled && c.isEnabled() && !isCellEditor(c)) {
            paintInset(shadows, g, x, y, width, height,
                    UIScale.scale((float) getFocusWidth(c)), UIScale.scale((float) getArc(c)), insetSize);
        }
    }

    static void paintInset(SoftShadows shadows, Graphics g, int x, int y, int width, int height,
            float focusWidth, float arc, int insetSize) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            FlatUIUtils.setRenderingHints(g2);
            shadows.paintInset(g2, x + focusWidth, y + focusWidth,
                    width - 2 * focusWidth, height - 2 * focusWidth, arc, UIScale.scale((float) insetSize));
        } finally {
            g2.dispose();
        }
    }
}
