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
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.dnd.DragSource;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTree;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.TreeModelEvent;
import javax.swing.event.TreeModelListener;
import javax.swing.tree.TreeNode;
import javax.swing.tree.TreePath;

import org.apache.jmeter.gui.tree.JMeterTreeNode;
import org.apache.jmeter.util.JMeterUtils;

import com.formdev.flatlaf.util.UIScale;

/**
 * Tabs above the element editor. Selecting an element opens it in a preview tab (italic) that the next selection
 * reuses; double-clicking the element or the tab keeps it open. Clicking a tab selects its element again, dragging
 * it changes the order, and a right click offers to close it or the tabs around it.
 * <p>
 * JMeter shows one editor at a time, bound to the tree selection, so tabs are a quick way back to the elements
 * you work on rather than independent editors.
 */
final class EditorTabs extends Surface {
    private static final long serialVersionUID = 1L;
    private static final int MAX_TABS = 15;
    private static final String SEPARATOR = "  ›  "; // $NON-NLS-1$

    private final JTree tree;
    private final List<Tab> tabs = new ArrayList<>();
    private final Surface strip = new Surface(new StripLayout(), ModernColors::explorer) {
        private static final long serialVersionUID = 1L;

        @Override
        public boolean isOptimizedDrawingEnabled() {
            return dragged == null; // a dragged tab overlaps its neighbors
        }
    };
    private final JLabel breadcrumb = new JLabel();
    private final JLabel kind = new JLabel();
    private transient JMeterTreeNode active;
    /** The tab being dragged, and where its left edge is. */
    private Tab dragged;
    private int dragLeft;
    private long shown;

