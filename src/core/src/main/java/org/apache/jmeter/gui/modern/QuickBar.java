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

import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.util.function.Supplier;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;

import com.formdev.flatlaf.util.Animator;
import com.formdev.flatlaf.util.CubicBezierEasing;
import com.formdev.flatlaf.util.UIScale;

/**
 * A floating bar of icon buttons that pops up next to what it acts on.
 */
final class QuickBar extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final int SHADOW = 6;
    private static final int POP_MILLIS = 140;
    private static final float POP_FROM = 0.88f;

    private final JLabel label = new JLabel();
    private final JPanel buttons = new JPanel();
    private transient Animator animator;
    private float shown = 1;

    QuickBar() {
        super(new BorderLayout(UIScale.scale(8), 0));
        setOpaque(false);
        int s = UIScale.scale(SHADOW);
        setBorder(BorderFactory.createEmptyBorder(s + UIScale.scale(4), s + UIScale.scale(14), s + UIScale.scale(4), s + UIScale.scale(6)));
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
        buttons.setOpaque(false);
        add(label, BorderLayout.WEST);
        add(buttons, BorderLayout.CENTER);
        // keep clicks beside the buttons from reaching what is behind the bar
        addMouseListener(new MouseAdapter() {
        });
    }

    void setText(String text) {
        label.setText(text);
    }

    void addButton(JButton button) {
        buttons.add(button);
    }

    void addGap() {
        buttons.add(Box.createHorizontalStrut(UIScale.scale(8)));
    }

    /** Starts the pop-up effect. */
    void pop() {
        if (!Animator.useAnimation()) {
            return;
        }
        if (animator != null) {
            animator.stop();
        }
        shown = 0;
        animator = new Animator(POP_MILLIS, fraction -> {
            shown = fraction;
            repaint();
        }, () -> {
            shown = 1;
            repaint();
        });
        animator.setInterpolator(CubicBezierEasing.EASE_OUT);
        animator.start();
    }

    @Override
    public void paint(Graphics g) {
        if (shown >= 1) {
            super.paint(g);
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            double scale = POP_FROM + (1 - POP_FROM) * shown;
            g2.translate(getWidth() / 2.0, getHeight());
            g2.scale(scale, scale);
            g2.translate(-getWidth() / 2.0, -getHeight());
            g2.setComposite(AlphaComposite.SrcOver.derive(Math.max(0.01f, shown)));
            super.paint(g2);
        } finally {
            g2.dispose();
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int s = UIScale.scale(SHADOW);
            int w = getWidth() - 2 * s;
            int h = getHeight() - 2 * s;
            for (int i = s; i > 0; i--) {
                g2.setColor(new Color(0, 0, 0, ModernColors.isDark() ? 16 : 7));
                g2.fillRoundRect(s - i, s - i + 1, w + 2 * i, h + 2 * i, h + 2 * i, h + 2 * i);
            }
            g2.setColor(ModernColors.separator());
            g2.fillRoundRect(s, s, w, h, h, h);
            int line = Math.max(1, UIScale.scale(1));
            g2.setColor(ModernColors.lookup("PopupMenu.background", ModernColors.panel())); // $NON-NLS-1$
            g2.fillRoundRect(s + line, s + line, w - 2 * line, h - 2 * line, h - 2 * line, h - 2 * line);
        } finally {
            g2.dispose();
        }
    }

    /** A flat icon button that lights up under the mouse and never takes the focus. */
    static final class IconButton extends JButton {
        private static final long serialVersionUID = 1L;
        private static final int SIZE = 24;
        private static final int CONFIRM_MILLIS = 900;

        private final transient Supplier<Color> color;
        private final transient Supplier<Color> hoverColor;
        private String icon;

        /**
         * @param icon name of the {@link TablerIcon}
         * @param tip tool tip
         * @param color color of the icon
         * @param hoverColor color of the icon and tint of the button under the mouse
         * @param action what a click does
         */
        IconButton(String icon, String tip, Supplier<Color> color, Supplier<Color> hoverColor, Runnable action) {
            this.color = color;
            this.hoverColor = hoverColor;
            setFocusable(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder());
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            show(icon, tip);
            addActionListener(e -> action.run());
        }

        void show(String newIcon, String tip) {
            icon = newIcon;
            setIcon(TablerIcon.of(newIcon, 16).withColor(color));
            setRolloverIcon(TablerIcon.of(newIcon, 16).withColor(hoverColor));
            setToolTipText(tip);
            getAccessibleContext().setAccessibleName(tip);
        }

        /** Shows a check mark for a moment. */
        void confirm() {
            String before = icon;
            if (before.equals("checks")) { // $NON-NLS-1$
                return;
            }
            String tip = getToolTipText();
            show("checks", tip); // $NON-NLS-1$
            Timer timer = new Timer(CONFIRM_MILLIS, e -> show(before, tip));
            timer.setRepeats(false);
            timer.start();
        }

        @Override
        public Dimension getPreferredSize() {
            int size = UIScale.scale(SIZE);
            return new Dimension(size, size);
        }

        @Override
        public Dimension getMinimumSize() {
            return getPreferredSize();
        }

        @Override
        public Dimension getMaximumSize() {
            return getPreferredSize();
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (getModel().isRollover() && isEnabled()) {
                paintHover(this, g, hoverColor.get(), getModel().isPressed() ? 60 : 32);
            }
            super.paintComponent(g);
        }
    }

    static void paintHover(JComponent c, Graphics g, Color color, int alpha) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int arc = UIScale.scale(8);
            g2.setColor(ModernColors.withAlpha(color, alpha));
            g2.fillRoundRect(0, 0, c.getWidth(), c.getHeight(), arc, arc);
        } finally {
            g2.dispose();
        }
    }
}
