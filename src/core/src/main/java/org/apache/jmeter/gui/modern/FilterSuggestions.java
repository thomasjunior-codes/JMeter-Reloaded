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
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.HierarchyBoundsAdapter;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.Popup;
import javax.swing.PopupFactory;
import javax.swing.ScrollPaneConstants;
import javax.swing.UIManager;
import javax.swing.tree.TreeNode;
import javax.swing.tree.TreePath;

import org.apache.jmeter.gui.tree.JMeterTreeNode;
import org.apache.jmeter.util.JMeterUtils;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

/**
 * Suggestions under the explorer filter box: the elements whose name matches, with their icon, type and place in
 * the plan. Arrow keys move through them, Enter or a click opens one. The text field keeps the focus throughout.
 */
final class FilterSuggestions {
    private static final int MAX_ROWS = 8;
    private static final String PATH_SEPARATOR = "  ›  "; // $NON-NLS-1$

    private final JTextField field;
    private final JTree tree;
    private final ExplorerFilter filter;
    private final DefaultListModel<JMeterTreeNode> model = new DefaultListModel<>();
    private final JList<JMeterTreeNode> list = new JList<>(model);
    private final JScrollPane scroll = new JScrollPane(list, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
            ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    private final JPanel content = new JPanel(new BorderLayout());
    private final JLabel footer = new JLabel();
    private Popup popup;

    FilterSuggestions(JTextField field, JTree tree, ExplorerFilter filter) {
        this.field = field;
        this.tree = tree;
        this.filter = filter;
        list.setFocusable(false);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new Renderer());
        list.putClientProperty(FlatClientProperties.STYLE, "selectionArc: 10; selectionInsets: 0,4,0,4"); // $NON-NLS-1$
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int index = list.locationToIndex(e.getPoint());
                if (index >= 0) {
                    choose(model.get(index));
                }
            }
        });
        list.addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int index = list.locationToIndex(e.getPoint());
                if (index >= 0 && index != list.getSelectedIndex()) {
                    list.setSelectedIndex(index);
                }
            }
        });
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        footer.setBorder(BorderFactory.createEmptyBorder(6, 14, 2, 14));
        content.add(scroll, BorderLayout.CENTER);
        content.add(footer, BorderLayout.SOUTH);
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                hide();
            }

            @Override
            public void focusGained(FocusEvent e) {
                update();
            }
        });
        field.addHierarchyBoundsListener(new HierarchyBoundsAdapter() {
            @Override
            public void ancestorMoved(HierarchyEvent e) {
                hide();
            }

            @Override
            public void ancestorResized(HierarchyEvent e) {
                hide();
            }
        });
    }

    boolean isShowing() {
        return popup != null;
    }

    /** Shows the matches of the current filter, or hides the list when there are none. */
    void update() {
        hide();
        List<JMeterTreeNode> matches = filter.getMatches();
        if (!filter.isActive() || matches.isEmpty() || !field.isShowing() || !field.hasFocus()) {
            return;
        }
        model.clear();
        for (JMeterTreeNode node : matches) {
            model.addElement(node);
        }
        list.setSelectedIndex(0);

        Color background = UIManager.getColor("PopupMenu.background"); // $NON-NLS-1$
        content.setBackground(background);
        list.setBackground(background);
        scroll.getViewport().setBackground(background);
        content.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ModernColors.separator()),
                BorderFactory.createEmptyBorder(6, 2, 6, 2)));
        footer.setForeground(ModernColors.muted());
        footer.setFont(field.getFont().deriveFont(field.getFont().getSize2D() - 1f));
        footer.setText(JMeterUtils.getResString("modern_explorer_suggestions") // $NON-NLS-1$
                .replace("{0}", Integer.toString(matches.size()))); // $NON-NLS-1$

        int row = list.getCellRenderer().getListCellRendererComponent(list, model.get(0), 0, false, false)
                .getPreferredSize().height;
        int rows = Math.min(MAX_ROWS, matches.size());
        // wider than the box: the second line shows where the element is
        int width = Math.max(field.getWidth(), UIScale.scale(400));
        content.setPreferredSize(new Dimension(width,
                rows * row + footer.getPreferredSize().height + UIScale.scale(14)));
        Point at = field.getLocationOnScreen();
        popup = PopupFactory.getSharedInstance().getPopup(field, content, at.x, at.y + field.getHeight() + UIScale.scale(4));
        popup.show();
    }

    void hide() {
        if (popup != null) {
            popup.hide();
            popup = null;
        }
    }

    /** Moves the highlighted suggestion. */
    void move(int delta) {
        int size = model.getSize();
        if (popup == null || size == 0) {
            return;
        }
        int index = Math.floorMod(list.getSelectedIndex() + delta, size);
        list.setSelectedIndex(index);
        list.ensureIndexIsVisible(index);
    }

    /** Opens the highlighted suggestion; returns {@code false} when the list is not shown. */
    boolean chooseSelected() {
        JMeterTreeNode node = popup == null ? null : list.getSelectedValue();
        if (node == null) {
            return false;
        }
        choose(node);
        return true;
    }

    private void choose(JMeterTreeNode node) {
        hide();
        TreePath path = new TreePath(node.getPath());
        tree.setSelectionPath(path);
        tree.scrollPathToVisible(path);
    }

    /** Two lines: the element name with the match in bold, then its type and place in the plan. */
    private final class Renderer extends JPanel implements ListCellRenderer<JMeterTreeNode> {
        private static final long serialVersionUID = 1L;
        private final JLabel name = new JLabel();
        private final JLabel where = new JLabel();

        Renderer() {
            super(new BorderLayout(0, 2));
            setBorder(BorderFactory.createEmptyBorder(7, 12, 7, 12));
            name.setIconTextGap(UIScale.scale(10));
            add(name, BorderLayout.NORTH);
            add(where, BorderLayout.SOUTH);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends JMeterTreeNode> l, JMeterTreeNode node,
                int index, boolean selected, boolean focused) {
            setOpaque(selected);
            setBackground(UIManager.getColor("List.selectionBackground")); // $NON-NLS-1$
            Color text = selected ? UIManager.getColor("List.selectionForeground") : UIManager.getColor("List.foreground"); // $NON-NLS-1$ // $NON-NLS-2$
            name.setForeground(text);
            name.setFont(field.getFont());
            Color accent = ModernColors.accent();
            Color detail = ModernColors.muted();
            Icon icon = ElementKind.iconFor(node.getTestElement(), 16);
            if (selected) {
                // the selection of the high contrast theme is the accent itself
                Color background = getBackground();
                icon = ElementKind.onSelection(icon, background, text);
                accent = EditorPolish.contrast(accent, background) < 3 ? text : accent;
                detail = EditorPolish.contrast(detail, background) < 3 ? text : detail;
            }
            name.setIcon(icon);
            name.setText(highlight(node.getName(), accent));
            where.setForeground(detail);
            where.setFont(field.getFont().deriveFont(field.getFont().getSize2D() - 1.5f));
            where.setBorder(BorderFactory.createEmptyBorder(0, UIScale.scale(26), 0, 0));
            where.setText(describe(node));
            return this;
        }

        private String highlight(String text, Color color) {
            String s = text == null ? "" : text;
            String query = field.getText().trim().toLowerCase(Locale.ROOT);
            int at = query.isEmpty() ? -1 : s.toLowerCase(Locale.ROOT).indexOf(query);
            if (at < 0) {
                return "<html>" + escape(s) + "</html>"; // $NON-NLS-1$ // $NON-NLS-2$
            }
            String accent = String.format(Locale.ROOT, "#%06x", color.getRGB() & 0xFFFFFF); // $NON-NLS-1$
            return "<html>" + escape(s.substring(0, at)) // $NON-NLS-1$
                    + "<b><font color='" + accent + "'>" + escape(s.substring(at, at + query.length())) + "</font></b>"
                    + escape(s.substring(at + query.length())) + "</html>"; // $NON-NLS-1$
        }

        private static String describe(JMeterTreeNode node) {
            StringBuilder text = new StringBuilder();
            try {
                text.append(node.getStaticLabel());
            } catch (RuntimeException e) {
                // a plugin GUI that fails: show the place only
            }
            TreeNode[] path = node.getPath();
            // skip the invisible root, the test plan (the same for all) and the element itself
            StringBuilder place = new StringBuilder();
            for (int i = 2; i < path.length - 1; i++) {
                if (place.length() > 0) {
                    place.append(PATH_SEPARATOR);
                }
                place.append(((JMeterTreeNode) path[i]).getName());
            }
            if (place.length() > 0) {
                text.append(text.length() > 0 ? "  ·  " : "").append(place); // $NON-NLS-1$ // $NON-NLS-2$
            }
            return text.toString();
        }
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
