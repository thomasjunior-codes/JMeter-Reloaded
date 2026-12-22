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
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.event.ContainerAdapter;
import java.awt.event.ContainerEvent;
import java.awt.event.ItemEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.Box;
import javax.swing.ButtonGroup;
import javax.swing.ButtonModel;
import javax.swing.DefaultButtonModel;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.TitledBorder;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellRenderer;

import org.apache.jmeter.gui.NamePanel;
import org.apache.jmeter.testbeans.gui.GenericTestBeanCustomizer;
import org.apache.jmeter.util.JMeterUtils;

import net.miginfocom.swing.MigLayout;

import com.formdev.flatlaf.util.UIScale;

/**
 * Tidies the element editors of the modern window, without changing the editors themselves:
 * <ul>
 *     <li>hides the title, Name and Comments rows: the breadcrumb shows the element, the explorer renames it (F2)
 *     and the context menu edits its comment; the hidden fields still hold the values, so saving works as before</li>
 *     <li>turns groups of three or more radio buttons into a drop-down list, which drives the hidden buttons</li>
 *     <li>lays out the properties of test bean editors (JSR223 elements, CSV Data Set Config, ...) two per line,
 *     so that a script editor gets the height</li>
 *     <li>keeps single line fields of form grids from stretching over wide windows</li>
 *     <li>gives tables roomier rows and headings aligned with their values</li>
 * </ul>
 * Editors are polished each time they are shown, since some of them rebuild parts of themselves.
 */
final class EditorPolish {
    /** Widest a single line field of a form grid grows, before scaling. */
    private static final int FIELD_WIDTH = 480;
    /** Marks an editor that re-polishes itself when a part of it is replaced. */
    private static final String WATCHED = "modern.polish.watched"; // $NON-NLS-1$
    /** Marks a table whose row height is kept roomy. */
    private static final String ROOMY = "modern.polish.roomy"; // $NON-NLS-1$
    /** Marks a test bean editor laid out in two columns. */
    private static final String TWO_COLUMNS = "modern.polish.columns"; // $NON-NLS-1$
    /** Marks a radio button replaced by a drop-down list. */
    private static final String IN_DROPDOWN = "modern.polish.dropdown"; // $NON-NLS-1$
    private static final int MIN_RADIOS = 3;

    private EditorPolish() {
    }

    static void install(JScrollPane editor) {
        JViewport viewport = editor.getViewport();
        viewport.addContainerListener(new ContainerAdapter() {
            @Override
            public void componentAdded(ContainerEvent e) {
                polishSoon(e.getChild());
            }
        });
        if (viewport.getView() != null) {
            polishSoon(viewport.getView());
        }
    }

    /** Polishes now, and again once the editor has been configured for the element it shows. */
    private static void polishSoon(Component view) {
        polish(view);
        SwingUtilities.invokeLater(() -> polish(view));
    }

    private static void polish(Component view) {
        if (!(view instanceof JComponent jc)) {
            return;
        }
        if (jc.getClientProperty(WATCHED) == null) {
            jc.putClientProperty(WATCHED, true);
            // test bean editors swap their property panel when the element changes
            jc.addContainerListener(new ContainerAdapter() {
                @Override
                public void componentAdded(ContainerEvent e) {
                    SwingUtilities.invokeLater(() -> polish(jc));
                }
            });
        }
        String name = JMeterUtils.getResString("name").trim(); // $NON-NLS-1$
        String comments = JMeterUtils.getResString("testplan_comments").trim(); // $NON-NLS-1$
        walk(jc, name, comments);
        jc.revalidate();
        jc.repaint();
    }

