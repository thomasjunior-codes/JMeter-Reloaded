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
import java.awt.Font;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.MenuElement;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreeNode;
import javax.swing.tree.TreePath;

import org.apache.jmeter.gui.tree.JMeterTreeNode;
import org.apache.jmeter.util.JMeterUtils;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

/**
 * Command palette: type to find any menu action or test plan element, then press Enter to run the action or
 * open the element. Opened with Ctrl+K (Cmd+K on macOS) or Ctrl+Shift+P.
 */
final class CommandPalette {
    private static final int MAX_RESULTS = 60;
    private static final String ARROW = " › "; // $NON-NLS-1$

    private final JFrame frame;
    private final JMenuBar menuBar;
    private final JTree tree;
    private JDialog dialog;
    private final JTextField input = new JTextField();
    private final DefaultListModel<Entry> model = new DefaultListModel<>();
    private final JList<Entry> list = new JList<>(model);
    private List<Entry> entries = new ArrayList<>();

    CommandPalette(JFrame frame, JMenuBar menuBar, JTree tree) {
        this.frame = frame;
        this.menuBar = menuBar;
        this.tree = tree;
    }

    /** One result: a menu action or a test plan element. */
    private static final class Entry {
        final String title;
        final String detail;
        final String shortcut;
        final Icon icon;
        final Runnable action;
        final String searchText;

        Entry(String title, String detail, String shortcut, Icon icon, Runnable action) {
            this.title = title;
            this.detail = detail;
            this.shortcut = shortcut;
            this.icon = icon;
            this.action = action;
            this.searchText = (title + ' ' + detail).toLowerCase(Locale.ROOT);
        }
    }

    void show() {
        if (dialog == null) {
            dialog = createDialog();
        }
        entries = collectEntries();
        input.setText("");
        filter();
        int width = UIScale.scale(640);
        int height = UIScale.scale(420);
        Point origin = frame.getLocationOnScreen();
        dialog.setBounds(origin.x + (frame.getWidth() - width) / 2, origin.y + UIScale.scale(70), width, height);
        dialog.setVisible(true);
        input.requestFocusInWindow();
    }

