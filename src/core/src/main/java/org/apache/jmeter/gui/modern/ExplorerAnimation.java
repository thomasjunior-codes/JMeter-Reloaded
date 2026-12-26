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
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import javax.swing.Icon;
import javax.swing.JLayer;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeWillExpandListener;
import javax.swing.plaf.basic.BasicTreeUI;
import javax.swing.tree.TreePath;

import com.formdev.flatlaf.util.Animator;
import com.formdev.flatlaf.util.CubicBezierEasing;

/**
 * Animates the explorer tree when elements expand or collapse: the children unfold from under their parent, the
 * rows below slide, and the chevron turns.
 * <p>
 * The tree itself changes at once, as always; only its painting catches up. Before the first change a picture of the
 * visible rows is kept, because collapsed rows can't be painted any more. When the next frame is painted the rows
 * before and after are compared, so everything that changed in one go (Expand All, for one) moves together.
 * Changes of the tree model, such as loading a plan, are not animated.
 * Start JMeter with {@code -Dflatlaf.animation=false} to turn the animation off.
 */
final class ExplorerAnimation {
    private static final int DURATION = 180;

    /** What happens to a block of consecutive rows. */
    enum Change { KEPT, ADDED, REMOVED }

    /**
     * A block of consecutive rows.
     *
     * @param change what happens to the rows
     * @param before first row in the tree before the change; for added rows, the row they are inserted at
     * @param after  first row in the tree after the change; for removed rows, the row they were removed at
     * @param count  number of rows
     */
    record Block(Change change, int before, int after, int count) { }

    /** The tree as it was before the change. */
    private record Snapshot(List<Object> rows, BufferedImage image, double scaleX, double scaleY, Rectangle visible) { }

    private final JTree tree;
    private final JLayer<JTree> layer;
    private final Animator animator;
    /** The elements that expand or collapse. */
    private final Set<Object> toggled = Collections.newSetFromMap(new IdentityHashMap<>());
    private Snapshot snapshot;
    /** Set once the change is complete and the blocks are known. */
    private List<Block> blocks;
    /** The change is complete: the next frame starts the animation. */
    private boolean ready;
    /** The model changes, so expanding rows is part of a larger change. */
    private boolean modelChanging;
    private boolean fade;
    private float fraction;

    ExplorerAnimation(JTree tree, JLayer<JTree> layer) {
        this.tree = tree;
        this.layer = layer;
        animator = new Animator(DURATION, new Animator.TimingTarget() {
            @Override
            public void timingEvent(float f) {
                fraction = f;
                layer.repaint();
            }

            @Override
            public void end() {
                finish();
            }
        });
        animator.setInterpolator(CubicBezierEasing.EASE_OUT);
        tree.addTreeWillExpandListener(new TreeWillExpandListener() {
            @Override
            public void treeWillExpand(TreeExpansionEvent e) {
                willToggle(e.getPath());
            }

            @Override
            public void treeWillCollapse(TreeExpansionEvent e) {
                willToggle(e.getPath());
            }
        });
    }

    /** Makes the chevrons of the tree turn. A new look and feel installs its own, so this is called again then. */
    void installChevrons(BasicTreeUI ui) {
        Icon collapsed = ui.getCollapsedIcon();
        if (collapsed == null || collapsed instanceof Chevron) {
            return;
        }
        ui.setExpandedIcon(new Chevron(ui.getExpandedIcon(), collapsed, true));
        ui.setCollapsedIcon(new Chevron(collapsed, collapsed, false));
    }

    /** The elements of the tree change: shows the new tree without animation. */
    void modelChanged() {
        finish();
        if (!modelChanging) {
            modelChanging = true;
            SwingUtilities.invokeLater(() -> modelChanging = false);
        }
    }

    private void willToggle(TreePath path) {
        if (modelChanging || !Animator.useAnimation() || !layer.isShowing() || tree.getRowHeight() <= 0) {
            return;
        }
        if (snapshot == null || ready) {
            // a new change: what is still moving jumps to its place
            finish();
            snapshot = takeSnapshot();
            if (snapshot == null) {
                return;
            }
            Snapshot taken = snapshot;
            SwingUtilities.invokeLater(() -> {
                if (snapshot == taken) {
                    ready = true;
                    layer.repaint();
                }
            });
        }
        toggled.add(path.getLastPathComponent());
    }

    private void finish() {
        boolean active = snapshot != null;
        snapshot = null;
        blocks = null;
        ready = false;
        toggled.clear();
        animator.cancel();
        if (active) {
            layer.repaint();
        }
    }

    private Snapshot takeSnapshot() {
        Rectangle visible = tree.getVisibleRect();
        GraphicsConfiguration gc = layer.getGraphicsConfiguration();
        if (visible.isEmpty() || gc == null) {
            return null;
        }
        AffineTransform scale = gc.getDefaultTransform();
        BufferedImage image = gc.createCompatibleImage((int) Math.ceil(visible.width * scale.getScaleX()),
                (int) Math.ceil(visible.height * scale.getScaleY()));
        Graphics2D g = image.createGraphics();
        try {
            g.scale(scale.getScaleX(), scale.getScaleY());
            g.setColor(ModernColors.explorer());
            g.fillRect(0, 0, visible.width, visible.height);
            g.translate(-visible.x, -visible.y);
            g.setClip(visible);
            layer.paint(g);
        } finally {
            g.dispose();
        }
        return new Snapshot(rows(), image, scale.getScaleX(), scale.getScaleY(), visible);
    }

    private List<Object> rows() {
        int count = tree.getRowCount();
        List<Object> rows = new ArrayList<>(count);
        for (int row = 0; row < count; row++) {
            rows.add(tree.getPathForRow(row).getLastPathComponent());
        }
        return rows;
    }