    private static void walk(Container c, String name, String comments) {
        radiosToDropdowns(c);
        if (c instanceof GenericTestBeanCustomizer customizer) {
            twoColumns(customizer);
        }
        for (Component child : c.getComponents()) {
            if (child instanceof JLabel label && label.getLabelFor() != null) {
                String text = label.getText() == null ? "" : label.getText().trim(); // $NON-NLS-1$
                if (text.equals(name) || text.equals(comments)) {
                    hideRow(label);
                }
            } else if (child instanceof JTable table) {
                alignHeader(table);
                roomyRows(table);
            } else if (child instanceof JTextField || child instanceof JComboBox || child instanceof JSpinner) {
                limitFieldWidth((JComponent) child);
            }
            if (child instanceof Container cc && !(child instanceof JComboBox) && !(child instanceof JSpinner)) {
                walk(cc, name, comments);
            }
        }
    }

    /**
     * Keeps single line fields of a form grid from stretching over the whole editor: a field set to
     * grow in a {@link MigLayout} stops at {@link #FIELD_WIDTH}.
     */
    private static void limitFieldWidth(JComponent field) {
        if (field.getParent() != null && field.getParent().getLayout() instanceof MigLayout mig) {
            Object constraints = mig.getComponentConstraints(field);
            if (constraints == null || constraints instanceof String cc && !cc.contains("wmax") && !cc.contains("span")) { // $NON-NLS-1$ // $NON-NLS-2$
                String limit = "wmax " + UIScale.scale(FIELD_WIDTH); // $NON-NLS-1$
                mig.setComponentConstraints(field, constraints == null || ((String) constraints).isBlank() ? limit : constraints + ", " + limit);
            }
        }
    }

    private static void hideRow(JLabel label) {
        Container parent = label.getParent();
        if (parent instanceof NamePanel) {
            parent.setVisible(false);
            hideIfEmpty(parent.getParent());
            return;
        }
        label.setVisible(false);
        label.getLabelFor().setVisible(false);
        if (parent == null || !(parent.getLayout() instanceof MigLayout mig)) {
            return;
        }
        // the field is the component after its label: the Comments label points at the Name field
        int index = indexOf(parent, label);
        if (index + 1 < parent.getComponentCount()) {
            parent.getComponent(index + 1).setVisible(false);
        }
        if (mig.getLayoutConstraints() instanceof String lc && !lc.contains("hidemode")) { // $NON-NLS-1$
            // hidden components keep their space in MigLayout unless told otherwise
            mig.setLayoutConstraints(lc.isBlank() ? "hidemode 3" : lc + ", hidemode 3"); // $NON-NLS-1$ // $NON-NLS-2$
        }
        // the big title above the Name field repeats what the breadcrumb shows
        if (parent.getComponentCount() > 0 && parent.getComponent(0) instanceof JLabel title && title.getLabelFor() == null) {
            title.setVisible(false);
        }
        hideIfEmpty(parent);
    }

    /** Hides a panel whose components are all hidden, and the wrappers around it that are then empty too. */
    private static void hideIfEmpty(Container container) {
        Container c = container;
        for (int depth = 0; (c instanceof JPanel || c instanceof Box) && depth < 3; depth++) {
            for (Component child : c.getComponents()) {
                if (child.isVisible()) {
                    return;
                }
            }
            c.setVisible(false);
            c = c.getParent();
        }
    }

    /**
     * Replaces each group of {@link #MIN_RADIOS} or more radio buttons of {@code c} with a drop-down list. The buttons
     * stay the model: the list clicks them, so the editor's own listeners run, and follows them when the editor
     * selects one.
     */
    private static void radiosToDropdowns(Container c) {
        Map<ButtonGroup, List<JRadioButton>> groups = new LinkedHashMap<>();
        for (Component child : c.getComponents()) {
            if (child instanceof JRadioButton radio && radio.getClientProperty(IN_DROPDOWN) == null
                    && radio.getModel() instanceof DefaultButtonModel model && model.getGroup() != null) {
                groups.computeIfAbsent(model.getGroup(), g -> new ArrayList<>()).add(radio);
            }
        }
        groups.forEach((group, radios) -> {
            if (radios.size() >= MIN_RADIOS && radios.size() == group.getButtonCount()) {
                replaceWithDropdown(c, radios);
            }
        });
    }

