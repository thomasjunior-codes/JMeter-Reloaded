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

import java.awt.AWTEvent;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javax.swing.JComponent;
import javax.swing.JLayer;
import javax.swing.JPopupMenu;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.plaf.LayerUI;
import javax.swing.tree.TreePath;

import org.apache.jmeter.gui.action.ActionNames;
import org.apache.jmeter.gui.action.ActionRouter;
import org.apache.jmeter.gui.tree.JMeterTreeNode;
import org.apache.jmeter.util.JMeterUtils;

import com.formdev.flatlaf.util.UIScale;

/**
 * Hover effects of the explorer tree, painted over the tree without changing it: a soft highlight on the row
 * under the mouse and, at its right end, buttons like those of a test explorer: run (or stop while it runs) for
 * the test plan and thread groups, enable/disable, and "more actions", which opens the element's context menu.
 */
final class ExplorerHoverUI extends LayerUI<JTree> {
    private static final long serialVersionUID = 1L;
    private static final int ICON = 16;

    private enum Action {
        RUN("player-play", "modern_hover_run"), // $NON-NLS-1$ // $NON-NLS-2$
        STOP("player-stop", "modern_hover_stop"), // $NON-NLS-1$ // $NON-NLS-2$
        DISABLE("eye", "modern_hover_disable"), // $NON-NLS-1$ // $NON-NLS-2$
        ENABLE("eye-off", "modern_hover_enable"), // $NON-NLS-1$ // $NON-NLS-2$
        MORE("dots", "modern_explorer_more"); // $NON-NLS-1$ // $NON-NLS-2$

        private final String iconName;
        private final String tipKey;

        Action(String iconName, String tipKey) {
            this.iconName = iconName;
            this.tipKey = tipKey;
        }
    }

    private static final Map<Action, TablerIcon> ICONS = new EnumMap<>(Action.class);

    void setOpenInNewTab(Consumer<JMeterTreeNode> openInNewTab) {
        this.openInNewTab = openInNewTab;
    }

    static {
        for (Action action : Action.values()) {
            TablerIcon base = TablerIcon.of(action.iconName, ICON);
            ICONS.put(action, switch (action) {
                case RUN -> base.withColor(() -> ModernColors.palette(ModernColors.GREEN));
                case STOP -> base.withColor(() -> ModernColors.palette(ModernColors.RED));
                default -> base.withColor(ModernColors::muted);
            });
        }
    }

    private int hoverRow = -1;
    private Action hoverAction;
    /** Opens an element in a tab of its own: what a middle click does. */
    private transient Consumer<JMeterTreeNode> openInNewTab = node -> { };

    @Override
    public void installUI(JComponent c) {
        super.installUI(c);
        ((JLayer<?>) c).setLayerEventMask(AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK);
    }

    @Override
    public void uninstallUI(JComponent c) {
        ((JLayer<?>) c).setLayerEventMask(0);
        super.uninstallUI(c);
    }

    /** The buttons of a row, right to left. */
    private static List<Action> actionsFor(JTree tree, int row) {
        List<Action> actions = new ArrayList<>(3);
        actions.add(Action.MORE);
        TreePath path = tree.getPathForRow(row);
        if (path == null || !(path.getLastPathComponent() instanceof JMeterTreeNode node)) {
            return actions;
        }
        if (RunState.canToggle(node)) {
            actions.add(node.isEnabled() ? Action.DISABLE : Action.ENABLE);
        }
        if (RunState.isRunning(node)) {
            actions.add(Action.STOP);
        } else if (RunState.canRun(node)) {
            actions.add(Action.RUN);
        }
        return actions;
    }

    private static Rectangle buttonBounds(JTree tree, Rectangle row, int index) {
        Rectangle visible = tree.getVisibleRect();
        int s = UIScale.scale(ICON);
        int step = s + UIScale.scale(10);
        int x = visible.x + visible.width - s - UIScale.scale(10) - index * step;
        int y = row.y + (row.height - s) / 2;
        return new Rectangle(x, y, s, s);
    }

