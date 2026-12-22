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
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.function.Consumer;
import java.util.prefs.Preferences;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JRootPane;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import org.apache.jmeter.gui.LoggerPanel;
import org.apache.jmeter.gui.action.ActionNames;
import org.apache.jmeter.gui.action.ActionRouter;
import org.apache.jmeter.gui.action.Start;
import org.apache.jmeter.gui.laf.soft.SoftThemes;
import org.apache.jmeter.gui.tree.JMeterTreeNode;
import org.apache.jmeter.gui.util.JMeterMenuBar;
import org.apache.jmeter.gui.util.JMeterToolBar;
import org.apache.jmeter.util.JMeterUtils;
import org.apiguardian.api.API;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.util.SystemInfo;
import com.formdev.flatlaf.util.UIScale;

/**
 * The modern main window layout: a title bar with the menus, a command search box and Run/Stop buttons; a
 * vertical tool rail; the explorer; editor tabs above the element editor; a collapsible run summary and log
 * panel; and a status bar.
 * <p>
 * It reuses the components of the classic window (menu bar, toolbar, tree, editor area, log viewer and status
 * indicators), so actions, enablement and plugins keep working. Set {@code jmeter.gui.shell=classic} to get the
 * classic layout back.
 */
@API(since = "6.0", status = API.Status.EXPERIMENTAL)
public final class ModernShell {
    /** Property that selects the window layout: {@code modern} (default) or {@code classic}. */
    public static final String SHELL_PROPERTY = "jmeter.gui.shell"; // $NON-NLS-1$

    /** Default width of the explorer, in unscaled pixels. */
    static final int EXPLORER_WIDTH = 320;
    private static final String EXPLORER_WIDTH_KEY = "explorer.width"; // $NON-NLS-1$
    private static final Preferences PREFS = Preferences.userNodeForPackage(ModernShell.class);

    private ModernShell() {
    }

    /**
     * Components of the main window that the modern layout arranges.
     *
     * @param frame the main window
     * @param menuBar its menu bar
     * @param toolBar its toolbar, without the status indicators
     * @param tree the test plan tree
     * @param editor the scroll pane that shows the selected element's editor
     * @param logPanel the log viewer
     * @param elapsed label with the elapsed test time
     * @param errors button with the error count
     * @param threads label with the active and total thread counts
     * @param runningIndicator button whose icon shows whether a test runs
     */
    public record Parts(JFrame frame, JMeterMenuBar menuBar, JMeterToolBar toolBar, JTree tree, JScrollPane editor,
            LoggerPanel logPanel, JLabel elapsed, JButton errors, JLabel threads, JButton runningIndicator) {
    }

    /**
     * @return {@code true} unless {@code jmeter.gui.shell=classic}
     */
    public static boolean isEnabled() {
        return !"classic".equalsIgnoreCase(JMeterUtils.getPropDefault(SHELL_PROPERTY, "modern").trim()); // $NON-NLS-1$ // $NON-NLS-2$
    }