    /** Compares the rows of the tree before and after a change that keeps their order. */
    static List<Block> compare(List<?> before, List<?> after) {
        Set<Object> old = Collections.newSetFromMap(new IdentityHashMap<>());
        old.addAll(before);
        Set<Object> current = Collections.newSetFromMap(new IdentityHashMap<>());
        current.addAll(after);
        List<Block> result = new ArrayList<>();
        int b = 0;
        int a = 0;
        while (b < before.size() || a < after.size()) {
            int fromB = b;
            int fromA = a;
            while (b < before.size() && !current.contains(before.get(b))) {
                b++;
            }
            if (b > fromB) {
                result.add(new Block(Change.REMOVED, fromB, a, b - fromB));
            }
            while (a < after.size() && !old.contains(after.get(a))) {
                a++;
            }
            if (a > fromA) {
                result.add(new Block(Change.ADDED, b, fromA, a - fromA));
            }
            fromB = b;
            fromA = a;
            while (b < before.size() && a < after.size() && before.get(b) == after.get(a)) {
                b++;
                a++;
            }
            if (b > fromB) {
                result.add(new Block(Change.KEPT, fromB, fromA, b - fromB));
            } else if (a == fromA && b < before.size() && a < after.size()
                    && current.contains(before.get(b)) && old.contains(after.get(a))) {
                // the order changed, which expanding and collapsing never does
                return List.of();
            }
        }
        return result;
    }

    /** Compares the trees and starts moving; returns false when there is nothing to show. */
    private boolean start(Rectangle visible) {
        List<Block> changes = compare(snapshot.rows(), rows());
        Block first = changes.stream().filter(block -> block.change() != Change.KEPT).findFirst().orElse(null);
        if (first == null) {
            return false;
        }
        int height = tree.getRowHeight();
        int top = tree.getInsets().top;
        // rows can only unfold from a row that is on the screen: otherwise the old rows fade into the new ones
        fade = top + first.before() * height < snapshot.visible().y || top + first.after() * height < visible.y;
        blocks = changes;
        fraction = 0;
        animator.start();
        return true;
    }

    /**
     * Paints the tree.
     *
     * @param g       graphics of the layer
     * @param painter paints the tree as it is now
     */
    void paint(Graphics g, Consumer<Graphics> painter) {
        Rectangle visible = tree.getVisibleRect();
        if (snapshot != null && ready && blocks == null && !start(visible)) {
            snapshot = null;
            ready = false;
            toggled.clear();
        }
        if (snapshot == null) {
            painter.accept(g);
        } else if (blocks == null) {
            // still changing
            paintSnapshot(g, visible.x, visible.y, 1);
        } else if (fade) {
            painter.accept(g);
            paintSnapshot(g, visible.x, visible.y, 1 - fraction);
        } else {
            paintBlocks(g, visible, painter);
        }
    }

    private void paintBlocks(Graphics g, Rectangle visible, Consumer<Graphics> painter) {
        g.setColor(ModernColors.explorer());
        g.fillRect(visible.x, visible.y, visible.width, visible.height);
        int rowHeight = tree.getRowHeight();
        int top = tree.getInsets().top;
        // when the tree scrolled too, start from where the rows were on the screen
        int y = top + Math.round((visible.y - snapshot.visible().y) * (1 - fraction));
        for (Block block : blocks) {
            int full = block.count() * rowHeight;
            // what doesn't fit on the screen needs no time to unfold
            int most = Math.min(full, visible.height);
            int height = switch (block.change()) {
                case KEPT -> full;
                case ADDED -> Math.round(most * fraction);
                case REMOVED -> Math.round(most * (1 - fraction));
            };
            if (height > 0 && y < visible.y + visible.height && y + height > visible.y) {
                Graphics part = g.create();
                try {
                    part.clipRect(visible.x, y, visible.width, height);
                    if (block.change() == Change.REMOVED) {
                        int was = top + block.before() * rowHeight;
                        paintSnapshot(part, visible.x, y + snapshot.visible().y - was, 1);
                    } else {
                        part.translate(0, y - top - block.after() * rowHeight);
                        painter.accept(part);
                    }
                } finally {
                    part.dispose();
                }
            }
            y += height;
        }
    }

    private void paintSnapshot(Graphics g, int x, int y, float alpha) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            if (alpha < 1) {
                g2.setComposite(AlphaComposite.SrcOver.derive(Math.max(0, alpha)));
            }
            g2.translate(x, y);
            g2.scale(1 / snapshot.scaleX(), 1 / snapshot.scaleY());
            g2.drawImage(snapshot.image(), 0, 0, null);
        } finally {
            g2.dispose();
        }
    }

    /** The chevron of an element, turned while the element expands or collapses. */
    private final class Chevron implements Icon {
        private final Icon resting;
        private final Icon collapsed;
        private final boolean expanded;

        private Chevron(Icon resting, Icon collapsed, boolean expanded) {
            this.resting = resting;
            this.collapsed = collapsed;
            this.expanded = expanded;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            if (blocks == null || !turns(x, y)) {
                resting.paintIcon(c, g, x, y);
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.rotate(Math.PI / 2 * (expanded ? fraction : 1 - fraction),
                        x + collapsed.getIconWidth() / 2.0, y + collapsed.getIconHeight() / 2.0);
                collapsed.paintIcon(c, g2, x, y);
            } finally {
                g2.dispose();
            }
        }

        private boolean turns(int x, int y) {
            TreePath path = tree.getClosestPathForLocation(x, y + getIconHeight() / 2);
            return path != null && toggled.contains(path.getLastPathComponent());
        }

        @Override
        public int getIconWidth() {
            return resting.getIconWidth();
        }

        @Override
        public int getIconHeight() {
            return resting.getIconHeight();
        }
    }
}