    @Override
    public void paint(Graphics g, JComponent c) {
        super.paint(g, c);
        JTree tree = (JTree) ((JLayer<?>) c).getView();
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Point origin = SwingUtilities.convertPoint(tree, 0, 0, c);
            g2.translate(origin.x, origin.y);
            // the rows that run keep their stop button, so a running test is easy to stop
            for (int row = 0; row < tree.getRowCount(); row++) {
                if (row != hoverRow && isRunningRow(tree, row)) {
                    Rectangle bounds = tree.getRowBounds(row);
                    if (bounds != null) {
                        paintButtons(tree, g2, row, bounds, List.of(Action.STOP), false);
                    }
                }
            }
            if (hoverRow < 0 || hoverRow >= tree.getRowCount()) {
                return;
            }
            Rectangle row = tree.getRowBounds(hoverRow);
            if (row == null) {
                return;
            }
            Rectangle visible = tree.getVisibleRect();
            boolean selected = tree.isRowSelected(hoverRow);
            if (!selected) {
                int inset = UIScale.scale(4);
                int arc = UIScale.scale(10);
                g2.setColor(hoverColor());
                g2.fillRoundRect(visible.x + inset, row.y, visible.width - 2 * inset, row.height, arc, arc);
            }
            paintButtons(tree, g2, hoverRow, row, actionsFor(tree, hoverRow), true);
        } finally {
            g2.dispose();
        }
    }

    private static boolean isRunningRow(JTree tree, int row) {
        TreePath path = tree.getPathForRow(row);
        return path != null && path.getLastPathComponent() instanceof JMeterTreeNode node && RunState.isRunning(node);
    }

    private static Color hoverColor() {
        return ModernColors.withAlpha(ModernColors.foreground(), ModernColors.isDark() ? 16 : 13);
    }

    private void paintButtons(JTree tree, Graphics2D g2, int row, Rectangle bounds, List<Action> actions,
            boolean hovered) {
        // cover the end of long names, in the row's own color, so the buttons stay readable
        Rectangle last = buttonBounds(tree, bounds, actions.size() - 1);
        Rectangle visible = tree.getVisibleRect();
        int left = last.x - UIScale.scale(8);
        int right = visible.x + visible.width - UIScale.scale(4);
        Color base = tree.isRowSelected(row) ? selectionColor(tree) : ModernColors.explorer();
        g2.setColor(base);
        g2.fillRect(left, bounds.y, right - left, bounds.height);
        if (hovered && !tree.isRowSelected(row)) {
            g2.setColor(hoverColor());
            g2.fillRect(left, bounds.y, right - left - UIScale.scale(6), bounds.height);
        }
        for (int i = 0; i < actions.size(); i++) {
            Action action = actions.get(i);
            Rectangle b = buttonBounds(tree, bounds, i);
            if (hovered && action == hoverAction) {
                int pad = UIScale.scale(3);
                g2.setColor(ModernColors.withAlpha(ModernColors.foreground(), ModernColors.isDark() ? 30 : 22));
                g2.fillRoundRect(b.x - pad, b.y - pad, b.width + 2 * pad, b.height + 2 * pad,
                        UIScale.scale(6), UIScale.scale(6));
            }
            ICONS.get(action).paintIcon(tree, g2, b.x, b.y);
        }
    }

    private static Color selectionColor(JTree tree) {
        Color c = UIManager.getColor(tree.hasFocus() ? "Tree.selectionBackground" // $NON-NLS-1$
                : "Tree.selectionInactiveBackground"); // $NON-NLS-1$
        return c != null ? c : ModernColors.hover();
    }

    @Override
    protected void processMouseMotionEvent(MouseEvent e, JLayer<? extends JTree> layer) {
        JTree tree = layer.getView();
        Point p = SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), tree);
        int row = rowAt(tree, p);
        Action action = row < 0 ? null : actionAt(tree, row, p);
        if (row != hoverRow || action != hoverAction) {
            hoverRow = row;
            hoverAction = action;
            tree.setToolTipText(action == null ? null : JMeterUtils.getResString(action.tipKey));
            layer.repaint();
        }
    }

    private static Action actionAt(JTree tree, int row, Point p) {
        Rectangle bounds = tree.getRowBounds(row);
        List<Action> actions = actionsFor(tree, row);
        for (int i = 0; i < actions.size(); i++) {
            Rectangle b = buttonBounds(tree, bounds, i);
            b.grow(UIScale.scale(4), UIScale.scale(4));
            if (b.contains(p)) {
                return actions.get(i);
            }
        }
        return null;
    }

    @Override
    protected void processMouseEvent(MouseEvent e, JLayer<? extends JTree> layer) {
        JTree tree = layer.getView();
        if (e.getID() == MouseEvent.MOUSE_EXITED) {
            hoverRow = -1;
            hoverAction = null;
            tree.setToolTipText(null);
            layer.repaint();
            return;
        }
        Point p = SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), tree);
        if (SwingUtilities.isMiddleMouseButton(e)) {
            // a middle click opens the element in a new tab, not the context menu. The event is consumed,
            // so the listeners of the tree never see it
            int row = rowAt(tree, p);
            if (row >= 0) {
                e.consume();
                if (e.getID() == MouseEvent.MOUSE_PRESSED
                        && tree.getPathForRow(row).getLastPathComponent() instanceof JMeterTreeNode node) {
                    openInNewTab.accept(node);
                }
            }
            return;
        }
        if (!SwingUtilities.isLeftMouseButton(e)) {
            return;
        }
        int row = rowAt(tree, p);
        if (row < 0) {
            return;
        }
        Action action = actionAt(tree, row, p);
        if (action == null) {
            return;
        }
        // the tree must not select, drag or start editing because of a click on a button
        e.consume();
        if (e.getID() != MouseEvent.MOUSE_PRESSED) {
            return;
        }
        TreePath path = tree.getPathForRow(row);
        tree.setSelectionPath(path);
        if (!(path.getLastPathComponent() instanceof JMeterTreeNode node)) {
            return;
        }
        Rectangle b = buttonBounds(tree, tree.getRowBounds(row), actionsFor(tree, row).indexOf(action));
        SwingUtilities.invokeLater(() -> perform(tree, node, action, b));
    }

    private static void perform(JTree tree, JMeterTreeNode node, Action action, Rectangle button) {
        switch (action) {
            case MORE -> {
                JPopupMenu popup = node.createPopupMenu();
                if (popup != null) {
                    popup.show(tree, button.x, button.y + button.height);
                }
            }
            case RUN -> {
                RunState.starting(node);
                String command = RunState.isTestPlan(node) ? ActionNames.ACTION_START : ActionNames.RUN_TG;
                ActionRouter.getInstance().doActionNow(new ActionEvent(tree, ActionEvent.ACTION_PERFORMED, command));
            }
            case STOP -> ActionRouter.getInstance().doActionNow(
                    new ActionEvent(tree, ActionEvent.ACTION_PERFORMED, ActionNames.ACTION_STOP));
            case DISABLE, ENABLE -> ActionRouter.getInstance().doActionNow(
                    new ActionEvent(tree, ActionEvent.ACTION_PERFORMED, ActionNames.TOGGLE));
        }
        tree.repaint();
    }

    private static int rowAt(JTree tree, Point p) {
        int row = tree.getClosestRowForLocation(p.x, p.y);
        Rectangle bounds = row >= 0 ? tree.getRowBounds(row) : null;
        if (bounds == null || p.y < bounds.y || p.y >= bounds.y + bounds.height) {
            return -1;
        }
        return row;
    }
}
