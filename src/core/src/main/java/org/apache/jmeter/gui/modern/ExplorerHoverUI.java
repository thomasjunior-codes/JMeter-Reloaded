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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLayer;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.plaf.LayerUI;
import javax.swing.plaf.basic.BasicTreeUI;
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
 * <p>
 * A right click on a row that is not selected shows that row's context menu without selecting it, so the editor
 * keeps showing what it showed, as in VS Code: the row gets an outline while the menu is open, and it is selected
 * only when a menu item is chosen, because JMeter's actions work on the selection.
 */
final class ExplorerHoverUI extends LayerUI<JTree> {
    private static final long serialVersionUID = 1L;
    private static final int ICON = 16;
    /** Tree client property: the path whose context menu is open, while it is not selected. */
    static final String CONTEXT_PATH = "modern.contextPath"; // $NON-NLS-1$
    /** Menu item client property: the item works on its element without selecting it. */
    static final String KEEP_SELECTION = "modern.keepSelection"; // $NON-NLS-1$
    private static final String WRAPPED = "modern.selectsOnUse"; // $NON-NLS-1$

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
    /** The row whose context menu is open without it being selected, or -1. */
    private int menuRow = -1;
    private Action hoverAction;
    /** Opens an element in a tab of its own: what a middle click does. */
    private transient Consumer<JMeterTreeNode> openInNewTab = node -> { };
    /** Moves the rows when elements expand or collapse. */
    private transient ExplorerAnimation animation;