    private static void replaceWithDropdown(Container c, List<JRadioButton> radios) {
        JComboBox<String> combo = new JComboBox<>(radios.stream().map(JRadioButton::getText).toArray(String[]::new));
        combo.setToolTipText(radios.get(0).getToolTipText());
        JRadioButton first = radios.get(0);
        int index = indexOf(c, first);
        Object constraints = constraintsOf(c.getLayout(), first);
        for (JRadioButton radio : radios) {
            radio.putClientProperty(IN_DROPDOWN, combo);
            c.remove(radio);
        }
        c.add(combo, constraints, Math.min(index, c.getComponentCount()));
        if (c.getLayout() instanceof GridLayout) {
            c.setLayout(new FlowLayout(FlowLayout.LEADING, UIScale.scale(12), UIScale.scale(4)));
        } else if (c.getLayout() instanceof FlowLayout flow) {
            flow.setAlignment(FlowLayout.LEADING);
        }

        boolean[] syncing = {false};
        Runnable follow = () -> {
            syncing[0] = true;
            try {
                int selected = -1;
                boolean enabled = false;
                for (int i = 0; i < radios.size(); i++) {
                    ButtonModel model = radios.get(i).getModel();
                    if (model.isSelected()) {
                        selected = i;
                    }
                    enabled |= radios.get(i).isEnabled();
                }
                combo.setSelectedIndex(selected);
                combo.setEnabled(enabled);
            } finally {
                syncing[0] = false;
            }
        };
        follow.run();
        combo.addItemListener(e -> {
            int i = combo.getSelectedIndex();
            if (!syncing[0] && e.getStateChange() == ItemEvent.SELECTED && i >= 0 && !radios.get(i).isSelected()) {
                radios.get(i).doClick(0);
            }
        });
        for (JRadioButton radio : radios) {
            radio.addItemListener(e -> follow.run());
            radio.addPropertyChangeListener("enabled", e -> follow.run()); // $NON-NLS-1$
        }
    }

    private static int indexOf(Container c, Component child) {
        Component[] children = c.getComponents();
        for (int i = 0; i < children.length; i++) {
            if (children[i] == child) {
                return i;
            }
        }
        return children.length;
    }

    private static Object constraintsOf(LayoutManager layout, Component child) {
        if (layout instanceof GridBagLayout gbl) {
            return gbl.getConstraints(child);
        }
        if (layout instanceof MigLayout mig) {
            return mig.getComponentConstraints(child);
        }
        if (layout instanceof BorderLayout border) {
            return border.getConstraints(child);
        }
        return null;
    }

    /**
     * Lays out a test bean editor in two columns: groups of single line properties side by side, and the
     * single line properties of a group two per line. Multi line editors such as scripts keep the full width
     * and get the remaining height.
     */
    private static void twoColumns(GenericTestBeanCustomizer customizer) {
        if (customizer.getClientProperty(TWO_COLUMNS) != null || !(customizer.getLayout() instanceof GridBagLayout gbl)) {
            return;
        }
        customizer.putClientProperty(TWO_COLUMNS, true);
        List<Component> groups = new ArrayList<>();
        for (Component child : customizer.getComponents()) {
            if (child instanceof JPanel panel && panel.getBorder() instanceof TitledBorder) {
                groups.add(child);
            } else if (child instanceof JLabel) {
                // properties without a group sit right in the editor
                pairRows(customizer);
                return;
            }
        }
        int row = 0;
        int i = 0;
        while (i < groups.size()) {
            Component group = groups.get(i);
            GridBagConstraints g = gbl.getConstraints(group);
            boolean compact = g.weighty == 0;
            boolean nextCompact = i + 1 < groups.size() && gbl.getConstraints(groups.get(i + 1)).weighty == 0;
            g.gridx = 0;
            g.gridy = row;
            g.gridwidth = compact && nextCompact ? 1 : 2;
            g.weightx = 1;
            gbl.setConstraints(group, g);
            if (compact && nextCompact) {
                i++;
                Component pair = groups.get(i);
                GridBagConstraints p = gbl.getConstraints(pair);
                p.gridx = 1;
                p.gridy = row;
                p.gridwidth = 1;
                p.weightx = 1;
                p.insets = new Insets(0, UIScale.scale(12), 0, 0);
                gbl.setConstraints(pair, p);
            }
            row++;
            i++;
        }
        for (Component child : customizer.getComponents()) {
            if (!groups.contains(child)) {
                // the filler that takes the height nobody wants
                GridBagConstraints g = gbl.getConstraints(child);
                g.gridx = 0;
                g.gridy = row;
                g.gridwidth = 2;
                gbl.setConstraints(child, g);
            }
        }
        for (Component group : groups) {
            pairRows((Container) group);
        }
    }

