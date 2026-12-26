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
import java.awt.Component;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import javax.swing.Icon;
import javax.swing.UIManager;

import com.formdev.flatlaf.util.UIScale;

/**
 * HTTP method shown as small colored text in front of an HTTP request, like the method labels in Postman's
 * collection explorer. A badge is as wide as its label, and never narrower than an element icon, so the name follows
 * the method with the usual gap and a request lines up with its siblings in the tree.
 */
final class MethodBadgeIcon implements Icon {
    /** Measures text without a visible component. */
    private static final Component METRICS = new java.awt.Canvas();

    private final String method;
    private final int height;
    private boolean disabled;
    /** Replaces the color of the method, or null. */
    private Color color;

    MethodBadgeIcon(String method, int height) {
        this.method = method;
        this.height = height;
    }

    MethodBadgeIcon asDisabled() {
        MethodBadgeIcon icon = new MethodBadgeIcon(method, height);
        icon.disabled = true;
        return icon;
    }

    MethodBadgeIcon withColor(Color newColor) {
        MethodBadgeIcon icon = new MethodBadgeIcon(method, height);
        icon.color = newColor;
        return icon;
    }

    Color currentColor() {
        return color != null ? color : ElementKind.methodColor(method);
    }

    private static Font font() {
        Font base = UIManager.getFont("Tree.font"); // $NON-NLS-1$
        if (base == null) {
            base = UIManager.getFont("Label.font"); // $NON-NLS-1$
        }
        if (base == null) {
            base = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
        }
        return base.deriveFont(Font.BOLD, base.getSize2D() * 0.78f);
    }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            Font font = font();
            g2.setFont(font);
            FontMetrics fm = g2.getFontMetrics();
            Color text = currentColor();
            if (disabled) {
                text = ModernColors.mix(text, ModernColors.panel(), 0.45f);
            }
            g2.setColor(text);
            String label = ElementKind.methodLabel(method);
            int tx = x;
            int ty = y + (getIconHeight() - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString(label, tx, ty);
        } finally {
            g2.dispose();
        }
    }

    @Override
    public int getIconWidth() {
        int label = METRICS.getFontMetrics(font()).stringWidth(ElementKind.methodLabel(method));
        return Math.max(label, UIScale.scale(height));
    }

    @Override
    public int getIconHeight() {
        return UIScale.scale(height);
    }
}
