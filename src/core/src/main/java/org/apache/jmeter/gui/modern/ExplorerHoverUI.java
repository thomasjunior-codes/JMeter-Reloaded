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
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;

import javax.swing.JComponent;
import javax.swing.JLayer;
import javax.swing.JPopupMenu;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.plaf.LayerUI;
import javax.swing.tree.TreePath;

import org.apache.jmeter.gui.tree.JMeterTreeNode;

import com.formdev.flatlaf.util.UIScale;

/**
 * Hover effects of the explorer tree, painted over the tree without changing it: a soft highlight on the row
 * under the mouse and a "more actions" button at its right end that opens the element's context menu.
 */
final class ExplorerHoverUI extends LayerUI<JTree> {
    private static final long serialVersionUID = 1L;

    private final transient TablerIcon dots = TablerIcon.of("dots", 16).withColor(ModernColors::muted); // $NON-NLS-1$
    private int hoverRow = -1;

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

    @Override
    public void paint(Graphics g, JComponent c) {
        super.paint(g, c);
        JTree tree = (JTree) ((JLayer<?>) c).getView();
        if (hoverRow < 0 || hoverRow >= tree.getRowCount()) {
            return;
        }
        Rectangle row = tree.getRowBounds(hoverRow);
        if (row == null) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Rectangle visible = tree.getVisibleRect();
            Point origin = SwingUtilities.convertPoint(tree, 0, 0, c);
            g2.translate(origin.x, origin.y);
            if (!tree.isRowSelected(hoverRow)) {
                int inset = UIScale.scale(4);
                int arc = UIScale.scale(10);
                g2.setColor(ModernColors.withAlpha(ModernColors.foreground(), ModernColors.isDark() ? 16 : 13));
                g2.fillRoundRect(visible.x + inset, row.y, visible.width - 2 * inset, row.height, arc, arc);
            }
            Rectangle d = dotsBounds(tree, row);
            dots.paintIcon(tree, g2, d.x, d.y);
        } finally {
            g2.dispose();
        }
    }

    private Rectangle dotsBounds(JTree tree, Rectangle row) {
        Rectangle visible = tree.getVisibleRect();
        int s = dots.getIconWidth();
        int x = visible.x + visible.width - s - UIScale.scale(10);
        int y = row.y + (row.height - s) / 2;
        return new Rectangle(x, y, s, s);
    }

    @Override
    protected void processMouseMotionEvent(MouseEvent e, JLayer<? extends JTree> layer) {
        JTree tree = layer.getView();
        Point p = SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), tree);
        setHoverRow(layer, rowAt(tree, p));
    }

    @Override
    protected void processMouseEvent(MouseEvent e, JLayer<? extends JTree> layer) {
        JTree tree = layer.getView();
        if (e.getID() == MouseEvent.MOUSE_EXITED) {
            setHoverRow(layer, -1);
            return;
        }
        if (e.getID() != MouseEvent.MOUSE_PRESSED || !SwingUtilities.isLeftMouseButton(e)) {
            return;
        }
        Point p = SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), tree);
        int row = rowAt(tree, p);
        if (row < 0) {
            return;
        }
        Rectangle d = dotsBounds(tree, tree.getRowBounds(row));
        d.grow(UIScale.scale(4), UIScale.scale(4));
        if (!d.contains(p)) {
            return;
        }
        e.consume();
        TreePath path = tree.getPathForRow(row);
        tree.setSelectionPath(path);
        if (path.getLastPathComponent() instanceof JMeterTreeNode node) {
            SwingUtilities.invokeLater(() -> {
                JPopupMenu popup = node.createPopupMenu();
                if (popup != null) {
                    popup.show(tree, d.x, d.y + d.height);
                }
            });
        }
    }

    private static int rowAt(JTree tree, Point p) {
        int row = tree.getClosestRowForLocation(p.x, p.y);
        Rectangle bounds = row >= 0 ? tree.getRowBounds(row) : null;
        if (bounds == null || p.y < bounds.y || p.y >= bounds.y + bounds.height) {
            return -1;
        }
        return row;
    }

    private void setHoverRow(JLayer<? extends JTree> layer, int row) {
        if (row != hoverRow) {
            hoverRow = row;
            layer.repaint();
        }
    }
}