    /**
     * Builds the modern layout.
     *
     * @param parts the components of the main window
     * @return the component to use as the content of the main window
     */
    public static JComponent install(Parts parts) {
        JFrame frame = parts.frame();
        if (SoftThemes.isSoftLafActive() && !SystemInfo.isMacOS && !frame.isDisplayable()
                && !FlatLaf.supportsNativeWindowDecorations()) {
            // FlatLaf paints the title bar itself (no native code needed), in the theme colors, with the menus
            frame.setUndecorated(true);
            frame.getRootPane().setWindowDecorationStyle(JRootPane.FRAME);
        }
        if (SoftThemes.isSoftLafActive()) {
            // the explorer shows the plan name; a long file path in the title bar would crowd the menus
            frame.getRootPane().putClientProperty(FlatClientProperties.TITLE_BAR_SHOW_TITLE, false);
            if (!SystemInfo.isMacOS && !FlatLaf.supportsNativeWindowDecorations()) {
                // dialogs such as Search Tree get a title bar in the theme colors too
                JDialog.setDefaultLookAndFeelDecorated(true);
            }
        }
        JComponent rail = ToolRail.install(parts.toolBar());
        ExplorerPanel explorer = new ExplorerPanel(parts.tree());
        EditorTabs tabs = new EditorTabs(parts.tree());
        explorer.setOpenInNewTab(tabs::openInNewTab);
        CommandPalette palette = new CommandPalette(parts.frame(), parts.menuBar(), parts.tree());

        JScrollPane editor = parts.editor();
        editor.setBorder(BorderFactory.createEmptyBorder());
        editor.getVerticalScrollBar().setUnitIncrement(16);
        EditorPolish.install(editor);
        Surface editorArea = new Surface(new BorderLayout(), ModernColors::editor);
        editorArea.add(tabs, BorderLayout.NORTH);
        editorArea.add(editor, BorderLayout.CENTER);

        BottomPanel bottom = new BottomPanel(parts.logPanel());
        JSplitPane editorSplit = split(JSplitPane.VERTICAL_SPLIT, editorArea, bottom);
        editorSplit.setResizeWeight(1.0);
        bottom.attach(editorSplit);
        ToolRail.addFooterButton(rail, "sparkles", JMeterUtils.getResString("modern_ai_tab"), bottom::showAssistant); // $NON-NLS-1$ // $NON-NLS-2$

        JSplitPane mainSplit = split(JSplitPane.HORIZONTAL_SPLIT, explorer, editorSplit);
        mainSplit.setResizeWeight(0);
        int explorerWidth = PREFS.getInt(EXPLORER_WIDTH_KEY, 0);
        mainSplit.setDividerLocation(explorerWidth > 0 ? explorerWidth : UIScale.scale(EXPLORER_WIDTH));
        // remember the width the user gives the explorer
        Timer saveWidth = new Timer(600, e -> PREFS.putInt(EXPLORER_WIDTH_KEY, mainSplit.getDividerLocation()));
        saveWidth.setRepeats(false);
        mainSplit.addPropertyChangeListener(JSplitPane.LAST_DIVIDER_LOCATION_PROPERTY, e -> {
            if (mainSplit.isShowing()) {
                saveWidth.restart();
            }
        });

        StatusBar status = new StatusBar(parts, palette::show);
        RunPause.addListener(paused -> SwingUtilities.invokeLater(() -> status.setPaused(paused)));
        // threads held by a pause must be let go to stop
        ActionRouter.getInstance().addPreActionListener(Start.class, e -> {
            if (ActionNames.ACTION_STOP.equals(e.getActionCommand()) || ActionNames.ACTION_SHUTDOWN.equals(e.getActionCommand())) {
                RunPause.setPaused(false);
            }
        });

        Surface root = new Surface(new BorderLayout(), ModernColors::chrome);
        root.add(rail, BorderLayout.WEST);
        root.add(mainSplit, BorderLayout.CENTER);
        root.add(status, BorderLayout.SOUTH);

        TitleBar titleBar = new TitleBar(parts.menuBar(), palette);
        installShortcuts(parts.frame().getRootPane(), palette);
        ExplorerMenuItems menuItems = new ExplorerMenuItems(parts.tree(), tabs);
        MenuDecorator.install(menuItems::addTo);

        JButton indicator = parts.runningIndicator();
        Icon idleIcon = indicator.getIcon();
        Consumer<Boolean> onRunning = running -> {
            RunState.setRunning(running, (JMeterTreeNode) parts.tree().getModel().getRoot());
            explorer.repaint();
            status.setRunning(running);
            titleBar.setRunning(running);
            ToolRail.setRunning(running);
            if (!running) {
                RunPause.setPaused(false);
            }
            if (running) {
                // a live dashboard shows more than the run summary: give it the room
                if (tabs.openRunViews()) {
                    bottom.collapse();
                } else {
                    bottom.testStarted();
                }
            }
        };
        indicator.addPropertyChangeListener("icon", evt -> { // $NON-NLS-1$
            boolean running = evt.getNewValue() != idleIcon;
            SwingUtilities.invokeLater(() -> onRunning.accept(running));
        });
        return root;
    }

    private static JSplitPane split(int orientation, JComponent first, JComponent second) {
        JSplitPane split = new JSplitPane(orientation, first, second) {
            private static final long serialVersionUID = 1L;

            @Override
            public Color getBackground() {
                return ModernColors.separator();
            }
        };
        split.setBorder(BorderFactory.createEmptyBorder());
        split.setContinuousLayout(true);
        split.setDividerSize(UIScale.scale(orientation == JSplitPane.HORIZONTAL_SPLIT ? 1 : 5));
        return split;
    }

