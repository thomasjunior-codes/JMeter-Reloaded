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

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.prefs.Preferences;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JSplitPane;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;

import org.apache.jmeter.gui.LoggerPanel;
import org.apache.jmeter.gui.action.ActionNames;
import org.apache.jmeter.gui.action.ActionRouter;
import org.apache.jmeter.util.JMeterUtils;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

/**
 * Collapsible panel beside the editor with three views: the live run summary, the log viewer and the AI assistant.
 * It docks on the right of the editor (the default) or under it; collapsed on the right, it shrinks to a strip of
 * buttons. It opens on the run summary when a test starts, and on the log when the log viewer is switched on from the
 * Options menu.
 */
final class BottomPanel extends Surface {
    private static final long serialVersionUID = 1L;
    private static final String SUMMARY = "summary"; // $NON-NLS-1$
    private static final String LOG = "log"; // $NON-NLS-1$
    private static final String AI = "ai"; // $NON-NLS-1$
    private static final Preferences PREFS = Preferences.userNodeForPackage(BottomPanel.class);
    private static final String SIDE_KEY = "run.panel.side"; // $NON-NLS-1$
    private static final String SIDE_WIDTH_KEY = "run.panel.width"; // $NON-NLS-1$
    /** Width of the panel docked on the right, before scaling. */
    private static final int SIDE_WIDTH = 400;

    private final CardLayout cards = new CardLayout();
    private final Surface content = new Surface(cards, ModernColors::editor);
    private final Surface header = new Surface(new BorderLayout(), ModernColors::explorer).withLines(TOP | BOTTOM);
    private final Surface strip = new Surface(null, ModernColors::explorer).withLines(LEFT);
    private final RunSummaryView summary = new RunSummaryView();
    private final JToggleButton summaryButton;
    private final JToggleButton logButton;
    private final JToggleButton aiButton;
    private final JButton collapseButton;
    private final JButton dockButton;
    private final LoggerPanel logPanel;
    private transient JSplitPane split;
    private boolean collapsed = true;
    private boolean side = PREFS.getBoolean(SIDE_KEY, true);
    private String current = SUMMARY;
    private double expandedRatio = 0.62;
    private int sideWidth = PREFS.getInt(SIDE_WIDTH_KEY, 0);
    private final transient javax.swing.Timer saveWidth = new javax.swing.Timer(600,
            e -> PREFS.putInt(SIDE_WIDTH_KEY, sideWidth));