    private JDialog createDialog() {
        JDialog d = new JDialog(frame, false);
        d.setUndecorated(true);
        d.getRootPane().putClientProperty(FlatClientProperties.STYLE, "borderColor: $Component.borderColor"); // $NON-NLS-1$
        Surface content = new Surface(new BorderLayout(0, UIScale.scale(8)), ModernColors::explorer);
        content.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ModernColors.separator()),
                BorderFactory.createEmptyBorder(10, 10, 10, 10)));

        input.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT,
                JMeterUtils.getResString("modern_palette_placeholder")); // $NON-NLS-1$
        input.putClientProperty(FlatClientProperties.TEXT_FIELD_LEADING_ICON,
                TablerIcon.of("search", 18).withColor(ModernColors::muted)); // $NON-NLS-1$
        input.setFont(input.getFont().deriveFont(input.getFont().getSize2D() + 2f));
        input.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                filter();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                filter();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                filter();
            }
        });
        bind(input, KeyEvent.VK_DOWN, "down", () -> move(1)); // $NON-NLS-1$
        bind(input, KeyEvent.VK_UP, "up", () -> move(-1)); // $NON-NLS-1$
        bind(input, KeyEvent.VK_ENTER, "run", this::runSelected); // $NON-NLS-1$
        bind(input, KeyEvent.VK_ESCAPE, "close", () -> d.setVisible(false)); // $NON-NLS-1$
        content.add(input, BorderLayout.NORTH);

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new EntryRenderer());
        list.setFocusable(false);
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int index = list.locationToIndex(e.getPoint());
                if (index >= 0) {
                    list.setSelectedIndex(index);
                    runSelected();
                }
            }
        });
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        Surface.onThemeChange(() -> {
            list.setBackground(ModernColors.explorer());
            scroll.getViewport().setBackground(ModernColors.explorer());
        });
        content.add(scroll, BorderLayout.CENTER);

        JLabel hint = new JLabel(JMeterUtils.getResString("modern_palette_keys")); // $NON-NLS-1$
        hint.setForeground(ModernColors.muted());
        hint.setFont(hint.getFont().deriveFont(hint.getFont().getSize2D() - 1f));
        content.add(hint, BorderLayout.SOUTH);
        d.setContentPane(content);
        d.addWindowFocusListener(new WindowAdapter() {
            @Override
            public void windowLostFocus(WindowEvent e) {
                d.setVisible(false);
            }
        });
        return d;
    }

    private static void bind(JComponent c, int key, String name, Runnable action) {
        c.getInputMap().put(KeyStroke.getKeyStroke(key, 0), name);
        c.getActionMap().put(name, new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    private void move(int delta) {
        int size = model.getSize();
        if (size == 0) {
            return;
        }
        int index = (list.getSelectedIndex() + delta + size) % size;
        list.setSelectedIndex(index);
        list.ensureIndexIsVisible(index);
    }

    private void runSelected() {
        Entry entry = list.getSelectedValue();
        if (entry == null) {
            return;
        }
        dialog.setVisible(false);
        SwingUtilities.invokeLater(entry.action);
    }

    private void filter() {
        String[] tokens = input.getText().trim().toLowerCase(Locale.ROOT).split("\\s+"); // $NON-NLS-1$
        String first = tokens[0];
        List<Entry> found = new ArrayList<>();
        for (Entry e : entries) {
            boolean all = true;
            for (String t : tokens) {
                if (!t.isEmpty() && !e.searchText.contains(t)) {
                    all = false;
                    break;
                }
            }
            if (all) {
                found.add(e);
            }
        }
        if (!first.isEmpty()) {
            found.sort(Comparator.comparingInt(e -> score(e, first)));
        }
        model.clear();
        for (int i = 0; i < Math.min(MAX_RESULTS, found.size()); i++) {
            model.addElement(found.get(i));
        }
        if (!model.isEmpty()) {
            list.setSelectedIndex(0);
            list.ensureIndexIsVisible(0);
        }
    }

    private static int score(Entry e, String token) {
        String title = e.title.toLowerCase(Locale.ROOT);
        if (title.startsWith(token)) {
            return 0;
        }
        return title.contains(token) ? 1 : 2;
    }

    private List<Entry> collectEntries() {
        List<Entry> result = new ArrayList<>();
        Object root = tree.getModel().getRoot();
        if (root instanceof DefaultMutableTreeNode rootNode) {
            Enumeration<TreeNode> nodes = rootNode.preorderEnumeration();
            while (nodes.hasMoreElements()) {
                if (nodes.nextElement() instanceof JMeterTreeNode node && node != root) {
                    result.add(new Entry(node.getName(), parentPath(node), "",
                            ElementKind.iconFor(node.getTestElement(), 16), () -> select(node)));
                }
            }
        }
        for (MenuElement top : menuBar.getSubElements()) {
            if (top instanceof JMenu menu) {
                collectMenu(menu, menu.getText(), result);
            }
        }
        return result;
    }

    private static void collectMenu(MenuElement element, String path, List<Entry> result) {
        for (MenuElement child : element.getSubElements()) {
            Component c = child.getComponent();
            if (c instanceof JMenu sub) {
                collectMenu(sub, path + ARROW + sub.getText(), result);
            } else if (c instanceof JMenuItem item && item.isEnabled() && item.getText() != null
                    && !item.getText().isBlank()) {
                KeyStroke ks = item.getAccelerator();
                String shortcut = ks == null ? "" : shortcutText(ks);
                Icon icon = TablerIcon.of("command", 16).withColor(ModernColors::muted); // $NON-NLS-1$
                result.add(new Entry(item.getText(), path, shortcut, icon, () -> item.doClick(0)));
            } else if (child.getSubElements().length > 0) {
                collectMenu(child, path, result);
            }
        }
    }

    private static String shortcutText(KeyStroke ks) {
        String mods = java.awt.event.InputEvent.getModifiersExText(ks.getModifiers());
        String key = KeyEvent.getKeyText(ks.getKeyCode());
        return mods.isEmpty() ? key : mods + "+" + key; // $NON-NLS-1$
    }

    private static String parentPath(JMeterTreeNode node) {
        StringBuilder sb = new StringBuilder();
        TreeNode[] path = node.getPath();
        for (int i = 1; i < path.length - 1; i++) {
            if (sb.length() > 0) {
                sb.append(ARROW);
            }
            sb.append(((JMeterTreeNode) path[i]).getName());
        }
        return sb.toString();
    }

    private void select(JMeterTreeNode node) {
        TreePath path = new TreePath(node.getPath());
        tree.setSelectionPath(path);
        tree.scrollPathToVisible(path);
    }

    /** Result row: icon, title, muted location, shortcut on the right. */
    private static final class EntryRenderer extends Surface implements ListCellRenderer<Entry> {
        private static final long serialVersionUID = 1L;
        private final JLabel title = new JLabel();
        private final JLabel detail = new JLabel();
        private final JLabel shortcut = new JLabel();
        private boolean selected;

        EntryRenderer() {
            super(new BorderLayout(UIScale.scale(10), 0), null);
            setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
            Surface text = new Surface(new BorderLayout(UIScale.scale(10), 0), null);
            text.setOpaque(false);
            text.add(title, BorderLayout.WEST);
            text.add(detail, BorderLayout.CENTER);
            add(text, BorderLayout.CENTER);
            add(shortcut, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Entry> list, Entry value, int index,
                boolean isSelected, boolean cellHasFocus) {
            selected = isSelected;
            title.setText(value.title);
            title.setIcon(value.icon);
            title.setIconTextGap(UIScale.scale(10));
            title.setFont(list.getFont());
            detail.setText(value.detail);
            detail.setFont(list.getFont().deriveFont(Font.PLAIN, list.getFont().getSize2D() - 1f));
            shortcut.setText(value.shortcut);
            shortcut.setFont(detail.getFont());
            title.setForeground(ModernColors.foreground());
            detail.setForeground(ModernColors.muted());
            shortcut.setForeground(ModernColors.muted());
            setPreferredSize(new Dimension(0, UIScale.scale(34)));
            return this;
        }

        @Override
        public java.awt.Color getBackground() {
            return selected ? ModernColors.mix(ModernColors.accent(), ModernColors.explorer(), 0.22f)
                    : ModernColors.explorer();
        }
    }
}
