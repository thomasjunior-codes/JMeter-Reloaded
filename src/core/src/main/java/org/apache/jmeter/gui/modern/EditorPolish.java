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
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.Point;
import java.awt.event.ContainerAdapter;
import java.awt.event.ContainerEvent;
import java.awt.event.ItemEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.ButtonModel;
import javax.swing.DefaultButtonModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.ViewportLayout;
import javax.swing.border.TitledBorder;
import javax.swing.plaf.UIResource;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellRenderer;
import javax.swing.text.JTextComponent;

import org.apache.jmeter.gui.NamePanel;
import org.apache.jmeter.gui.util.HeaderAsPropertyRenderer;
import org.apache.jmeter.gui.util.TextAreaCellRenderer;
import org.apache.jmeter.testbeans.gui.GenericTestBeanCustomizer;
import org.apache.jmeter.util.JMeterUtils;

import net.miginfocom.swing.MigLayout;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.ui.FlatBorder;
import com.formdev.flatlaf.ui.FlatTextBorder;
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
 *     <li>gives tables roomier rows, headings aligned with their values, rounded cell editors and actions on their
 *     rows ({@link TableActions})</li>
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
    /** Marks a table whose cell editors are restyled. */
    private static final String SOFT_EDITORS = "modern.polish.cellEditors"; // $NON-NLS-1$
    /** Marks a radio button replaced by a drop-down list. */
    private static final String IN_DROPDOWN = "modern.polish.dropdown"; // $NON-NLS-1$
    private static final int MIN_RADIOS = 3;
    /** Marks a drop-down list with the first radio button it stands for. */
    private static final String FOR_RADIO = "modern.polish.forRadio"; // $NON-NLS-1$
    /** Marks a panel of radio buttons that is polished again when the editor rebuilds them. */
    private static final String RADIO_PANEL = "modern.polish.radioPanel"; // $NON-NLS-1$
    /** The text color an editor chose itself, and the one it was given instead. */
    private static final String OWN_COLOR = "modern.polish.ownColor"; // $NON-NLS-1$
    /** Text with a lower contrast than this against the background is recolored... */
    private static final double MIN_CONTRAST = 3;
    /** ...until it reaches this one. */
    private static final double TEXT_CONTRAST = 4.5;
    /**
     * Editors whose list of values should not fill the editor: the list keeps a height that follows its rows,
     * right under the fields, and what came below the list stays next to it instead of at the bottom.
     */
    private static final Set<String> LIST_AT_TOP = Set.of(
            "org.apache.jmeter.assertions.gui.AssertionGui"); // $NON-NLS-1$
    /** Marks an editor whose list was moved up. */
    private static final String LISTED = "modern.polish.listAtTop"; // $NON-NLS-1$
    private static final int LIST_MIN_ROWS = 2;
    /** Marks a grid whose labels were moved to the middle of their fields. */
    private static final String CENTERED = "modern.centeredLabels"; // $NON-NLS-1$
    /** Fields higher than this hold more than one line. */
    private static final int ONE_LINE_HEIGHT = 40;
    private static final int LIST_MAX_ROWS = 10;
    private static final int MESSAGE_ROWS = 4;

    private EditorPolish() {
    }

    static void install(JScrollPane editor) {
        JViewport viewport = editor.getViewport();
        viewport.setLayout(new FitWidthLayout());
        viewport.addContainerListener(new ContainerAdapter() {
            @Override
            public void componentAdded(ContainerEvent e) {
                polishSoon(e.getChild());
            }
        });
        if (viewport.getView() != null) {
            polishSoon(viewport.getView());
        }
        // colors chosen for one theme have to be checked again in the next one
        UIManager.addPropertyChangeListener(e -> {
            if ("lookAndFeel".equals(e.getPropertyName()) && viewport.getView() != null) { // $NON-NLS-1$
                SwingUtilities.invokeLater(() -> polish(viewport.getView()));
            }
        });
    }

    /**
     * Lays an editor out at the width of the viewport, down to the editor's minimum width, instead of at its preferred
     * width: when the window or the side panels leave less room, the fields get narrower instead of running off
     * the right edge. Editors that size themselves ({@link Scrollable}) keep the usual layout.
     */
    private static final class FitWidthLayout extends ViewportLayout {
        private static final long serialVersionUID = 1L;

        @Override
        public void layoutContainer(Container parent) {
            JViewport viewport = (JViewport) parent;
            Component view = viewport.getView();
            if (view == null || view instanceof Scrollable) {
                super.layoutContainer(parent);
                return;
            }
            Dimension extent = viewport.getExtentSize();
            Dimension size = new Dimension(Math.max(extent.width, view.getMinimumSize().width),
                    Math.max(extent.height, view.getPreferredSize().height));
            Point position = viewport.getViewPosition();
            position.x = Math.max(0, Math.min(position.x, size.width - extent.width));
            position.y = Math.max(0, Math.min(position.y, size.height - extent.height));
            viewport.setViewPosition(position);
            viewport.setViewSize(size);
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
        if (LIST_AT_TOP.contains(c.getClass().getName())) {
            listAtTop(c);
        }
        radiosToDropdowns(c);
        fieldThenOption(c);
        centerLabels(c);
        if (c instanceof GenericTestBeanCustomizer customizer) {
            twoColumns(customizer);
        }
        for (Component child : c.getComponents()) {
            if (child instanceof JComponent jc) {
                readableText(jc);
            }
            if (child instanceof JButton button) {
                unsquash(button);
            }
            if (child instanceof JLabel label && label.getLabelFor() != null) {
                String text = label.getText() == null ? "" : label.getText().trim(); // $NON-NLS-1$
                if (text.equals(name) || text.equals(comments)) {
                    hideRow(label);
                }
            } else if (child instanceof JTable table) {
                alignHeader(table);
                softCells(table);
                roomyRows(table);
                TableActions.install(table);
            } else if (child instanceof JTextField || child instanceof JComboBox || child instanceof JSpinner) {
                limitFieldWidth((JComponent) child);
            }
            if (child instanceof Container cc && !(child instanceof JComboBox) && !(child instanceof JSpinner)) {
                walk(cc, name, comments);
            }
        }
    }

    /**
     * Some editors choose dark text colors, such as black and blue, which vanish on a dark theme. Such text is drawn
     * lighter, keeping its hue, and gets its own color back on a theme it can be read on.
     */
    private static void readableText(JComponent c) {
        if (!(c instanceof JLabel || c instanceof AbstractButton || c instanceof JTextField)) {
            return;
        }
        Color current = c.getForeground();
        Color own = c.getClientProperty(OWN_COLOR) instanceof Color[] colors && colors[1].equals(current) ? colors[0] : current;
        // a label that paints its own background chose both colors, such as a color sample
        boolean ownBackground = c instanceof JLabel && c.isOpaque() && !(c.getBackground() instanceof UIResource);
        Color background = UIManager.getColor("Panel.background"); // $NON-NLS-1$
        if (own == null || own instanceof UIResource || ownBackground || background == null) {
            return;
        }
        Color shown = readable(own, background);
        c.putClientProperty(OWN_COLOR, new Color[] {own, shown});
        c.setForeground(shown);
    }

    /** The color, or the closest lighter or darker shade of it that can be read on the background. */
    static Color readable(Color color, Color background) {
        if (contrast(color, background) >= MIN_CONTRAST) {
            return color;
        }
        Color toward = contrast(Color.WHITE, background) > contrast(Color.BLACK, background) ? Color.WHITE : Color.BLACK;
        for (int step = 1; step < 10; step++) {
            Color mixed = new Color(mix(color.getRed(), toward.getRed(), step),
                    mix(color.getGreen(), toward.getGreen(), step), mix(color.getBlue(), toward.getBlue(), step));
            if (contrast(mixed, background) >= TEXT_CONTRAST) {
                return mixed;
            }
        }
        return toward;
    }

    private static int mix(int from, int to, int tenths) {
        return from + (to - from) * tenths / 10;
    }

    /** Contrast ratio of two colors as defined by WCAG, from 1 to 21. */
    static double contrast(Color a, Color b) {
        double first = luminance(a);
        double second = luminance(b);
        return (Math.max(first, second) + 0.05) / (Math.min(first, second) + 0.05);
    }

    private static double luminance(Color c) {
        return 0.2126 * linear(c.getRed()) + 0.7152 * linear(c.getGreen()) + 0.0722 * linear(c.getBlue());
    }

    private static double linear(int channel) {
        double value = channel / 255.0;
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    /**
     * A plugin may force its buttons to the height of a plain text field. The buttons of this theme are higher, so
     * their text is cut off: such a button gets its own height back.
     */
    private static void unsquash(JButton button) {
        String text = button.getText();
        if (button.isPreferredSizeSet() && text != null && !text.isEmpty()) {
            Insets insets = button.getInsets();
            int room = button.getPreferredSize().height - insets.top - insets.bottom;
            if (room < button.getFontMetrics(button.getFont()).getHeight()) {
                button.setPreferredSize(null);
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
    static void radiosToDropdowns(Container c) {
        removeStaleDropdowns(c);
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

    /** Removes the lists of radio buttons an editor has since thrown away to make new ones. */
    private static void removeStaleDropdowns(Container c) {
        for (Component child : c.getComponents()) {
            if (child instanceof JComboBox<?> combo && combo.getClientProperty(FOR_RADIO) instanceof JRadioButton radio
                    && radio.getModel() instanceof DefaultButtonModel model && model.getGroup() == null) {
                c.remove(combo);
            }
        }
    }

    /**
     * Some editors rebuild their radio buttons when another choice changes, such as the message source of the JMS
     * Publisher: the new buttons get their own list.
     */
    private static void watchRadios(JComponent panel) {
        if (panel.getClientProperty(RADIO_PANEL) != null) {
            return;
        }
        panel.putClientProperty(RADIO_PANEL, true);
        panel.addContainerListener(new ContainerAdapter() {
            @Override
            public void componentAdded(ContainerEvent e) {
                if (e.getChild() instanceof JRadioButton) {
                    SwingUtilities.invokeLater(() -> {
                        radiosToDropdowns(panel);
                        panel.revalidate();
                        panel.repaint();
                    });
                }
            }
        });
    }

    private static void replaceWithDropdown(Container c, List<JRadioButton> radios) {
        JComboBox<String> combo = new JComboBox<>(radios.stream().map(JRadioButton::getText).toArray(String[]::new));
        combo.setToolTipText(radios.get(0).getToolTipText());
        JRadioButton first = radios.get(0);
        combo.putClientProperty(FOR_RADIO, first);
        if (c instanceof JComponent panel) {
            watchRadios(panel);
        }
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
        } else if (c.getLayout() instanceof GridBagLayout && onlyChoices(c)) {
            // the grid was made for the buttons: what is left of it goes on one line after the list
            c.setLayout(new FlowLayout(FlowLayout.LEADING, UIScale.scale(12), UIScale.scale(4)));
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

    /**
     * A field followed by an option, such as the default value of the extractors and its "use empty default value"
     * check box: the field held its preferred width on the left, and the option got what was left, nothing in a
     * narrow editor. The field now takes the room and the option keeps its size at the right.
     */
    private static void fieldThenOption(Container c) {
        if (c.getComponentCount() != 2 || !(c.getLayout() instanceof BorderLayout layout)) {
            return;
        }
        Component field = layout.getLayoutComponent(BorderLayout.WEST);
        Component option = layout.getLayoutComponent(BorderLayout.CENTER);
        if (field instanceof JTextField && option instanceof AbstractButton) {
            c.remove(field);
            c.remove(option);
            c.add(field, BorderLayout.CENTER);
            c.add(option, BorderLayout.EAST);
            if (option instanceof JComponent jc) {
                jc.setBorder(BorderFactory.createEmptyBorder(0, UIScale.scale(10), 0, 0));
            }
        }
    }

    /** Grids that put labels at the top of their row: moves each label to the middle of the one-line field beside it. */
    private static void centerLabels(Container c) {
        if (!(c.getLayout() instanceof GridBagLayout gbl) || !(c instanceof JComponent grid) || grid.getClientProperty(CENTERED) != null) {
            return;
        }
        grid.putClientProperty(CENTERED, true);
        for (Component child : c.getComponents()) {
            GridBagConstraints label = gbl.getConstraints(child);
            if (!(child instanceof JLabel) || label.anchor != GridBagConstraints.NORTHWEST) {
                continue;
            }
            for (Component other : c.getComponents()) {
                GridBagConstraints field = gbl.getConstraints(other);
                int height = other.getPreferredSize().height;
                int space = height - child.getPreferredSize().height;
                if (field.gridy == label.gridy && field.gridx == label.gridx + 1 && space > 0 && height <= UIScale.scale(ONE_LINE_HEIGHT)) {
                    label.insets.top += space / 2;
                    gbl.setConstraints(child, label);
                }
            }
        }
    }

    /** Whether a container holds only drop-down lists and buttons, such as check boxes. */
    private static boolean onlyChoices(Container c) {
        for (Component child : c.getComponents()) {
            if (!(child instanceof JComboBox) && !(child instanceof AbstractButton)) {
                return false;
            }
        }
        return true;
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
     * Moves the list of an editor laid out as fields (north), list (center) and more (south) up under the fields.
     * The list's height follows its rows, between {@link #LIST_MIN_ROWS} and {@link #LIST_MAX_ROWS}, and a text
     * area below it gets the full width and a few lines.
     */
    private static void listAtTop(Container editor) {
        if (!(editor instanceof JComponent jc) || jc.getClientProperty(LISTED) != null
                || !(editor.getLayout() instanceof BorderLayout layout)) {
            return;
        }
        Component center = layout.getLayoutComponent(BorderLayout.CENTER);
        Component south = layout.getLayoutComponent(BorderLayout.SOUTH);
        JScrollPane list = center instanceof Container cc ? findTableScroll(cc) : null;
        if (list == null) {
            return;
        }
        jc.putClientProperty(LISTED, true);
        JTable table = (JTable) list.getViewport().getView();
        // a single column named like the section around it only repeats the section's title
        if (table.getColumnCount() == 1 && table.getTableHeader() != null && center instanceof JComponent section
                && section.getBorder() instanceof TitledBorder titled
                && sameTitle(table.getColumnName(0), titled.getTitle())) {
            table.getTableHeader().setVisible(false);
            table.getTableHeader().setPreferredSize(new Dimension(0, 0));
        }
        Runnable fit = () -> {
            int line = table.getRowHeight();
            int wanted = Math.max(table.getPreferredSize().height, (table.getRowCount() + 1) * line);
            JTableHeader header = table.getTableHeader();
            Insets insets = list.getInsets();
            int height = Math.max(LIST_MIN_ROWS * line, Math.min(LIST_MAX_ROWS * line, wanted))
                    + (header == null || !header.isVisible() ? 0 : header.getPreferredSize().height)
                    + insets.top + insets.bottom;
            list.setPreferredSize(new Dimension(UIScale.scale(100), height));
            list.revalidate();
        };
        fit.run();
        table.getModel().addTableModelListener(e -> SwingUtilities.invokeLater(fit));
        table.addPropertyChangeListener("rowHeight", e -> SwingUtilities.invokeLater(fit)); // $NON-NLS-1$
        table.addPropertyChangeListener("preferredSize", e -> SwingUtilities.invokeLater(fit)); // $NON-NLS-1$

        JPanel stack = new JPanel();
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.setOpaque(false);
        editor.remove(center);
        stack.add(center);
        if (south != null) {
            editor.remove(south);
            if (south instanceof JPanel panel) {
                widenTextArea(panel);
            }
            stack.add(south);
        }
        JPanel rest = new JPanel(new BorderLayout());
        rest.setOpaque(false);
        rest.add(stack, BorderLayout.NORTH);
        editor.add(rest, BorderLayout.CENTER);
    }

    /** Whether a column, named by its text or by its resource key, has the title of its section. */
    private static boolean sameTitle(String column, String title) {
        String wanted = String.valueOf(title).trim();
        return column.trim().equals(wanted) || JMeterUtils.getResString(column).trim().equals(wanted);
    }

    private static JScrollPane findTableScroll(Container c) {
        for (Component child : c.getComponents()) {
            if (child instanceof JScrollPane scroll && scroll.getViewport().getView() instanceof JTable) {
                return scroll;
            }
            if (child instanceof Container cc) {
                JScrollPane found = findTableScroll(cc);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** A panel holding only a scrolled text area: the area gets the panel's width and a few lines. */
    private static void widenTextArea(JPanel panel) {
        if (panel.getComponentCount() != 1 || !(panel.getComponent(0) instanceof JScrollPane scroll)
                || !(scroll.getViewport().getView() instanceof JTextArea area)) {
            return;
        }
        panel.setLayout(new BorderLayout());
        panel.add(scroll, BorderLayout.CENTER);
        Insets insets = scroll.getInsets();
        int line = area.getFontMetrics(area.getFont()).getHeight();
        Insets margin = area.getInsets();
        int height = MESSAGE_ROWS * line + margin.top + margin.bottom + insets.top + insets.bottom;
        scroll.setPreferredSize(new Dimension(UIScale.scale(100), height));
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

    /** Puts a heading above the start of its values, or above the middle of a column of check boxes. */
    private record AlignedHeader(TableCellRenderer renderer) implements TableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus,
                int row, int column) {
            boolean blank = value == null || value.toString().isEmpty();
            Component c = renderer.getTableCellRendererComponent(table, blank ? null : value, isSelected, hasFocus, row, column);
            if (c instanceof JLabel label) {
                String text = label.getText() == null ? "" : label.getText().trim(); // $NON-NLS-1$
                label.setText(text.endsWith(":") ? text.substring(0, text.length() - 1) : text); // $NON-NLS-1$
                boolean checks = !blank && table.getRowCount() > 0 && table.getColumnClass(column) == Boolean.class;
                label.setHorizontalAlignment(checks ? SwingConstants.CENTER : SwingConstants.LEADING);
            }
            return c;
        }
    }

    /**
     * Shows the field that edits a cell as a rounded field with an accent outline, its text where the value was,
     * instead of Swing's black box.
     */
    private static void softCells(JTable table) {
        if (table.getClientProperty(SOFT_EDITORS) != null || !(UIManager.getLookAndFeel() instanceof FlatLaf)) {
            return;
        }
        table.putClientProperty(SOFT_EDITORS, true);
        // the outline around the whole table says nothing while a row or a cell shows the focus
        if (SwingUtilities.getAncestorOfClass(JScrollPane.class, table) instanceof JScrollPane scroll
                && scroll.getBorder() instanceof FlatBorder) {
            scroll.putClientProperty(FlatClientProperties.STYLE,
                    "focusedBorderColor: $Component.borderColor; focusWidth: 0; innerFocusWidth: 0"); // $NON-NLS-1$
        }
        if (table.getDefaultRenderer(String.class) instanceof TextAreaCellRenderer) {
            table.setDefaultRenderer(String.class, new MultiLineCell());
            table.setRowHeight(1); // roomyRows raises it to the height of other tables
        }
        for (int i = 0; i < table.getColumnCount(); i++) {
            if (table.getColumnModel().getColumn(i).getCellRenderer() instanceof JPasswordField field) {
                Insets margins = cellMargins();
                field.setBorder(BorderFactory.createEmptyBorder(margins.top, margins.left, margins.bottom, margins.right));
            }
        }
        // some editors paint their table white or light gray when it is turned on or off
        PropertyChangeListener themed = e -> {
            if (!(table.getBackground() instanceof UIResource)) {
                table.setBackground(UIManager.getColor("Table.background")); // $NON-NLS-1$
            }
            if (!(table.getSelectionBackground() instanceof UIResource)) {
                table.setSelectionBackground(UIManager.getColor("Table.selectionBackground")); // $NON-NLS-1$
            }
        };
        themed.propertyChange(null);
        table.addPropertyChangeListener("background", themed); // $NON-NLS-1$
        table.addPropertyChangeListener("selectionBackground", themed); // $NON-NLS-1$
        table.addPropertyChangeListener("tableCellEditor", e -> { // $NON-NLS-1$
            if (table.getEditorComponent() instanceof JScrollPane scroll && scroll.getViewport().getView() instanceof JTextArea area) {
                int line = UIScale.scale(2);
                Insets margins = cellMargins();
                scroll.setBorder(new CellEditorBorder(new Insets(line, line, line, line)));
                area.setFont(table.getFont());
                int top = MultiLineCell.topMargin(area) - line;
                area.setBorder(BorderFactory.createEmptyBorder(top, margins.left - line, 0, margins.right - line));
                MultiLineCell.grow(table, area);
            } else if (table.getEditorComponent() instanceof JTextComponent field) {
                field.setBorder(new CellEditorBorder(cellMargins()));
                field.setBackground(ModernColors.lookup("TextField.background", ModernColors.panel())); // $NON-NLS-1$
                field.setForeground(ModernColors.foreground());
            }
        });
    }

    private static final class CellEditorBorder extends FlatTextBorder {
        private final Insets room;

        CellEditorBorder(Insets room) {
            this.room = room;
            arc = 10;
            focusWidth = 0;
            innerFocusWidth = 0;
            borderWidth = 1.5f;
            borderColor = ModernColors.accent();
            focusedBorderColor = borderColor;
        }

        @Override
        protected boolean isCellEditor(Component c) {
            // FlatLaf draws cell editors with square corners
            return false;
        }

        @Override
        public Insets getBorderInsets(Component c, Insets insets) {
            insets.set(room.top, room.left, room.bottom, room.right);
            return insets;
        }
    }

    private static Insets cellMargins() {
        Insets margins = UIManager.getInsets("Table.cellMargins"); // $NON-NLS-1$
        return margins == null ? new Insets(1, 2, 1, 2) : UIScale.scale(margins);
    }

    private static void alignHeader(JTable table) {
        JTableHeader header = table.getTableHeader();
        if (header != null) {
            TableCellRenderer renderer = header.getDefaultRenderer();
            if (renderer instanceof HeaderAsPropertyRenderer) {
                // this one centers its text each time it is asked for it
                header.setDefaultRenderer(new AlignedHeader(renderer));
            } else if (renderer instanceof JLabel l) {
                l.setHorizontalAlignment(SwingConstants.LEADING);
            }
        }
    }
}