    /** Puts the single line properties of a grid two per line: label, field, label, field. */
    private static void pairRows(Container panel) {
        if (!(panel.getLayout() instanceof GridBagLayout gbl)) {
            return;
        }
        List<Component[]> rows = new ArrayList<>();
        Component[] children = panel.getComponents();
        for (int i = 0; i + 1 < children.length; i += 2) {
            if (!(children[i] instanceof JLabel)) {
                return;
            }
            rows.add(new Component[] {children[i], children[i + 1]});
        }
        long compact = rows.stream().filter(r -> !multiLine(gbl, r[1])).count();
        if (compact < 3) {
            return;
        }
        int row = 0;
        int i = 0;
        while (i < rows.size()) {
            Component[] r = rows.get(i);
            i++;
            if (multiLine(gbl, r[1])) {
                place(gbl, r[0], 0, row++, 4, 0);
                place(gbl, r[1], 0, row++, 4, 1);
                continue;
            }
            boolean paired = i < rows.size() && !multiLine(gbl, rows.get(i)[1]);
            place(gbl, r[0], 0, row, 1, 0);
            place(gbl, r[1], 1, row, paired ? 1 : 3, 1);
            if (paired) {
                Component[] next = rows.get(i);
                i++;
                place(gbl, next[0], 2, row, 1, 0);
                GridBagConstraints label = gbl.getConstraints(next[0]);
                label.insets = new Insets(label.insets.top, UIScale.scale(16), label.insets.bottom, label.insets.right);
                gbl.setConstraints(next[0], label);
                place(gbl, next[1], 3, row, 1, 1);
            }
            row++;
        }
    }

    private static boolean multiLine(GridBagLayout gbl, Component editor) {
        return gbl.getConstraints(editor).gridwidth > 1;
    }

    private static void place(GridBagLayout gbl, Component c, int x, int y, int width, double weightx) {
        GridBagConstraints g = gbl.getConstraints(c);
        g.gridx = x;
        g.gridy = y;
        g.gridwidth = width;
        g.weightx = weightx;
        gbl.setConstraints(c, g);
    }

    /**
     * Gives a table the roomier rows of the theme ({@code Modern.tableRowHeight}). JMeter sizes rows
     * from the font, so the height is raised again whenever it is set lower.
     */
    private static void roomyRows(JTable table) {
        raiseRowHeight(table);
        if (table.getClientProperty(ROOMY) == null) {
            table.putClientProperty(ROOMY, true);
            table.addPropertyChangeListener("rowHeight", e -> raiseRowHeight(table)); // $NON-NLS-1$
        }
    }

    private static void raiseRowHeight(JTable table) {
        int wanted = UIManager.getInt("Modern.tableRowHeight"); // $NON-NLS-1$
        if (wanted > 0) {
            int height = UIScale.scale(wanted);
            if (table.getRowHeight() < height) {
                table.setRowHeight(height);
            }
        }
    }

    private static void alignHeader(JTable table) {
        JTableHeader header = table.getTableHeader();
        if (header != null) {
            TableCellRenderer renderer = header.getDefaultRenderer();
            if (renderer instanceof JLabel l) {
                l.setHorizontalAlignment(SwingConstants.LEADING);
            }
        }
    }
}