    EditorTabs(JTree tree) {
        super(new BorderLayout(), ModernColors::explorer);
        this.tree = tree;
        JScrollPane stripScroll = new JScrollPane(strip, ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        stripScroll.setBorder(BorderFactory.createEmptyBorder());
        stripScroll.setWheelScrollingEnabled(false);
        stripScroll.addMouseWheelListener(e -> {
            Rectangle view = stripScroll.getViewport().getViewRect();
            int dx = e.getWheelRotation() * UIScale.scale(60);
            int max = Math.max(0, strip.getWidth() - view.width);
            stripScroll.getViewport().setViewPosition(new java.awt.Point(Math.max(0, Math.min(max, view.x + dx)), 0));
        });
        Surface.onThemeChange(() -> stripScroll.getViewport().setBackground(ModernColors.explorer()));
        add(stripScroll, BorderLayout.CENTER);

        Surface crumbs = new Surface(new BorderLayout(), ModernColors::editor).withLines(TOP);
        crumbs.setBorder(BorderFactory.createEmptyBorder(6, 16, 4, 16));
        breadcrumb.setFont(breadcrumb.getFont().deriveFont(breadcrumb.getFont().getSize2D() - 0.5f));
        kind.setFont(breadcrumb.getFont());
        crumbs.add(breadcrumb, BorderLayout.CENTER);
        crumbs.add(kind, BorderLayout.EAST);
        add(crumbs, BorderLayout.SOUTH);

        tree.addTreeSelectionListener(e -> {
            TreePath path = tree.getSelectionPath();
            if (path != null && path.getLastPathComponent() instanceof JMeterTreeNode node) {
                open(node);
            }
        });
        tree.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    pin(active);
                }
            }
        });
        tree.getModel().addTreeModelListener(new TreeModelListener() {
            @Override
            public void treeNodesChanged(TreeModelEvent e) {
                refresh();
            }

            @Override
            public void treeNodesInserted(TreeModelEvent e) {
                refresh();
            }

            @Override
            public void treeNodesRemoved(TreeModelEvent e) {
                prune();
            }

            @Override
            public void treeStructureChanged(TreeModelEvent e) {
                prune();
            }
        });
    }

    private void open(JMeterTreeNode node) {
        active = node;
        if (find(node) == null) {
            Tab preview = tabs.stream().filter(t -> t.preview).findFirst().orElse(null);
            if (preview != null) {
                preview.node = node;
            } else {
                tabs.add(new Tab(node));
                while (tabs.size() > MAX_TABS) {
                    // the order is the user's, so the place of a tab says nothing about its age
                    Tab oldest = tabs.stream().filter(t -> t.node != active)
                            .min(Comparator.comparingLong(t -> t.lastShown)).orElse(tabs.get(0));
                    tabs.remove(oldest);
                }
            }
        }
        Tab current = find(node);
        if (current != null) {
            current.lastShown = ++shown;
        }
        rebuild();
    }

    /**
     * Opens the element in a tab of its own, kept open, and shows it: the preview tab stays as it is.
     *
     * @param node element to open
     */
    void openInNewTab(JMeterTreeNode node) {
        Tab tab = find(node);
        if (tab == null) {
            tab = new Tab(node);
            tabs.add(tab);
        }
        tab.preview = false;
        select(node);
        rebuild();
    }

    /**
     * Opens the elements that follow a running test, such as live dashboards, in kept tabs, and shows the first.
     * Called when a test starts.
     *
     * @return whether there were any
     */
    boolean openRunViews() {
        List<JMeterTreeNode> views = new ArrayList<>();
        collectRunViews((JMeterTreeNode) tree.getModel().getRoot(), views);
        if (views.isEmpty()) {
            return false;
        }
        for (JMeterTreeNode node : views) {
            Tab tab = find(node);
            if (tab == null) {
                tab = new Tab(node);
                tabs.add(tab);
            }
            tab.preview = false;
        }
        select(views.get(0));
        rebuild();
        return true;
    }

    private static void collectRunViews(JMeterTreeNode node, List<JMeterTreeNode> views) {
        if (!node.isEnabled()) {
            return;
        }
        if (node.getTestElement() instanceof OpensOnTestStart) {
            views.add(node);
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            collectRunViews((JMeterTreeNode) node.getChildAt(i), views);
        }
    }

    private void pin(JMeterTreeNode node) {
        Tab tab = find(node);
        if (tab != null && tab.preview) {
            tab.preview = false;
            tab.repaint();
        }
    }

    private Tab find(JMeterTreeNode node) {
        for (Tab tab : tabs) {
            if (tab.node == node) {
                return tab;
            }
        }
        return null;
    }

    private void select(JMeterTreeNode node) {
        TreePath path = new TreePath(node.getPath());
        tree.setSelectionPath(path);
        tree.scrollPathToVisible(path);
    }

    private void close(Tab tab) {
        int index = tabs.indexOf(tab);
        tabs.remove(tab);
        if (tab.node == active && !tabs.isEmpty()) {
            select(tabs.get(Math.min(index, tabs.size() - 1)).node);
        }
        rebuild();
    }

    /** Closes tabs. If the shown one is among them, the given tab, which stays, is shown instead. */
    private void close(List<Tab> closing, Tab keep) {
        boolean showsClosed = closing.stream().anyMatch(t -> t.node == active);
        tabs.removeAll(closing);
        if (showsClosed) {
            select(keep.node);
        }
        rebuild();
    }

    private void showMenu(Tab tab, MouseEvent e) {
        int index = tabs.indexOf(tab);
        List<Tab> left = new ArrayList<>(tabs.subList(0, index));
        List<Tab> right = new ArrayList<>(tabs.subList(index + 1, tabs.size()));
        List<Tab> others = new ArrayList<>(left);
        others.addAll(right);
        JPopupMenu menu = new JPopupMenu();
        JMenuItem close = new JMenuItem(JMeterUtils.getResString("modern_tab_close")); // $NON-NLS-1$
        close.addActionListener(a -> close(tab));
        menu.add(close);
        menu.addSeparator();
        menu.add(closeItem("modern_tab_close_others", others, tab)); // $NON-NLS-1$
        menu.add(closeItem("modern_tab_close_left", left, tab)); // $NON-NLS-1$
        menu.add(closeItem("modern_tab_close_right", right, tab)); // $NON-NLS-1$
        menu.show(tab, e.getX(), e.getY());
    }

    private JMenuItem closeItem(String resource, List<Tab> closing, Tab keep) {
        JMenuItem item = new JMenuItem(JMeterUtils.getResString(resource));
        item.setEnabled(!closing.isEmpty());
        item.addActionListener(a -> close(closing, keep));
        return item;
    }

    /** Moves the dragged tab with the mouse; the others make room for it. */
    private void drag(Tab tab, int left) {
        int from = tabs.indexOf(tab);
        if (from < 0) {
            drop();
            return;
        }
        int total = 0;
        int[] others = new int[tabs.size() - 1];
        int i = 0;
        for (Tab t : tabs) {
            int width = t.getPreferredSize().width;
            total += width;
            if (t != tab) {
                others[i++] = width;
            }
        }
        if (dragged == null) {
            dragged = tab;
            strip.setComponentZOrder(tab, 0); // over the others
        }
        dragLeft = Math.max(0, Math.min(total - tab.getPreferredSize().width, left));
        tabs.remove(from);
        tabs.add(dropIndex(others, dragLeft), tab);
        strip.revalidate();
        strip.validate();
        strip.repaint();
        strip.scrollRectToVisible(tab.getBounds());
    }

    private void drop() {
        dragged = null;
        strip.revalidate();
        strip.repaint();
    }

    /**
     * @param others widths of the other tabs, in order
     * @param left where the left edge of the dragged tab is
     * @return the place among the others that is nearest to it
     */
    static int dropIndex(int[] others, int left) {
        int index = 0;
        int x = 0;
        while (index < others.length && left > x + others[index] / 2) {
            x += others[index];
            index++;
        }
        return index;
    }

    private void prune() {
        Object root = tree.getModel().getRoot();
        tabs.removeIf(t -> t.node.getRoot() != root);
        if (active != null && active.getRoot() != root) {
            active = null;
        }
        rebuild();
    }

    private void rebuild() {
        // tabs that stay are not removed: that would end a drag
        for (Component c : strip.getComponents()) {
            if (!tabs.contains(c)) {
                strip.remove(c);
            }
        }
        for (Tab tab : tabs) {
            if (tab.getParent() != strip) {
                strip.add(tab);
            }
        }
        if (dragged != null && !tabs.contains(dragged)) {
            dragged = null;
        }
        strip.revalidate();
        refresh();
        Tab current = find(active);
        if (current != null) {
            SwingUtilities.invokeLater(() -> strip.scrollRectToVisible(current.getBounds()));
        }
    }

    private void refresh() {
        strip.repaint();
        if (active == null) {
            breadcrumb.setText(" ");
            kind.setText("");
            return;
        }
        StringBuilder text = new StringBuilder("<html>"); // $NON-NLS-1$
        TreeNode[] path = active.getPath();
        String muted = hex(ModernColors.muted());
        for (int i = 1; i < path.length; i++) {
            String name = escape(((JMeterTreeNode) path[i]).getName());
            if (i < path.length - 1) {
                text.append("<span style='color:").append(muted).append("'>").append(name) // $NON-NLS-1$ // $NON-NLS-2$
                        .append(SEPARATOR).append("</span>"); // $NON-NLS-1$
            } else {
                text.append("<b>").append(name).append("</b>"); // $NON-NLS-1$ // $NON-NLS-2$
            }
        }
        breadcrumb.setText(text.toString());
        String label;
        try {
            label = active.getStaticLabel();
        } catch (RuntimeException e) {
            label = "";
        }
        kind.setText(label);
        kind.setForeground(ModernColors.muted());
        kind.setIcon(ElementKind.iconFor(active.getTestElement(), 14));
        kind.setIconTextGap(UIScale.scale(6));
        if (!active.isEnabled()) {
            kind.setText(label + "  ·  " + JMeterUtils.getResString("modern_disabled")); // $NON-NLS-1$ // $NON-NLS-2$
        }
    }

    private static String hex(java.awt.Color c) {
        return String.format(java.util.Locale.ROOT, "#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue()); // $NON-NLS-1$
    }

    private static String escape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); // $NON-NLS-1$ // $NON-NLS-2$
    }

    /** Places the tabs side by side in their order, and the dragged one where the mouse holds it. */
    private final class StripLayout implements LayoutManager {
        @Override
        public void addLayoutComponent(String name, Component comp) {
            // the order comes from the list of tabs
        }

        @Override
        public void removeLayoutComponent(Component comp) {
            // the order comes from the list of tabs
        }

        @Override
        public Dimension preferredLayoutSize(Container parent) {
            int width = 0;
            for (Tab tab : tabs) {
                width += tab.getPreferredSize().width;
            }
            return new Dimension(width, UIScale.scale(Tab.HEIGHT));
        }

        @Override
        public Dimension minimumLayoutSize(Container parent) {
            return preferredLayoutSize(parent);
        }

        @Override
        public void layoutContainer(Container parent) {
            int x = 0;
            for (Tab tab : tabs) {
                Dimension size = tab.getPreferredSize();
                tab.setBounds(tab == dragged ? dragLeft : x, 0, size.width, size.height);
                x += size.width;
            }
        }
    }

    /** One tab: element icon, name and a close button shown on hover and on the active tab. */
    private final class Tab extends JComponent {
        private static final long serialVersionUID = 1L;
        private static final int MAX_TEXT = 180;
        private static final int HEIGHT = 36;

        private transient JMeterTreeNode node;
        private boolean preview = true;
        private boolean hover;
        private boolean hoverClose;
        private long lastShown;
        /** Where in the tab the mouse was pressed; -1 when a drag can't start. */
        private int grabX = -1;
        private boolean menuShown;
        private final transient TablerIcon closeIcon = TablerIcon.of("x", 14).withColor(ModernColors::muted); // $NON-NLS-1$

        Tab(JMeterTreeNode node) {
            this.node = node;
            setToolTipText(""); // enables getToolTipText(MouseEvent)
            MouseAdapter mouse = new TabMouse();
            addMouseListener(mouse);
            addMouseMotionListener(mouse);
        }

        /** Click, drag, right-click menu and hover of a tab. */
        private final class TabMouse extends MouseAdapter {
            @Override
            public void mouseEntered(MouseEvent e) {
                hover = true;
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hover = false;
                hoverClose = false;
                repaint();
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                boolean onClose = closeBounds().contains(e.getPoint());
                if (onClose != hoverClose) {
                    hoverClose = onClose;
                    repaint();
                }
            }

            @Override
            public void mousePressed(MouseEvent e) {
                menuShown = false;
                grabX = SwingUtilities.isLeftMouseButton(e) && !e.isPopupTrigger()
                        && !closeBounds().contains(e.getPoint()) ? e.getX() : -1;
                menu(e);
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (grabX < 0 || dragged == null && Math.abs(e.getX() - grabX) < DragSource.getDragThreshold()) {
                    return;
                }
                drag(Tab.this, getX() + e.getX() - grabX);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                grabX = -1;
                if (dragged != null) {
                    drop();
                }
                menu(e);
            }

            private void menu(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    menuShown = true;
                    showMenu(Tab.this, e);
                }
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                if (menuShown) {
                    return; // Ctrl+click opens the menu on macOS
                }
                if (SwingUtilities.isMiddleMouseButton(e)
                        || (SwingUtilities.isLeftMouseButton(e) && closeBounds().contains(e.getPoint()))) {
                    close(Tab.this);
                } else if (SwingUtilities.isLeftMouseButton(e)) {
                    if (e.getClickCount() == 2) {
                        pin(Tab.this.node);
                    }
                    select(Tab.this.node);
                }
            }
        }

        @Override
        public String getToolTipText(MouseEvent event) {
            return node.getName();
        }

        private Font tabFont() {
            Font f = EditorTabs.this.getFont();
            if (f == null) {
                f = new JLabel().getFont();
            }
            return preview ? f.deriveFont(Font.ITALIC) : f;
        }

        private String text(FontMetrics fm) {
            String name = node.getName() == null || node.getName().isBlank() ? " " : node.getName(); // $NON-NLS-1$
            int max = UIScale.scale(MAX_TEXT);
            if (fm.stringWidth(name) <= max) {
                return name;
            }
            String dots = "…"; // $NON-NLS-1$
            int end = name.length();
            while (end > 1 && fm.stringWidth(name.substring(0, end) + dots) > max) {
                end--;
            }
            return name.substring(0, end) + dots;
        }

        @Override
        public Dimension getPreferredSize() {
            FontMetrics fm = getFontMetrics(tabFont());
            // the icon of an HTTP request, its method, is wider than the others
            int iconWidth = ElementKind.iconFor(node.getTestElement(), 16).getIconWidth();
            int w = UIScale.scale(12) + iconWidth + UIScale.scale(8) + fm.stringWidth(text(fm))
                    + UIScale.scale(10) + closeIcon.getIconWidth() + UIScale.scale(10);
            return new Dimension(w, UIScale.scale(HEIGHT));
        }

        private Rectangle closeBounds() {
            int s = closeIcon.getIconWidth();
            return new Rectangle(getWidth() - UIScale.scale(10) - s, (getHeight() - s) / 2, s, s);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                boolean isActive = node == active;
                int w = getWidth();
                int h = getHeight();
                if (isActive) {
                    g2.setColor(ModernColors.editor());
                    g2.fillRect(0, 0, w, h);
                    g2.setColor(ModernColors.accent());
                    g2.fillRect(0, h - UIScale.scale(2), w, UIScale.scale(2));
                } else {
                    if (dragged == this) {
                        g2.setColor(ModernColors.explorer()); // hides the tab under it
                        g2.fillRect(0, 0, w, h);
                    }
                    if (hover || dragged == this) {
                        g2.setColor(ModernColors.hover());
                        g2.fillRect(0, 0, w, h);
                    }
                }
                g2.setColor(ModernColors.separator());
                g2.fillRect(w - 1, UIScale.scale(8), 1, h - UIScale.scale(16));

                Icon icon = ElementKind.iconFor(node.getTestElement(), 16);
                if (!node.isEnabled() && icon instanceof TablerIcon tabler) {
                    icon = tabler.disabled();
                }
                int x = UIScale.scale(12);
                icon.paintIcon(this, g2, x, (h - icon.getIconHeight()) / 2);
                x += icon.getIconWidth() + UIScale.scale(8);

                g2.setFont(tabFont());
                FontMetrics fm = g2.getFontMetrics();
                g2.setColor(isActive ? ModernColors.foreground() : ModernColors.muted());
                g2.drawString(text(fm), x, (h - fm.getHeight()) / 2 + fm.getAscent());

                if (isActive || hover) {
                    Rectangle cb = closeBounds();
                    if (hoverClose) {
                        g2.setColor(ModernColors.hover());
                        int pad = UIScale.scale(3);
                        g2.fillRoundRect(cb.x - pad, cb.y - pad, cb.width + 2 * pad, cb.height + 2 * pad,
                                UIScale.scale(6), UIScale.scale(6));
                    }
                    closeIcon.paintIcon(this, g2, cb.x, cb.y);
                }
            } finally {
                g2.dispose();
            }
        }
    }
}
