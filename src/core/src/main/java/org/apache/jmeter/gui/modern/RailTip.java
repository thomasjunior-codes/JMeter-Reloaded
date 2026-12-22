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
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.Popup;
import javax.swing.PopupFactory;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import javax.swing.UIManager;

import com.formdev.flatlaf.util.UIScale;

/**
 * Tooltips of the tool rail: a rounded bubble right of the button, shown as soon as the mouse is over it,
 * with an arrow pointing at the button.
 */
final class RailTip extends JComponent {
    private static final long serialVersionUID = 1L;
    private static final String INSTALLED = "modern.railTip"; // $NON-NLS-1$
    private static Popup current;

    private final String text;

    private RailTip(String text) {
        this.text = text;
        setOpaque(false);
        Font f = UIManager.getFont("Label.font"); // $NON-NLS-1$
        setFont(f == null ? new Font(Font.SANS_SERIF, Font.BOLD, UIScale.scale(12)) : f.deriveFont(Font.BOLD));
    }

    /** Shows {@code button}'s tooltip in a bubble while the mouse is over it. */
    static void install(AbstractButton button) {
        if (Boolean.TRUE.equals(button.getClientProperty(INSTALLED))) {
            return;
        }
        button.putClientProperty(INSTALLED, true);
        // the bubble replaces the standard tooltip, which setToolTipText registers again after each change
        ToolTipManager.sharedInstance().unregisterComponent(button);
        button.addPropertyChangeListener(JComponent.TOOL_TIP_TEXT_KEY,
                e -> SwingUtilities.invokeLater(() -> ToolTipManager.sharedInstance().unregisterComponent(button)));
        button.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                show(button);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hideTip();
            }

            @Override
            public void mousePressed(MouseEvent e) {
                hideTip();
            }
        });
    }

    private static void show(AbstractButton button) {
        hideTip();
        String text = button.getToolTipText();
        if (text == null || text.isBlank() || !button.isShowing()) {
            return;
        }
        RailTip tip = new RailTip(text.replaceAll("<[^>]*>", "")); // $NON-NLS-1$ // $NON-NLS-2$
        Dimension size = tip.getPreferredSize();
        Point at = button.getLocationOnScreen();
        int x = at.x + button.getWidth() + UIScale.scale(4);
        int y = at.y + (button.getHeight() - size.height) / 2;
        current = PopupFactory.getSharedInstance().getPopup(button, tip, x, y);
        current.show();
    }

    static void hideTip() {
        if (current != null) {
            current.hide();
            current = null;
        }
    }

    private static int arrow() {
        return UIScale.scale(6);
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics fm = getFontMetrics(getFont());
        return new Dimension(arrow() + UIScale.scale(12) + fm.stringWidth(text) + UIScale.scale(12),
                fm.getHeight() + UIScale.scale(12));
    }

    private static Color background() {
        return ModernColors.isDark() ? new Color(0x3B4250) : new Color(0x22262E);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int a = arrow();
            int w = getWidth();
            int h = getHeight();
            float arc = UIScale.scale(8f);
            Path2D shape = new Path2D.Float();
            shape.append(new RoundRectangle2D.Float(a, 0, w - a, h, arc, arc), false);
            shape.moveTo(a, h / 2f - a);
            shape.lineTo(0, h / 2f);
            shape.lineTo(a, h / 2f + a);
            shape.closePath();
            g2.setColor(background());
            g2.fill(shape);
            g2.setFont(getFont());
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(Color.WHITE);
            g2.drawString(text, a + UIScale.scale(12), (h - fm.getHeight()) / 2 + fm.getAscent());
        } finally {
            g2.dispose();
        }
    }
}
