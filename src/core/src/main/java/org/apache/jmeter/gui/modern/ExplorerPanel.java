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
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JLayer;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.TreeModelEvent;
import javax.swing.event.TreeModelListener;
import javax.swing.plaf.basic.BasicTreeUI;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreeNode;
import javax.swing.tree.TreePath;

import org.apache.jmeter.gui.action.ActionNames;
import org.apache.jmeter.gui.action.ActionRouter;
import org.apache.jmeter.gui.tree.JMeterTreeNode;
import org.apache.jmeter.util.JMeterUtils;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

/**
 * Explorer of the test plan, in the style of Postman's collection sidebar: plan name with add and more-actions
 * buttons, a filter box, and the element tree with type icons, HTTP method badges and per-row action menus.
 */
final class ExplorerPanel extends Surface {
    private static final long serialVersionUID = 1L;
    /** Row height of the explorer, compact as in VS Code. */
    private static final int ROW_HEIGHT = 22;
    /** From the icon of an element to the chevron of its children: puts the chevron under the icon's middle. */
    private static final int LEFT_INDENT = 8;
    /** From the chevron of an element to its icon. */
    private static final int RIGHT_INDENT = 10;

    private final JTree tree;
    private final transient ExplorerFilter filter = new ExplorerFilter();
    private final JLabel planName = new JLabel();
    private final JTextField filterField = new JTextField();
    private final JLabel matchCount = new JLabel();
    private final transient FilterSuggestions suggestions;
    private int matchIndex = -1;

    private final ExplorerHoverUI hoverUI = new ExplorerHoverUI();

    /** Sets what a middle click on an element does: open it in a tab of its own. */
    void setOpenInNewTab(Consumer<JMeterTreeNode> openInNewTab) {
        hoverUI.setOpenInNewTab(openInNewTab);
    }

    ExplorerPanel(JTree tree) {
        super(new BorderLayout(), ModernColors::explorer);
        this.tree = tree;
        suggestions = new FilterSuggestions(filterField, tree, filter);
        withLines(RIGHT);
        add(createHeader(), BorderLayout.NORTH);

        ExplorerCellRenderer renderer = new ExplorerCellRenderer(filter);
        tree.setCellRenderer(renderer);
        ExplorerRename.install(tree, renderer);
        tree.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        JLayer<JTree> layer = new JLayer<>(tree, hoverUI);
        ExplorerAnimation animation = new ExplorerAnimation(tree, layer);
        hoverUI.setAnimation(animation);
        // the same step for every level; a new look and feel installs its own values, so they are set again
        Runnable layout = () -> {
            if (tree.getUI() instanceof BasicTreeUI ui) {
                ui.setLeftChildIndent(UIScale.scale(LEFT_INDENT));
                ui.setRightChildIndent(UIScale.scale(RIGHT_INDENT));
                animation.installChevrons(ui);
            }
            tree.setRowHeight(UIScale.scale(ROW_HEIGHT));
        };
        layout.run();
        tree.addPropertyChangeListener("UI", e -> SwingUtilities.invokeLater(layout)); // $NON-NLS-1$
        JScrollPane scroll = new JScrollPane(layer);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        Surface.onThemeChange(() -> {
            tree.setBackground(ModernColors.explorer());
            scroll.getViewport().setBackground(ModernColors.explorer());
            scroll.setBackground(ModernColors.explorer());
        });
        add(scroll, BorderLayout.CENTER);
        setMinimumSize(new Dimension(UIScale.scale(180), 0));
        setPreferredSize(new Dimension(UIScale.scale(ModernShell.EXPLORER_WIDTH), 0));

        tree.getModel().addTreeModelListener(new TreeModelListener() {
            @Override
            public void treeNodesChanged(TreeModelEvent e) {
                modelChanged();
            }

            @Override
            public void treeNodesInserted(TreeModelEvent e) {
                animation.modelChanged();
                modelChanged();
            }

            @Override
            public void treeNodesRemoved(TreeModelEvent e) {
                animation.modelChanged();
                modelChanged();
            }

            @Override
            public void treeStructureChanged(TreeModelEvent e) {
                animation.modelChanged();
                modelChanged();
            }
        });
        modelChanged();
    }