    private static void installShortcuts(JRootPane rootPane, CommandPalette palette) {
        int menuMask = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        AbstractAction open = new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                palette.show();
            }
        };
        rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_K, menuMask), "modern.palette"); // $NON-NLS-1$
        rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_P, menuMask | InputEvent.SHIFT_DOWN_MASK), "modern.palette"); // $NON-NLS-1$
        rootPane.getActionMap().put("modern.palette", open); // $NON-NLS-1$
    }

    /**
     * Extra components placed in the menu bar. With the Soft themes the menu bar is part of the custom title
     * bar, so these appear in the title bar, right of the menus.
     */
    private static final class TitleBar {
        private final JButton run;
        private final JButton stop;

        TitleBar(JMeterMenuBar menuBar, CommandPalette palette) {
            JButton search = new SearchBox(palette);
            run = new JButton(JMeterUtils.getResString("modern_run"), // $NON-NLS-1$
                    TablerIcon.of("player-play", 14).withColor(Color.WHITE)); // $NON-NLS-1$
            run.setToolTipText(JMeterUtils.getResString("start")); // $NON-NLS-1$
            run.setActionCommand(ActionNames.ACTION_START);
            run.addActionListener(ActionRouter.getInstance());
            run.setFocusable(false);
            run.putClientProperty(FlatClientProperties.STYLE,
                    "background: $Button.default.background; foreground: $Button.default.foreground;" // $NON-NLS-1$
                            + " borderWidth: 0; arc: 10; margin: 2,12,2,12; font: bold"); // $NON-NLS-1$
            run.setIconTextGap(UIScale.scale(6));
            stop = new JButton(TablerIcon.of("player-stop", 14) // $NON-NLS-1$
                    .withColor(() -> ModernColors.palette(ModernColors.RED)));
            stop.setToolTipText(JMeterUtils.getResString("stop")); // $NON-NLS-1$
            stop.setActionCommand(ActionNames.ACTION_STOP);
            stop.addActionListener(ActionRouter.getInstance());
            stop.setFocusable(false);
            stop.putClientProperty(FlatClientProperties.STYLE, "arc: 10; margin: 2,6,2,6"); // $NON-NLS-1$
            stop.setEnabled(false);

            menuBar.add(Box.createHorizontalGlue());
            menuBar.add(search);
            menuBar.add(Box.createHorizontalStrut(UIScale.scale(12)));
            menuBar.add(run);
            menuBar.add(Box.createHorizontalStrut(UIScale.scale(6)));
            menuBar.add(stop);
            menuBar.add(Box.createHorizontalStrut(UIScale.scale(12)));
        }

        void setRunning(boolean running) {
            run.setEnabled(!running);
            stop.setEnabled(running);
        }
    }

    /** Button that looks like a search field and opens the command palette. */
    private static final class SearchBox extends JButton {
        private static final long serialVersionUID = 1L;

        SearchBox(CommandPalette palette) {
            super(JMeterUtils.getResString("modern_palette_hint"), // $NON-NLS-1$
                    TablerIcon.of("search", 14).withColor(ModernColors::muted)); // $NON-NLS-1$
            setHorizontalAlignment(SwingConstants.LEFT);
            setIconTextGap(UIScale.scale(8));
            setFocusable(false);
            setMargin(new Insets(2, 10, 2, 10));
            putClientProperty(FlatClientProperties.STYLE, "arc: 999; borderWidth: 1"); // $NON-NLS-1$
            addActionListener(e -> palette.show());
        }

        @Override
        public Dimension getPreferredSize() {
            Dimension d = super.getPreferredSize();
            return new Dimension(Math.max(d.width + UIScale.scale(60), UIScale.scale(320)), d.height);
        }

        @Override
        public Dimension getMaximumSize() {
            return getPreferredSize();
        }

        @Override
        public Color getForeground() {
            return ModernColors.muted();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            String shortcut = StatusBar.paletteShortcut();
            g.setFont(getFont().deriveFont(Font.PLAIN, getFont().getSize2D() - 1f));
            g.setColor(ModernColors.muted());
            int w = g.getFontMetrics().stringWidth(shortcut);
            int y = (getHeight() - g.getFontMetrics().getHeight()) / 2 + g.getFontMetrics().getAscent();
            g.drawString(shortcut, getWidth() - w - UIScale.scale(14), y);
        }
    }
}
