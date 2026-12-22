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
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.UIManager;

import org.apache.jmeter.gui.action.ActionRouter;
import org.apache.jmeter.gui.action.LookAndFeelCommand;
import org.apache.jmeter.gui.action.SoftAccentCommand;
import org.apache.jmeter.gui.laf.soft.SoftAccent;
import org.apache.jmeter.gui.laf.soft.SoftThemes;
import org.apache.jmeter.util.JMeterUtils;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

/**
 * Status bar at the bottom of the window: run state, threads, elapsed time and error count on the left; command
 * palette shortcut, theme switcher and version on the right.
 */
final class StatusBar extends Surface {
    private static final long serialVersionUID = 1L;

    private final JLabel state = new JLabel();
    private final JButton themeButton = new JButton();
    private boolean running;
    private boolean paused;

    StatusBar(ModernShell.Parts parts, Runnable openPalette) {
        super(null, ModernColors::chrome);
        withLines(TOP);
        setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
        setBorder(BorderFactory.createEmptyBorder(2, 10, 2, 6));

        state.setIcon(new DotIcon());
        state.setIconTextGap(UIScale.scale(6));
        add(state);
        add(divider());

        JLabel threads = parts.threads();
        threads.setIcon(TablerIcon.of("users", 14).withColor(ModernColors::muted)); // $NON-NLS-1$
        threads.setIconTextGap(UIScale.scale(5));
        add(threads);
        add(Box.createHorizontalStrut(UIScale.scale(14)));

        JLabel elapsed = parts.elapsed();
        elapsed.setIcon(TablerIcon.of("clock", 14).withColor(ModernColors::muted)); // $NON-NLS-1$
        elapsed.setIconTextGap(UIScale.scale(5));
        add(elapsed);
        add(Box.createHorizontalStrut(UIScale.scale(10)));

        JButton errors = parts.errors();
        errors.setIcon(TablerIcon.of("alert-triangle", 14) // $NON-NLS-1$
                .withColor(() -> ModernColors.palette(ModernColors.AMBER)));
        errors.setText("0"); // $NON-NLS-1$
        errors.setIconTextGap(UIScale.scale(5));
        errors.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        add(errors);

        add(Box.createHorizontalGlue());

        JButton palette = flatButton(paletteShortcut(), TablerIcon.of("command", 14).withColor(ModernColors::muted)); // $NON-NLS-1$
        palette.setToolTipText(JMeterUtils.getResString("modern_palette_hint")); // $NON-NLS-1$
        palette.addActionListener(e -> openPalette.run());
        add(palette);
        add(divider());

        themeButton.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        themeButton.setFocusable(false);
        themeButton.setHorizontalTextPosition(JButton.LEADING);
        themeButton.addActionListener(e -> showThemeMenu());
        add(themeButton);
        add(divider());

        JLabel version = new JLabel("JMeter " + JMeterUtils.getJMeterVersion()); // $NON-NLS-1$
        add(version);

        Surface.onThemeChange(() -> {
            Font small = UIManager.getFont("Label.font"); // $NON-NLS-1$
            if (small != null) {
                small = small.deriveFont(small.getSize2D() - 1f);
                for (Component c : getComponents()) {
                    c.setFont(small);
                }
            }
            for (Component c : getComponents()) {
                if (c instanceof JComponent jc && c != state) {
                    jc.setForeground(ModernColors.muted());
                }
            }
            updateTheme();
            updateState();
        });
        setPreferredSize(new Dimension(0, UIScale.scale(28)));
    }

    static String paletteShortcut() {
        boolean mac = System.getProperty("os.name", "").startsWith("Mac"); // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
        return mac ? "⌘K" : "Ctrl+K"; // $NON-NLS-1$ // $NON-NLS-2$
    }