    void setAnimation(ExplorerAnimation animation) {
        this.animation = animation;
    }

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
        if (animation == null) {
            paintTree(g, c);
        } else {
            animation.paint(g, part -> paintTree(part, c));
        }
    }

    /** Paints the tree and what the explorer adds to it. */
    private void paintTree(Graphics g, JComponent c) {
        super.paint(g, c);
        JTree tree = (JTree) ((JLayer<?>) c).getView();
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Point origin = SwingUtilities.convertPoint(tree, 0, 0, c);
            g2.translate(origin.x, origin.y);
            paintIndentGuides(tree, g2);
            // the rows that run keep their stop button, so a running test is easy to stop
            int last = lastRow(tree, g2);
            for (int row = firstRow(tree, g2); row >= 0 && row <= last; row++) {
                if (row != hoverRow && isRunningRow(tree, row)) {
                    Rectangle bounds = tree.getRowBounds(row);
                    if (bounds != null) {
                        paintButtons(tree, g2, row, bounds, List.of(Action.STOP), false);
                    }
                }
            }
            paintMenuOutline(tree, g2);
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

    /**
     * Indent guides, as in VS Code: a thin line below the chevron of each open element, down to its last
     * visible descendant. The line of the selected element's parent is brighter.
     */
    private static void paintIndentGuides(JTree tree, Graphics2D g2) {
        if (!(tree.getUI() instanceof BasicTreeUI ui) || tree.getRowCount() == 0) {
            return;
        }
        Color normal = ModernColors.withAlpha(ModernColors.foreground(), ModernColors.isDark() ? 26 : 34);
        Color active = ModernColors.withAlpha(ModernColors.foreground(), ModernColors.isDark() ? 80 : 96);
        TreePath lead = tree.getLeadSelectionPath();
        TreePath activeParent = lead == null ? null : lead.getParentPath();
        int width = Math.max(1, UIScale.scale(1));
        // open guides: path length, x, top, active
        Deque<int[]> open = new ArrayDeque<>();
        int first = firstRow(tree, g2);
        int last = lastRow(tree, g2);
        // the guides that come from above the painted rows, outermost first
        List<TreePath> ancestors = new ArrayList<>();
        for (TreePath p = tree.getPathForRow(first).getParentPath(); p != null; p = p.getParentPath()) {
            ancestors.add(0, p);
        }
        for (TreePath ancestor : ancestors) {
            Rectangle bounds = tree.getPathBounds(ancestor);
            if (bounds != null) {
                open.push(new int[] {ancestor.getPathCount(), bounds.x - ui.getRightChildIndent() + 1,
                        bounds.y + bounds.height, ancestor.equals(activeParent) ? 1 : 0});
            }
        }
        int bottom = 0;
        for (int row = first; row <= last + 1; row++) {
            TreePath path = row <= last ? tree.getPathForRow(row) : null;
            Rectangle bounds = path == null ? null : tree.getRowBounds(row);
            int length = path == null || bounds == null ? 0 : path.getPathCount();
            int top = bounds == null ? bottom : bounds.y;
            while (!open.isEmpty() && open.peek()[0] >= length) {
                int[] guide = open.pop();
                g2.setColor(guide[3] == 1 ? active : normal);
                g2.fillRect(guide[1], guide[2], width, top - guide[2]);
            }
            if (bounds == null) {
                continue;
            }
            bottom = bounds.y + bounds.height;
            if (tree.isExpanded(path) && tree.getModel().getChildCount(path.getLastPathComponent()) > 0) {
                // the middle of the chevron, where BasicTreeUI paints it
                int x = bounds.x - ui.getRightChildIndent() + 1;
                open.push(new int[] {length, x, bottom, path.equals(activeParent) ? 1 : 0});
            }
        }
    }

    /** The first row to paint. */
    private static int firstRow(JTree tree, Graphics2D g2) {
        Rectangle clip = g2.getClipBounds();
        return clip == null ? 0 : tree.getClosestRowForLocation(0, clip.y);
    }

    /** The last row to paint. */
    private static int lastRow(JTree tree, Graphics2D g2) {
        Rectangle clip = g2.getClipBounds();
        return clip == null ? tree.getRowCount() - 1 : tree.getClosestRowForLocation(0, clip.y + clip.height);
    }

    private void paintMenuOutline(JTree tree, Graphics2D g2) {
        Rectangle row = menuRow >= 0 && menuRow < tree.getRowCount() ? tree.getRowBounds(menuRow) : null;
        if (row == null) {
            return;
        }
        Rectangle visible = tree.getVisibleRect();
        int inset = UIScale.scale(4);
        int arc = UIScale.scale(10);
        g2.setColor(ModernColors.accent());
        g2.drawRoundRect(visible.x + inset, row.y, visible.width - 2 * inset - 1, row.height - 1, arc, arc);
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
            Icon icon = ICONS.get(action);
            if (tree.isRowSelected(row)) {
                icon = ElementKind.onSelection(icon, base, selectionText(tree));
            }
            icon.paintIcon(tree, g2, b.x, b.y);
        }
    }

    static Color selectionText(JTree tree) {
        return UIManager.getColor(tree.hasFocus() ? "Tree.selectionForeground" // $NON-NLS-1$
                : "Tree.selectionInactiveForeground"); // $NON-NLS-1$
    }

    static Color selectionColor(JTree tree) {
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
        if (SwingUtilities.isRightMouseButton(e)) {
            rightClick(e, tree, layer, p);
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
        Rectangle b = buttonBounds(tree, tree.getRowBounds(row), actionsFor(tree, row).indexOf(action));
        if (action == Action.MORE) {
            if (tree.isRowSelected(row)) {
                JMeterTreeNode node = (JMeterTreeNode) tree.getPathForRow(row).getLastPathComponent();
                SwingUtilities.invokeLater(() -> showPopup(tree, node.createPopupMenu(), b.x, b.y + b.height));
            } else {
                showContextMenu(tree, layer, row, new Point(b.x, b.y + b.height));
            }
            return;
        }
        TreePath path = tree.getPathForRow(row);
        tree.setSelectionPath(path);
        if (!(path.getLastPathComponent() instanceof JMeterTreeNode node)) {
            return;
        }
        SwingUtilities.invokeLater(() -> perform(tree, node, action));
    }

    /** A right click on a row that is not selected shows its menu; on the selection, JMeter shows its own. */
    private void rightClick(MouseEvent e, JTree tree, JLayer<? extends JTree> layer, Point p) {
        int row = rowAt(tree, p);
        if (row >= 0 && !tree.isRowSelected(row)) {
            e.consume();
            if (e.getID() == MouseEvent.MOUSE_PRESSED) {
                showContextMenu(tree, layer, row, p);
            }
        }
    }

    /** Shows the context menu of a row that is not selected, without selecting it. */
    private void showContextMenu(JTree tree, JLayer<? extends JTree> layer, int row, Point at) {
        TreePath path = tree.getPathForRow(row);
        if (!(path.getLastPathComponent() instanceof JMeterTreeNode node)) {
            return;
        }
        // read by the items the explorer adds to the menu, which work on this row and not the selection
        tree.putClientProperty(CONTEXT_PATH, path);
        JPopupMenu popup = node.createPopupMenu();
        if (popup == null) {
            tree.putClientProperty(CONTEXT_PATH, null);
            return;
        }
        menuRow = row;
        layer.repaint();
        popup.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                // after the other listeners, which add items to the menu
                SwingUtilities.invokeLater(() -> selectOnUse(popup, tree, path));
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
                SwingUtilities.invokeLater(() -> {
                    menuRow = -1;
                    tree.putClientProperty(CONTEXT_PATH, null);
                    layer.repaint();
                });
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
                // popupMenuWillBecomeInvisible follows
            }
        });
        SwingUtilities.invokeLater(() -> showPopup(tree, popup, at.x, at.y));
    }

    private static void showPopup(JTree tree, JPopupMenu popup, int x, int y) {
        if (popup != null) {
            // heavyweight, as JMeter shows its menus, for the shadows on macOS
            popup.setLightWeightPopupEnabled(false);
            popup.show(tree, x, y);
        }
    }

    /**
     * Makes each item of the menu select the row before its action runs: a button calls its last added listener
     * first. Submenus filled when they open are handled then.
     */
    private static void selectOnUse(java.awt.Container menu, JTree tree, TreePath path) {
        for (java.awt.Component item : menu.getComponents()) {
            if (!(item instanceof JMenuItem menuItem) || menuItem.getClientProperty(WRAPPED) != null) {
                continue;
            }
            menuItem.putClientProperty(WRAPPED, true);
            if (menuItem instanceof JMenu submenu) {
                selectOnUse(submenu.getPopupMenu(), tree, path);
                submenu.addMenuListener(new MenuListener() {
                    @Override
                    public void menuSelected(MenuEvent e) {
                        SwingUtilities.invokeLater(() -> selectOnUse(submenu.getPopupMenu(), tree, path));
                    }

                    @Override
                    public void menuDeselected(MenuEvent e) {
                        // nothing to undo
                    }

                    @Override
                    public void menuCanceled(MenuEvent e) {
                        // nothing to undo
                    }
                });
            } else if (!Boolean.TRUE.equals(menuItem.getClientProperty(KEEP_SELECTION))) {
                menuItem.addActionListener(e -> tree.setSelectionPath(path));
            }
        }
    }

    private static void perform(JTree tree, JMeterTreeNode node, Action action) {
        switch (action) {
            case MORE -> {
                // handled where the click arrives, see processMouseEvent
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
