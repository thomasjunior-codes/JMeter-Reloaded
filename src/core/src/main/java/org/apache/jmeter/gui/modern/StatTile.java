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
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.function.Supplier;

import javax.swing.JComponent;

import com.formdev.flatlaf.util.UIScale;

/** Key figure of a run: an icon, a small label and a large value, on a rounded card. */
final class StatTile extends JComponent {
    private static final long serialVersionUID = 1L;

    private final String label;
    private final transient TablerIcon icon;
    private transient Supplier<Color> valueColor = ModernColors::foreground;
    private String value = "–"; // $NON-NLS-1$

    StatTile(String label, String iconName, Supplier<Color> iconColor) {
        this.label = label;
        this.icon = TablerIcon.of(iconName, 16).withColor(iconColor);
        setPreferredSize(new Dimension(UIScale.scale(150), UIScale.scale(68)));
        setMinimumSize(new Dimension(UIScale.scale(110), UIScale.scale(68)));
    }

    void setValue(String newValue, Supplier<Color> color) {
        this.value = newValue;
        this.valueColor = color;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            int arc = UIScale.scale(14);
            g2.setColor(ModernColors.explorer());
            g2.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
            g2.setColor(ModernColors.separator());
            g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);

            int pad = UIScale.scale(12);
            Font base = getFont() != null ? getFont() : g2.getFont();
            g2.setFont(base);
            FontMetrics fm = g2.getFontMetrics();
            icon.paintIcon(this, g2, pad, pad + (fm.getHeight() - icon.getIconHeight()) / 2);
            g2.setColor(ModernColors.muted());
            g2.drawString(label, pad + icon.getIconWidth() + UIScale.scale(6), pad + fm.getAscent());

            Font big = base.deriveFont(Font.BOLD, base.getSize2D() * 1.55f);
            g2.setFont(big);
            FontMetrics bfm = g2.getFontMetrics();
            g2.setColor(valueColor.get());
            g2.drawString(value, pad, h - pad - bfm.getDescent());
        } finally {
            g2.dispose();
        }
    }
}