    private static Component divider() {
        JComponent line = new JComponent() {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(ModernColors.separator());
                g.fillRect(getWidth() / 2, UIScale.scale(6), 1, getHeight() - UIScale.scale(12));
            }
        };
        Dimension d = new Dimension(UIScale.scale(21), UIScale.scale(24));
        line.setPreferredSize(d);
        line.setMaximumSize(d);
        return line;
    }

    private static JButton flatButton(String text, Icon icon) {
        JButton button = new JButton(text, icon);
        button.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        button.setFocusable(false);
        button.setIconTextGap(UIScale.scale(6));
        button.setMargin(new Insets(2, 6, 2, 6));
        return button;
    }

    void setRunning(boolean isRunning) {
        this.running = isRunning;
        updateState();
    }

    void setPaused(boolean isPaused) {
        this.paused = isPaused;
        updateState();
    }

    private String stateColor() {
        if (!running) {
            return null;
        }
        return paused ? ModernColors.AMBER : ModernColors.GREEN;
    }

    private void updateState() {
        String key;
        if (!running) {
            key = "modern_status_ready"; // $NON-NLS-1$
        } else {
            key = paused ? "modern_status_paused" : "modern_status_running"; // $NON-NLS-1$ // $NON-NLS-2$
        }
        state.setText(JMeterUtils.getResString(key));
        state.setForeground(stateColor() == null ? ModernColors.muted() : ModernColors.palette(stateColor()));
        state.repaint();
    }

    private void updateTheme() {
        String name = UIManager.getLookAndFeel() != null ? UIManager.getLookAndFeel().getName() : ""; // $NON-NLS-1$
        String icon = ModernColors.isDark() ? "moon" : "sun"; // $NON-NLS-1$ // $NON-NLS-2$
        if (name.contains("Contrast")) { // $NON-NLS-1$
            icon = "contrast"; // $NON-NLS-1$
        }
        themeButton.setText(name);
        themeButton.setIcon(TablerIcon.of(icon, 14).withColor(ModernColors::muted));
    }

    private void showThemeMenu() {
        JPopupMenu popup = new JPopupMenu();
        JLabel themeTitle = new JLabel(JMeterUtils.getResString("modern_theme")); // $NON-NLS-1$
        themeTitle.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        themeTitle.setForeground(ModernColors.muted());
        popup.add(themeTitle);
        ButtonGroup themes = new ButtonGroup();
        String currentCommand = LookAndFeelCommand.getPreferredLafCommand();
        for (LookAndFeelCommand.MenuItem item : LookAndFeelCommand.getMenuItems()) {
            JRadioButtonMenuItem mi = new JRadioButtonMenuItem(item.getTitle());
            mi.setActionCommand(item.getCommand());
            mi.setSelected(item.getCommand().equals(currentCommand));
            mi.addActionListener(ActionRouter.getInstance());
            themes.add(mi);
            popup.add(mi);
        }
        if (SoftThemes.isSoftLafActive()) {
            popup.addSeparator();
            JLabel accentTitle = new JLabel(JMeterUtils.getResString("laf_accent")); // $NON-NLS-1$
            accentTitle.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
            accentTitle.setForeground(ModernColors.muted());
            popup.add(accentTitle);
            ButtonGroup accents = new ButtonGroup();
            SoftAccent currentAccent = SoftThemes.getAccent();
            for (SoftAccent accent : SoftAccent.values()) {
                JRadioButtonMenuItem mi = new JRadioButtonMenuItem(
                        JMeterUtils.getResString(accent.getResourceKey()), new DotIcon(Color.decode(accent.getFill())));
                mi.setActionCommand(SoftAccentCommand.getCommand(accent));
                mi.setSelected(accent == currentAccent);
                mi.addActionListener(ActionRouter.getInstance());
                accents.add(mi);
                popup.add(mi);
            }
        }
        popup.show(themeButton, 0, -popup.getPreferredSize().height);
    }

    /** Small filled circle: run state, or an accent color sample. */
    private final class DotIcon implements Icon {
        private final Color color;

        DotIcon() {
            this(null);
        }

        DotIcon(Color color) {
            this.color = color;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color fill = color;
                if (fill == null) {
                    fill = stateColor() == null ? ModernColors.muted() : ModernColors.palette(stateColor());
                }
                g2.setColor(fill);
                int s = getIconWidth();
                g2.fillOval(x, y, s, s);
            } finally {
                g2.dispose();
            }
        }

        @Override
        public int getIconWidth() {
            return UIScale.scale(color == null ? 8 : 12);
        }

        @Override
        public int getIconHeight() {
            return getIconWidth();
        }
    }
}