    BottomPanel(LoggerPanel logPanel) {
        super(new BorderLayout(), ModernColors::editor);
        this.logPanel = logPanel;
        saveWidth.setRepeats(false);
        summaryButton = tab(JMeterUtils.getResString("modern_run_summary"), "activity"); // $NON-NLS-1$ // $NON-NLS-2$
        logButton = tab(JMeterUtils.getResString("modern_log"), "terminal-2"); // $NON-NLS-1$ // $NON-NLS-2$
        aiButton = tab(JMeterUtils.getResString("modern_ai_tab"), "sparkles"); // $NON-NLS-1$ // $NON-NLS-2$
        ButtonGroup group = new ButtonGroup();
        group.add(summaryButton);
        group.add(logButton);
        group.add(aiButton);
        summaryButton.setSelected(true);
        summaryButton.addActionListener(e -> show(SUMMARY));
        logButton.addActionListener(e -> showLog());
        aiButton.addActionListener(e -> show(AI));

        Surface tabs = new Surface(new FlowLayout(FlowLayout.LEFT, UIScale.scale(4), 0), ModernColors::explorer);
        tabs.add(summaryButton);
        tabs.add(logButton);
        tabs.add(aiButton);
        header.add(tabs, BorderLayout.WEST);
        collapseButton = ExplorerPanel.iconButton("chevron-down", // $NON-NLS-1$
                JMeterUtils.getResString("modern_panel_toggle")); // $NON-NLS-1$
        collapseButton.addActionListener(e -> {
            if (collapsed) {
                expand(current);
            } else {
                collapse();
            }
        });
        dockButton = ExplorerPanel.iconButton("layout-bottombar", // $NON-NLS-1$
                JMeterUtils.getResString("modern_panel_dock")); // $NON-NLS-1$
        dockButton.addActionListener(e -> setSide(!side));
        Surface east = new Surface(new FlowLayout(FlowLayout.RIGHT, 0, 0), ModernColors::explorer);
        east.add(dockButton);
        east.add(collapseButton);
        header.add(east, BorderLayout.EAST);
        header.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));

        strip.setLayout(new BoxLayout(strip, BoxLayout.Y_AXIS));
        strip.setBorder(BorderFactory.createEmptyBorder(6, 4, 6, 4));
        strip.add(stripButton("activity", "modern_run_summary", () -> expand(SUMMARY))); // $NON-NLS-1$ // $NON-NLS-2$
        strip.add(Box.createVerticalStrut(UIScale.scale(4)));
        strip.add(stripButton("terminal-2", "modern_log", this::showLog)); // $NON-NLS-1$ // $NON-NLS-2$
        strip.add(Box.createVerticalStrut(UIScale.scale(4)));
        strip.add(stripButton("sparkles", "modern_ai_tab", () -> expand(AI))); // $NON-NLS-1$ // $NON-NLS-2$
        strip.add(Box.createVerticalGlue());
        strip.add(stripButton("layout-bottombar", "modern_panel_dock", () -> setSide(false))); // $NON-NLS-1$ // $NON-NLS-2$

        content.add(summary, SUMMARY);
        Surface logHolder = new Surface(new BorderLayout(), ModernColors::editor);
        logPanel.setBorder(BorderFactory.createEmptyBorder());
        logHolder.add(logPanel, BorderLayout.CENTER);
        content.add(logHolder, LOG);
        content.add(new AiChatPanel(), AI);
        content.setVisible(false);

        logPanel.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                expand(LOG);
            }

            @Override
            public void componentHidden(ComponentEvent e) {
                if (LOG.equals(current) && !collapsed) {
                    collapse();
                }
            }
        });
        arrange();
    }

    private static JToggleButton tab(String text, String icon) {
        JToggleButton button = new JToggleButton(text, TablerIcon.of(icon, 16).withColor(ModernColors::muted));
        button.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        button.setFocusable(false);
        button.setIconTextGap(UIScale.scale(6));
        return button;
    }

    private static AbstractButton stripButton(String icon, String tipKey, Runnable action) {
        JButton button = ExplorerPanel.iconButton(icon, JMeterUtils.getResString(tipKey));
        button.setAlignmentX(Component.CENTER_ALIGNMENT);
        button.addActionListener(e -> action.run());
        RailTip.install(button);
        return button;
    }

    /** Places the panel in the split pane beside the editor; starts collapsed unless the log viewer is on. */
    void attach(JSplitPane splitPane) {
        this.split = splitPane;
        splitPane.setOrientation(side ? JSplitPane.HORIZONTAL_SPLIT : JSplitPane.VERTICAL_SPLIT);
        splitPane.setResizeWeight(1);
        splitPane.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (collapsed) {
                    applyCollapsed();
                }
            }
        });
        splitPane.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, evt -> {
            if (collapsed) {
                return;
            }
            if (side && splitPane.getWidth() > 0) {
                sideWidth = splitPane.getWidth() - splitPane.getDividerLocation();
                saveWidth.restart();
            } else if (!side && splitPane.getHeight() > 0) {
                expandedRatio = splitPane.getDividerLocation() / (double) splitPane.getHeight();
            }
        });
        if (logPanel.isVisible()) {
            SwingUtilities.invokeLater(() -> expand(LOG));
        } else {
            SwingUtilities.invokeLater(this::applyCollapsed);
        }
    }

    void testStarted() {
        expand(SUMMARY);
    }

    /** Docks the panel on the right of the editor, or under it. */
    private void setSide(boolean right) {
        if (side == right) {
            return;
        }
        side = right;
        PREFS.putBoolean(SIDE_KEY, right);
        if (split != null) {
            split.setOrientation(right ? JSplitPane.HORIZONTAL_SPLIT : JSplitPane.VERTICAL_SPLIT);
        }
        arrange();
        if (collapsed) {
            applyCollapsed();
        } else {
            placeDivider();
        }
    }

    /** Shows the header and views, or, collapsed on the right, the strip of buttons. */
    private void arrange() {
        removeAll();
        if (side && collapsed) {
            add(strip, BorderLayout.CENTER);
        } else {
            add(header, BorderLayout.NORTH);
            add(content, BorderLayout.CENTER);
        }
        summary.setNarrow(side);
        dockButton.setIcon(TablerIcon.of(side ? "layout-bottombar" : "layout-sidebar-right", 16) // $NON-NLS-1$ // $NON-NLS-2$
                .withColor(ModernColors::muted));
        updateCollapseIcon();
        revalidate();
        repaint();
    }

    private void showLog() {
        if (!logPanel.isVisible()) {
            // keeps the Options > Log Viewer check box in step; the panel then expands on componentShown
            ActionRouter.getInstance().doActionNow(
                    new ActionEvent(this, ActionEvent.ACTION_PERFORMED, ActionNames.LOGGER_PANEL_ENABLE_DISABLE));
        }
        show(LOG);
    }

    private void show(String card) {
        current = card;
        cards.show(content, card);
        buttonFor(card).setSelected(true);
        if (collapsed) {
            expand(card);
        }
    }

    private JToggleButton buttonFor(String card) {
        if (SUMMARY.equals(card)) {
            return summaryButton;
        }
        return LOG.equals(card) ? logButton : aiButton;
    }

    /** Opens the AI assistant. */
    void showAssistant() {
        expand(AI);
    }

    void expand(String card) {
        current = card;
        cards.show(content, card);
        buttonFor(card).setSelected(true);
        boolean wasCollapsed = collapsed;
        collapsed = false;
        content.setVisible(true);
        arrange();
        if (wasCollapsed && split != null) {
            split.setDividerSize(UIScale.scale(5));
            placeDivider();
        }
    }

    private void placeDivider() {
        if (side) {
            int width = sideWidth > 0 ? sideWidth : UIScale.scale(SIDE_WIDTH);
            split.setDividerLocation(Math.max(0, split.getWidth() - width));
        } else {
            split.setDividerLocation(expandedRatio);
        }
    }

    void collapse() {
        collapsed = true;
        arrange();
        applyCollapsed();
    }

    private void applyCollapsed() {
        if (split == null) {
            return;
        }
        content.setVisible(false);
        split.setDividerSize(0);
        if (side) {
            split.setDividerLocation(Math.max(0, split.getWidth() - strip.getPreferredSize().width));
        } else {
            split.setDividerLocation(Math.max(0, split.getHeight() - header.getPreferredSize().height));
        }
    }

    private void updateCollapseIcon() {
        String icon;
        if (side) {
            icon = collapsed ? "chevrons-left" : "chevrons-right"; // $NON-NLS-1$ // $NON-NLS-2$
        } else {
            icon = collapsed ? "chevron-up" : "chevron-down"; // $NON-NLS-1$ // $NON-NLS-2$
        }
        collapseButton.setIcon(TablerIcon.of(icon, 16).withColor(ModernColors::muted));
    }

    @Override
    public Dimension getMinimumSize() {
        if (side) {
            return new Dimension(collapsed ? strip.getPreferredSize().width : UIScale.scale(260), 0);
        }
        return new Dimension(0, header.getPreferredSize().height);
    }
}