    private JComponent createHeader() {
        Surface header = new Surface(null, ModernColors::explorer);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setBorder(BorderFactory.createEmptyBorder(10, 12, 8, 8));

        Surface titleRow = new Surface(new BorderLayout(), ModernColors::explorer);
        planName.setIcon(TablerIcon.of("flask", 16).withColor(() -> ModernColors.palette(ModernColors.BLUE))); // $NON-NLS-1$
        planName.setIconTextGap(UIScale.scale(8));
        planName.setFont(planName.getFont().deriveFont(Font.BOLD));
        titleRow.add(planName, BorderLayout.CENTER);

        Surface buttons = new Surface(new FlowLayout(FlowLayout.RIGHT, 2, 0), ModernColors::explorer);
        JButton add = iconButton("plus", JMeterUtils.getResString("modern_explorer_add")); // $NON-NLS-1$ // $NON-NLS-2$
        add.addActionListener(e -> showAddMenu(add));
        JButton more = iconButton("dots", JMeterUtils.getResString("modern_explorer_more")); // $NON-NLS-1$ // $NON-NLS-2$
        more.addActionListener(e -> showMoreMenu(more));
        buttons.add(add);
        buttons.add(more);
        titleRow.add(buttons, BorderLayout.EAST);
        titleRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        header.add(titleRow);
        header.add(Box.createVerticalStrut(UIScale.scale(8)));

        filterField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT,
                JMeterUtils.getResString("modern_explorer_filter")); // $NON-NLS-1$
        filterField.putClientProperty(FlatClientProperties.TEXT_FIELD_LEADING_ICON,
                TablerIcon.of("search", 16).withColor(ModernColors::muted)); // $NON-NLS-1$
        filterField.putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);
        matchCount.setForeground(null);
        matchCount.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 6));
        filterField.putClientProperty(FlatClientProperties.TEXT_FIELD_TRAILING_COMPONENT, matchCount);
        // a roomier box than the other text fields: it is the way into large plans
        filterField.setMargin(new Insets(7, 8, 7, 8));
        filterField.setFont(filterField.getFont().deriveFont(filterField.getFont().getSize2D() + 1f));
        filterField.setAlignmentX(Component.LEFT_ALIGNMENT);
        filterField.setMaximumSize(new Dimension(Integer.MAX_VALUE, filterField.getPreferredSize().height));
        filterField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                applyFilter();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                applyFilter();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                applyFilter();
            }
        });
        filterField.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "nextMatch"); // $NON-NLS-1$
        filterField.getActionMap().put("nextMatch", new AbstractAction() { // $NON-NLS-1$
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                if (!suggestions.chooseSelected()) {
                    selectNextMatch();
                }
            }
        });
        filterField.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0), "nextSuggestion"); // $NON-NLS-1$
        filterField.getActionMap().put("nextSuggestion", new AbstractAction() { // $NON-NLS-1$
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                if (!suggestions.isShowing()) {
                    suggestions.update();
                } else {
                    suggestions.move(1);
                }
            }
        });
        filterField.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_UP, 0), "previousSuggestion"); // $NON-NLS-1$
        filterField.getActionMap().put("previousSuggestion", new AbstractAction() { // $NON-NLS-1$
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                suggestions.move(-1);
            }
        });
        filterField.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "clearFilter"); // $NON-NLS-1$
        filterField.getActionMap().put("clearFilter", new AbstractAction() { // $NON-NLS-1$
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                if (suggestions.isShowing()) {
                    suggestions.hide();
                    return;
                }
                filterField.setText("");
                tree.requestFocusInWindow();
            }
        });
        header.add(filterField);
        return header;
    }

    static JButton iconButton(String icon, String tooltip) {
        JButton button = new JButton(TablerIcon.of(icon, 16).withColor(ModernColors::muted));
        button.setToolTipText(tooltip);
        button.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        button.setFocusable(false);
        button.setMargin(new Insets(3, 3, 3, 3));
        return button;
    }

    private void modelChanged() {
        TreeNode root = (TreeNode) tree.getModel().getRoot();
        String name = null;
        if (root != null && root.getChildCount() > 0 && root.getChildAt(0) instanceof JMeterTreeNode plan) {
            name = plan.getName();
        }
        planName.setText(name == null || name.isBlank() ? JMeterUtils.getResString("test_plan") : name); // $NON-NLS-1$
        if (filter.isActive()) {
            applyFilter();
        }
    }

    private void applyFilter() {
        filter.update(filterField.getText(), (TreeNode) tree.getModel().getRoot());
        matchIndex = -1;
        List<JMeterTreeNode> matches = filter.getMatches();
        for (JMeterTreeNode node : matches) {
            if (node.getParent() instanceof DefaultMutableTreeNode parent) {
                tree.expandPath(new TreePath(parent.getPath()));
            }
        }
        matchCount.setText(filter.isActive() ? Integer.toString(matches.size()) : "");
        matchCount.setForeground(matches.isEmpty() && filter.isActive()
                ? ModernColors.palette(ModernColors.RED) : ModernColors.muted());
        tree.repaint();
        suggestions.update();
    }

    private void selectNextMatch() {
        List<JMeterTreeNode> matches = filter.getMatches();
        if (matches.isEmpty()) {
            return;
        }
        matchIndex = (matchIndex + 1) % matches.size();
        TreePath path = new TreePath(matches.get(matchIndex).getPath());
        tree.setSelectionPath(path);
        tree.scrollPathToVisible(path);
    }

    /** Shows the "Add" submenu of the selected element's context menu. */
    private void showAddMenu(Component invoker) {
        JMeterTreeNode node = selectedOrPlan();
        if (node == null) {
            return;
        }
        JPopupMenu popup = node.createPopupMenu();
        if (popup == null) {
            return;
        }
        for (Component item : popup.getComponents()) {
            if (item instanceof JMenu menu) {
                menu.getPopupMenu().show(invoker, 0, invoker.getHeight());
                return;
            }
        }
        popup.show(invoker, 0, invoker.getHeight());
    }

    private JMeterTreeNode selectedOrPlan() {
        TreePath path = tree.getSelectionPath();
        if (path == null) {
            tree.setSelectionRow(0);
            path = tree.getSelectionPath();
        }
        return path != null && path.getLastPathComponent() instanceof JMeterTreeNode node ? node : null;
    }

    private static void showMoreMenu(Component invoker) {
        JPopupMenu popup = new JPopupMenu();
        popup.add(menuItem("menu_expand_all", ActionNames.EXPAND_ALL, "chevrons-down")); // $NON-NLS-1$ // $NON-NLS-2$
        popup.add(menuItem("menu_collapse_all", ActionNames.COLLAPSE_ALL, "chevrons-up")); // $NON-NLS-1$ // $NON-NLS-2$
        popup.addSeparator();
        popup.add(menuItem("menu_search", ActionNames.SEARCH_TREE, "search")); // $NON-NLS-1$ // $NON-NLS-2$
        popup.add(menuItem("menu_search_reset", ActionNames.SEARCH_RESET, "zoom-cancel")); // $NON-NLS-1$ // $NON-NLS-2$
        popup.addSeparator();
        popup.add(menuItem("toggle", ActionNames.TOGGLE, "toggle-left")); // $NON-NLS-1$ // $NON-NLS-2$
        popup.show(invoker, 0, invoker.getHeight());
    }

    private static JMenuItem menuItem(String resourceKey, String command, String icon) {
        JMenuItem item = new JMenuItem(JMeterUtils.getResString(resourceKey), TablerIcon.of(icon, 16));
        item.setActionCommand(command);
        item.addActionListener(ActionRouter.getInstance());
        return item;
    }
}
