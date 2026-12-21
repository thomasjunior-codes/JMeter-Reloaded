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
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;

import javax.swing.BorderFactory;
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
 * Collapsible panel under the editor with two views: the live run summary and the log viewer. It opens on the
 * run summary when a test starts, and on the log when the log viewer is switched on from the Options menu.
 */
final class BottomPanel extends Surface {
    private static final long serialVersionUID = 1L;
    private static final String SUMMARY = "summary"; // $NON-NLS-1$
    private static final String LOG = "log"; // $NON-NLS-1$

    private final CardLayout cards = new CardLayout();
    private final Surface content = new Surface(cards, ModernColors::editor);
    private final Surface header = new Surface(new BorderLayout(), ModernColors::explorer).withLines(TOP | BOTTOM);
    private final JToggleButton summaryButton;
    private final JToggleButton logButton;
    private final JButton collapseButton;
    private final LoggerPanel logPanel;
    private JSplitPane split;
    private boolean collapsed = true;
    private String current = SUMMARY;
    private double expandedRatio = 0.62;

    BottomPanel(LoggerPanel logPanel) {
        super(new BorderLayout(), ModernColors::editor);
        this.logPanel = logPanel;
        summaryButton = tab(JMeterUtils.getResString("modern_run_summary"), "activity"); // $NON-NLS-1$ // $NON-NLS-2$
        logButton = tab(JMeterUtils.getResString("modern_log"), "terminal-2"); // $NON-NLS-1$ // $NON-NLS-2$
        ButtonGroup group = new ButtonGroup();
        group.add(summaryButton);
        group.add(logButton);
        summaryButton.setSelected(true);
        summaryButton.addActionListener(e -> show(SUMMARY));
        logButton.addActionListener(e -> showLog());

        Surface tabs = new Surface(new FlowLayout(FlowLayout.LEFT, UIScale.scale(4), 0), ModernColors::explorer);
        tabs.add(summaryButton);
        tabs.add(logButton);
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
        Surface east = new Surface(new FlowLayout(FlowLayout.RIGHT, 0, 0), ModernColors::explorer);
        east.add(collapseButton);
        header.add(east, BorderLayout.EAST);
        header.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        add(header, BorderLayout.NORTH);

        content.add(new RunSummaryView(), SUMMARY);
        Surface logHolder = new Surface(new BorderLayout(), ModernColors::editor);
        logPanel.setBorder(BorderFactory.createEmptyBorder());
        logHolder.add(logPanel, BorderLayout.CENTER);
        content.add(logHolder, LOG);
        content.setVisible(false);
        add(content, BorderLayout.CENTER);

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
        updateCollapseIcon();
    }

    private static JToggleButton tab(String text, String icon) {
        JToggleButton button = new JToggleButton(text, TablerIcon.of(icon, 16).withColor(ModernColors::muted));
        button.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        button.setFocusable(false);
        button.setIconTextGap(UIScale.scale(6));
        return button;
    }

    /** Places the panel in the split pane below the editor; starts collapsed unless the log viewer is on. */
    void attach(JSplitPane splitPane) {
        this.split = splitPane;
        splitPane.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (collapsed) {
                    applyCollapsed();
                }
            }
        });
        splitPane.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, evt -> {
            if (!collapsed && splitPane.getHeight() > 0) {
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
        (SUMMARY.equals(card) ? summaryButton : logButton).setSelected(true);
        if (collapsed) {
            expand(card);
        }
    }

    void expand(String card) {
        current = card;
        cards.show(content, card);
        (SUMMARY.equals(card) ? summaryButton : logButton).setSelected(true);
        if (!collapsed || split == null) {
            collapsed = false;
            content.setVisible(true);
            updateCollapseIcon();
            return;
        }
        collapsed = false;
        content.setVisible(true);
        split.setDividerSize(UIScale.scale(5));
        split.setDividerLocation(expandedRatio);
        updateCollapseIcon();
    }

    void collapse() {
        collapsed = true;
        applyCollapsed();
        updateCollapseIcon();
    }

    private void applyCollapsed() {
        if (split == null) {
            return;
        }
        content.setVisible(false);
        split.setDividerSize(0);
        int headerHeight = header.getPreferredSize().height;
        split.setDividerLocation(Math.max(0, split.getHeight() - headerHeight));
    }

    private void updateCollapseIcon() {
        collapseButton.setIcon(TablerIcon.of(collapsed ? "chevron-up" : "chevron-down", 16) // $NON-NLS-1$ // $NON-NLS-2$
                .withColor(ModernColors::muted));
    }

    @Override
    public Dimension getMinimumSize() {
        return new Dimension(0, header.getPreferredSize().height);
    }
}
