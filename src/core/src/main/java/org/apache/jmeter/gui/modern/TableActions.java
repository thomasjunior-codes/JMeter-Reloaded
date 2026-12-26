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
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.EventObject;
import java.util.List;
import java.util.stream.IntStream;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultCellEditor;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JRootPane;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.AncestorEvent;
import javax.swing.event.AncestorListener;
import javax.swing.event.TableModelEvent;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableColumn;
import javax.swing.table.TableModel;

import org.apache.jmeter.util.JMeterUtils;
import org.apache.jorphan.gui.GuiUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.formdev.flatlaf.util.UIScale;

/**
 * Puts the actions of an editable table on its rows, in place of the row of buttons below the table:
 * <ul>
 *     <li>the row under the mouse shows a grip to drag it to another place, and buttons to copy it, to insert a row
 *     below it and to delete it</li>
 *     <li>a line after the last row adds a row, or pastes rows from the clipboard</li>
 *     <li>several rows can be selected with the mouse; a floating bar then copies, duplicates, moves,
 *     enables or deletes all of them</li>
 * </ul>
 * The buttons of the editor are hidden, not removed: adding and deleting rows still goes through them, so
 * the editor's own code runs.
 */
final class TableActions {
    private static final Logger log = LoggerFactory.getLogger(TableActions.class);

    /** Marks a table that has row actions. */
    private static final String INSTALLED = "modern.table.actions"; // $NON-NLS-1$
    private static final String[] ADD = {"add", "add_parameter", "add_host"}; // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
    private static final String[] DELETE = {"delete", "remove", "delete_parameter", "delete_host"}; // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$ // $NON-NLS-4$
    private static final String ENABLE_COLUMN = "enable"; // $NON-NLS-1$
    /** Editor whose rows are pasted as "name: value". */
    private static final String HEADER_EDITOR = "HeaderPanel"; // $NON-NLS-1$
    private static final int MAX_LEVELS = 3;
    private static final int GRIP_WIDTH = 12;
    private static final int ADD_ROW_HEIGHT = 32;
    private static final int MAX_DRAGGED_ROWS = 6;
    /** Width that Swing gives new columns. */
    private static final int DEFAULT_COLUMN_WIDTH = 75;
    private static final int COLUMN_WIDTH = 180;

    /** The rows copied last, with the values that text cannot carry. */
    private static Clip clip;

    private final JTable table;
    private final Buttons buttons;
    private final HoverTint tint = new HoverTint();
    private final Grip grip = new Grip();
    private final JPanel rowBar = new RowBar();
    private final AddRow addRow;
    private final DropLine dropLine = new DropLine();
    private final DragImage dragImage = new DragImage();
    private final QuickBar quickBar = new QuickBar();
    private QuickBar.IconButton copyRow;
    private QuickBar.IconButton copyRows;
    private QuickBar.IconButton enableRows;
    /** Empty column that keeps room for the buttons of a row; null when the table keeps the widths of its columns. */
    private TableColumn actionColumn;
    private int hover = -1;
    private boolean dragging;

    private record Clip(String text, List<String> columns, List<Object[]> rows) {
    }

    /** The buttons that an editor shows below its table. */
    private record Buttons(Container owner, JButton add, JButton delete, JButton paste, JButton detail, JButton browse,
            List<JButton> hidden) {
    }

    private TableActions(JTable table, Buttons buttons) {
        this.table = table;
        this.buttons = buttons;
        this.addRow = new AddRow();
    }

    /** Gives a table row actions, if its editor has buttons to add and delete rows. */
    static void install(JTable table) {
        if (table.getClientProperty(INSTALLED) != null) {
            return;
        }
        Buttons buttons = findButtons(table);
        if (buttons != null) {
            table.putClientProperty(INSTALLED, true);
            new TableActions(table, buttons).install();
        }
    }

    // ---- the editor's own buttons ----

    private static Buttons findButtons(JTable table) {
        Component scroll = SwingUtilities.getAncestorOfClass(JScrollPane.class, table);
        Container c = scroll == null ? null : scroll.getParent();
        for (int level = 0; c != null && level < MAX_LEVELS; level++) {
            List<JButton> found = new ArrayList<>();
            if (collect(c, found) != 1) {
                // the buttons could belong to another table
                return null;
            }
            JButton add = byText(found, ADD);
            JButton delete = byText(found, DELETE);
            if (add != null && delete != null) {
                JButton paste = byText(found, "add_from_clipboard"); // $NON-NLS-1$
                JButton detail = byText(found, "detail"); // $NON-NLS-1$
                JButton browse = byText(found, "browse"); // $NON-NLS-1$
                List<JButton> hidden = new ArrayList<>();
                JButton up = byText(found, "up"); // $NON-NLS-1$
                JButton down = byText(found, "down"); // $NON-NLS-1$
                for (JButton button : new JButton[] {add, delete, paste, detail, browse, up, down}) {
                    if (button != null) {
                        hidden.add(button);
                    }
                }
                return new Buttons(c, add, delete, paste, detail, browse, hidden);
            }
            c = c.getParent();
        }
        return null;
    }

    /** Collects the buttons in a container, and returns the number of tables in it. */
    private static int collect(Container c, List<JButton> found) {
        int tables = 0;
        for (Component child : c.getComponents()) {
            if (child instanceof JTable) {
                tables++;
            } else if (child instanceof JButton button) {
                found.add(button);
            } else if (child instanceof Container cc) {
                tables += collect(cc, found);
            }
        }
        return tables;
    }

    private static JButton byText(List<JButton> found, String... keys) {
        for (String key : keys) {
            String text = JMeterUtils.getResString(key);
            for (JButton button : found) {
                if (text.equals(button.getText())) {
                    return button;
                }
            }
        }
        return null;
    }

    private void hideButtons() {
        for (JButton button : buttons.hidden()) {
            button.setVisible(false);
            Container panel = button.getParent();
            boolean empty = true;
            for (Component child : panel.getComponents()) {
                empty &= !child.isVisible();
            }
            if (empty) {
                panel.setVisible(false);
            } else if (panel.getLayout() instanceof GridLayout) {
                panel.setLayout(new FlowLayout(FlowLayout.LEADING));
            } else if (panel.getLayout() instanceof FlowLayout flow) {
                flow.setAlignment(FlowLayout.LEADING);
            }
        }
        // the title above the table starts where the table starts
        Container scrollParent = SwingUtilities.getAncestorOfClass(JScrollPane.class, table).getParent();
        for (Component child : scrollParent.getComponents()) {
            if (child instanceof JPanel title && title.getComponentCount() == 1 && title.getComponent(0) instanceof JLabel
                    && title.getLayout() instanceof FlowLayout flow) {
                flow.setAlignment(FlowLayout.LEADING);
            }
        }
    }

    private static void click(JButton button) {
        if (!button.isEnabled()) {
            button.setEnabled(true);
        }
        button.doClick(0);
    }

    // ---- setup ----

    private void install() {
        hideButtons();
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setFillsViewportHeight(true);

        buildRowBar();
        buildQuickBar();
        // the first component is painted on top
        for (JComponent c : new JComponent[] {dropLine, dragImage, rowBar, grip, addRow, tint}) {
            c.setVisible(false);
            table.add(c);
        }
        addActionColumn();
        installKeys();

        MouseAdapter tracker = new Tracker();
        for (Component c : new Component[] {table, grip, rowBar}) {
            c.addMouseListener(tracker);
            c.addMouseMotionListener(tracker);
        }
        for (Component c : rowBar.getComponents()) {
            c.addMouseListener(tracker);
            c.addMouseMotionListener(tracker);
        }

        watchModel();
        table.addPropertyChangeListener(e -> {
            switch (e.getPropertyName()) {
                case "rowHeight", "enabled" -> refresh(); // $NON-NLS-1$ // $NON-NLS-2$
                case "tableCellEditor" -> { // $NON-NLS-1$
                    place();
                    updateQuickBar();
                }
                case "model" -> { // $NON-NLS-1$
                    watchModel();
                    refresh();
                }
                default -> {
                }
            }
        });
        buttons.add().addPropertyChangeListener("enabled", e -> refresh()); // $NON-NLS-1$
        table.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                refresh();
            }

            @Override
            public void componentMoved(ComponentEvent e) {
                // scrolled: another row is under the mouse now
                setHover(rowAtMouse());
                updateQuickBar();
            }
        });
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateQuickBar();
            }
        });
        table.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                updateQuickBar();
            }

            @Override
            public void focusLost(FocusEvent e) {
                if (!e.isTemporary() && e.getOppositeComponent() != null) {
                    hideQuickBar();
                }
            }
        });
        table.addAncestorListener(new AncestorListener() {
            @Override
            public void ancestorAdded(AncestorEvent event) {
                refresh();
            }

            @Override
            public void ancestorRemoved(AncestorEvent event) {
                setHover(-1);
                hideQuickBar();
            }

            @Override
            public void ancestorMoved(AncestorEvent event) {
                updateQuickBar();
            }
        });
        refresh();
    }

    private void watchModel() {
        widenColumns();
        table.getModel().addTableModelListener(e -> SwingUtilities.invokeLater(() -> {
            if (e.getFirstRow() == TableModelEvent.HEADER_ROW) {
                widenColumns();
            }
            refresh();
        }));
    }

    private QuickBar.IconButton rowButton(String icon, String tip, Runnable action) {
        return new QuickBar.IconButton(icon, tip, this::rowColor, this::rowHoverColor, action);
    }

    private static QuickBar.IconButton barButton(String icon, String tip, Runnable action) {
        return new QuickBar.IconButton(icon, tip, ModernColors::muted, ModernColors::foreground, action);
    }

    private void buildRowBar() {
        rowBar.setOpaque(false);
        rowBar.setLayout(new BoxLayout(rowBar, BoxLayout.X_AXIS));
        if (buttons.browse() != null) {
            rowBar.add(rowButton("folder-open", buttons.browse().getText(), () -> clickOnRow(buttons.browse()))); // $NON-NLS-1$
        }
        if (buttons.detail() != null) {
            rowBar.add(rowButton("list-details", buttons.detail().getText(), () -> clickOnRow(buttons.detail()))); // $NON-NLS-1$
        }
        copyRow = rowButton("copy", text("copy"), () -> { // $NON-NLS-1$ // $NON-NLS-2$
            copy(new int[] {hover});
            copyRow.confirm();
        });
        rowBar.add(copyRow);
        rowBar.add(rowButton("plus", text("insert"), () -> insertRow(hover + 1))); // $NON-NLS-1$ // $NON-NLS-2$
        rowBar.add(new QuickBar.IconButton("trash", text("delete"), this::rowColor, this::rowDangerColor, // $NON-NLS-1$ // $NON-NLS-2$
                () -> delete(new int[] {hover})));
    }

    private void buildQuickBar() {
        copyRows = barButton("copy", text("copy"), () -> { // $NON-NLS-1$ // $NON-NLS-2$
            copy(table.getSelectedRows());
            copyRows.confirm();
        });
        quickBar.addButton(copyRows);
        quickBar.addButton(barButton("stack-2", text("duplicate"), this::duplicate)); // $NON-NLS-1$ // $NON-NLS-2$
        enableRows = barButton("eye", JMeterUtils.getResString("modern_hover_enable"), this::toggleEnabled); // $NON-NLS-1$ // $NON-NLS-2$
        if (enableColumn() >= 0) {
            quickBar.addButton(enableRows);
        }
        quickBar.addButton(barButton("chevron-up", text("up"), () -> moveBy(-1))); // $NON-NLS-1$ // $NON-NLS-2$
        quickBar.addButton(barButton("chevron-down", text("down"), () -> moveBy(1))); // $NON-NLS-1$ // $NON-NLS-2$
        quickBar.addButton(new QuickBar.IconButton("trash", text("delete"), ModernColors::muted, TableActions::danger, // $NON-NLS-1$ // $NON-NLS-2$
                () -> delete(table.getSelectedRows())));
        quickBar.addGap();
        quickBar.addButton(barButton("x", text("deselect"), table::clearSelection)); // $NON-NLS-1$ // $NON-NLS-2$
    }

    /** A color that shows on the row under the mouse: the selection can be a strong color. */
    private Color rowColor() {
        return table.isRowSelected(hover) ? table.getSelectionForeground() : ModernColors.muted();
    }

    private Color rowHoverColor() {
        return table.isRowSelected(hover) ? table.getSelectionForeground() : ModernColors.foreground();
    }

    private Color rowDangerColor() {
        return table.isRowSelected(hover) && UIManager.getInt("Component.borderWidth") > 1 // $NON-NLS-1$
                ? table.getSelectionForeground() : danger();
    }

    private static Color danger() {
        return ModernColors.palette(ModernColors.RED);
    }

    private static String text(String key) {
        return JMeterUtils.getResString("modern_table_" + key); // $NON-NLS-1$
    }

    /** Keeps room for the buttons of a row at the right end, so that they never cover a value or a check box. */
    private void addActionColumn() {
        if (table.getAutoResizeMode() == JTable.AUTO_RESIZE_OFF) {
            // columns can run past the right edge: the buttons float over the end of the row
            return;
        }
        int width = actionWidth();
        actionColumn = new TableColumn(0, width, new BlankRenderer(), new BlankEditor());
        actionColumn.setHeaderValue(""); // $NON-NLS-1$
        actionColumn.setMinWidth(width);
        actionColumn.setMaxWidth(width);
        actionColumn.setResizable(false);
        table.addColumn(actionColumn);
    }

    private int actionColumnIndex() {
        if (actionColumn != null) {
            for (int i = 0; i < table.getColumnCount(); i++) {
                if (table.getColumnModel().getColumn(i) == actionColumn) {
                    return i;
                }
            }
        }
        return -1;
    }

    private void installKeys() {
        bind("copy", KeyStroke.getKeyStroke(KeyEvent.VK_C, menuMask()), () -> copy(table.getSelectedRows())); // $NON-NLS-1$
        bind("cut", KeyStroke.getKeyStroke(KeyEvent.VK_X, menuMask()), () -> { // $NON-NLS-1$
            int[] rows = table.getSelectedRows();
            copy(rows);
            delete(rows);
        });
        bind("paste", KeyStroke.getKeyStroke(KeyEvent.VK_V, menuMask()), this::paste); // $NON-NLS-1$
        bind("modern.delete", KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), () -> delete(table.getSelectedRows())); // $NON-NLS-1$
        bind("modern.up", KeyStroke.getKeyStroke(KeyEvent.VK_UP, KeyEvent.ALT_DOWN_MASK), () -> moveBy(-1)); // $NON-NLS-1$
        bind("modern.down", KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, KeyEvent.ALT_DOWN_MASK), () -> moveBy(1)); // $NON-NLS-1$
    }

    private static int menuMask() {
        return Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    }

    private void bind(String name, KeyStroke key, Runnable action) {
        table.getInputMap(JComponent.WHEN_FOCUSED).put(key, name);
        table.getActionMap().put(name, new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                if (isActive()) {
                    action.run();
                }
            }
        });
    }

    // ---- actions ----

    /** Whether rows can be changed now: editors turn their table or their Add button off when they cannot. */
    private boolean isActive() {
        return table.isEnabled() && buttons.add().isEnabled();
    }

    private void clickOnRow(JButton button) {
        int row = hover;
        if (stopEditing() && isRow(row)) {
            table.setRowSelectionInterval(row, row);
            click(button);
        }
    }

    private boolean isRow(int row) {
        return row >= 0 && row < table.getRowCount();
    }

    /** Stops editing a cell, keeping its value. */
    private boolean stopEditing() {
        GuiUtils.stopTableEditing(table);
        return !table.isEditing();
    }

    private void copy(int[] rows) {
        if (!stopEditing() || rows.length == 0 || !isRow(rows[rows.length - 1])) {
            return;
        }
        TableModel model = table.getModel();
        List<String> columns = TableRows.columnNames(model);
        Object[][] values = values(rows);
        boolean headers = HEADER_EDITOR.equals(buttons.owner().getClass().getSimpleName())
                || inHeaderEditor();
        String text = TableRows.text(columns, values, headers ? ": " : "\t", this::isSecret); // $NON-NLS-1$ // $NON-NLS-2$
        try {
            GuiUtils.copyTextToClipboard(text);
            clip = new Clip(text, columns, List.of(values));
        } catch (IllegalStateException e) {
            // another program holds the clipboard
            log.warn("Cannot copy the rows to the clipboard", e);
        }
        reselect(rows);
    }

    private boolean inHeaderEditor() {
        for (Container c = table.getParent(); c != null; c = c.getParent()) {
            if (HEADER_EDITOR.equals(c.getClass().getSimpleName())) {
                return true;
            }
        }
        return false;
    }

    private boolean isSecret(int modelColumn) {
        int column = table.convertColumnIndexToView(modelColumn);
        return column >= 0 && table.getColumnModel().getColumn(column).getCellRenderer() instanceof JPasswordField;
    }

    private Object[][] values(int[] rows) {
        TableModel model = table.getModel();
        return IntStream.of(rows).mapToObj(row -> TableRows.values(model, row)).toArray(Object[][]::new);
    }

    private void paste() {
        int[] selected = table.getSelectedRows();
        if (!stopEditing()) {
            return;
        }
        String text;
        try {
            text = GuiUtils.getPastedText();
        } catch (UnsupportedFlavorException | IOException | IllegalStateException e) {
            log.warn("Cannot read the clipboard", e);
            return;
        }
        if (text == null || text.isBlank()) {
            return;
        }
        if (clip != null && clip.text().equals(text.replace("\r\n", "\n")) // $NON-NLS-1$ // $NON-NLS-2$
                && clip.columns().equals(TableRows.columnNames(table.getModel()))) {
            insert(clip.rows().toArray(Object[][]::new), selected.length == 0 ? table.getRowCount() : selected[selected.length - 1] + 1);
        } else if (buttons.paste() != null) {
            click(buttons.paste());
        }
    }

    private void duplicate() {
        int[] rows = table.getSelectedRows();
        if (stopEditing() && rows.length > 0) {
            insert(values(rows), rows[rows.length - 1] + 1);
        }
    }

    /** Adds a row at a place and starts editing it. */
    private void insertRow(int at) {
        if (stopEditing() && insert(new Object[1][0], at)) {
            edit(at);
        }
    }

    /** Adds rows with the given values, through the Add button, and selects them. */
    private boolean insert(Object[][] rows, int at) {
        TableModel model = table.getModel();
        int before = model.getRowCount();
        for (Object[] values : rows) {
            int count = model.getRowCount();
            click(buttons.add());
            if (model.getRowCount() != count + 1) {
                return false;
            }
            TableRows.set(model, count, values);
        }
        int[] added = IntStream.range(before, model.getRowCount()).toArray();
        moveRows(added, Math.min(at, before));
        return true;
    }

    private void edit(int row) {
        table.scrollRectToVisible(table.getCellRect(row, 0, true));
        for (int column = 0; column < table.getColumnCount(); column++) {
            if (column != actionColumnIndex() && table.getColumnClass(column) == String.class && table.editCellAt(row, column)) {
                table.getColumnModel().getSelectionModel().setSelectionInterval(column, column);
                table.getEditorComponent().requestFocusInWindow();
                return;
            }
        }
    }

    private void delete(int[] rows) {
        GuiUtils.cancelEditing(table);
        for (int i = rows.length - 1; i >= 0; i--) {
            if (isRow(rows[i])) {
                // one by one: some editors only delete the first selected row
                table.setRowSelectionInterval(rows[i], rows[i]);
                click(buttons.delete());
            }
        }
        if (table.getSelectedRowCount() > 1 || table.getRowCount() == 0) {
            table.clearSelection();
        }
        refresh();
    }

    private void moveBy(int step) {
        int[] rows = table.getSelectedRows();
        if (rows.length == 0 || !stopEditing()) {
            return;
        }
        int gap = step < 0 ? rows[0] - 1 : rows[rows.length - 1] + 2;
        if (gap >= 0 && gap <= table.getRowCount()) {
            moveRows(rows, gap);
        } else {
            reselect(rows);
        }
    }

    /** Moves rows together to the place before row {@code gap}, and selects them. */
    private void moveRows(int[] rows, int gap) {
        int[] order = TableRows.moved(table.getRowCount(), rows, gap);
        if (!TableRows.isUnchanged(order)) {
            TableRows.reorder(table.getModel(), order);
        }
        int first = gap - (int) IntStream.of(rows).filter(row -> row < gap).count();
        reselect(IntStream.range(first, first + rows.length).toArray());
        table.scrollRectToVisible(table.getCellRect(first, 0, true));
    }

    private void reselect(int[] rows) {
        ListSelectionModel selection = table.getSelectionModel();
        selection.setValueIsAdjusting(true);
        selection.clearSelection();
        for (int row : rows) {
            selection.addSelectionInterval(row, row);
        }
        selection.setValueIsAdjusting(false);
    }

    private int enableColumn() {
        return TableRows.columnNames(table.getModel()).indexOf(ENABLE_COLUMN);
    }

    private boolean allEnabled(int[] rows) {
        int column = enableColumn();
        return IntStream.of(rows).allMatch(row -> Boolean.TRUE.equals(table.getModel().getValueAt(row, column)));
    }

    private void toggleEnabled() {
        int[] rows = table.getSelectedRows();
        if (rows.length == 0 || !stopEditing()) {
            return;
        }
        boolean enable = !allEnabled(rows);
        for (int row : rows) {
            table.getModel().setValueAt(enable, row, enableColumn());
        }
        reselect(rows);
    }

    // ---- what is shown where ----

    /** Gives new columns of a table that keeps its column widths room for a value. */
    private void widenColumns() {
        if (table.getAutoResizeMode() == JTable.AUTO_RESIZE_OFF) {
            for (int i = 0; i < table.getColumnCount(); i++) {
                TableColumn column = table.getColumnModel().getColumn(i);
                if (column.getPreferredWidth() <= DEFAULT_COLUMN_WIDTH) {
                    column.setPreferredWidth(UIScale.scale(COLUMN_WIDTH));
                }
            }
        }
    }

    private void refresh() {
        int rows = table.getRowCount();
        // room for the line that adds a row
        int width = 0;
        for (int i = 0; i < table.getColumnCount(); i++) {
            width += table.getColumnModel().getColumn(i).getPreferredWidth();
        }
        if (table.getParent() != null) {
            // narrower columns are widened to the edge
            width = Math.max(width, table.getParent().getWidth());
        }
        Dimension size = new Dimension(width, top(rows) + UIScale.scale(ADD_ROW_HEIGHT));
        if (!size.equals(table.getPreferredSize())) {
            table.setPreferredSize(size);
            table.revalidate();
        }
        Rectangle visible = table.getVisibleRect();
        addRow.setBounds(0, top(rows), Math.max(visible.width, 1), UIScale.scale(ADD_ROW_HEIGHT));
        addRow.validate();
        addRow.setVisible(isActive());
        if (hover >= rows) {
            hover = -1;
        }
        place();
        updateQuickBar();
    }

    /** Top of a row, or the bottom of the last row for the row after it. Rows can have different heights. */
    private int top(int row) {
        if (row >= table.getRowCount()) {
            Rectangle last = table.getCellRect(table.getRowCount() - 1, 0, true);
            return last.y + last.height;
        }
        return table.getCellRect(row, 0, true).y;
    }

    private int actionWidth() {
        return rowBar.getPreferredSize().width + UIScale.scale(12);
    }

    private int rowAtMouse() {
        Point mouse = table.getMousePosition(true);
        return mouse == null ? -1 : table.rowAtPoint(mouse);
    }

    private void setHover(int row) {
        if (!dragging && row != hover) {
            hover = row;
            place();
        }
    }

    /** Puts the grip and the buttons on the row under the mouse. */
    private void place() {
        boolean show = isRow(hover) && isActive();
        // the field that edits a cell is painted on its own: nothing may lie on it
        boolean editing = table.isEditing() && table.getEditingRow() == hover;
        if (show) {
            Rectangle visible = table.getVisibleRect();
            int height = table.getRowHeight(hover);
            int y = top(hover);
            tint.setBounds(0, y, table.getWidth(), height - 1);
            grip.setBounds(visible.x, y, UIScale.scale(GRIP_WIDTH), height - 1);
            Dimension size = rowBar.getPreferredSize();
            int column = actionColumnIndex();
            int x = visible.x + visible.width - size.width - UIScale.scale(6);
            if (column >= 0) {
                Rectangle cell = table.getCellRect(hover, column, true);
                x = cell.x + (cell.width - size.width) / 2;
            }
            rowBar.setBounds(x, y + (height - 1 - size.height) / 2, size.width, size.height);
            rowBar.validate();
        }
        tint.setVisible(show && !dragging);
        grip.setVisible(show && !editing && table.getRowCount() > 1);
        rowBar.setVisible(show && !dragging && (!editing || actionColumn != null));
    }

    /** Shows the floating bar above the selected rows, or hides it. */
    private void updateQuickBar() {
        int[] rows = table.getSelectedRows();
        JRootPane root = SwingUtilities.getRootPane(table);
        if (rows.length < 2 || rows[rows.length - 1] >= table.getRowCount() || dragging || table.isEditing() || !table.isShowing()
                || !isActive() || root == null) {
            hideQuickBar();
            return;
        }
        quickBar.setText(MessageFormat.format(text("selected"), rows.length)); // $NON-NLS-1$
        if (enableColumn() >= 0) {
            boolean disable = allEnabled(rows);
            enableRows.show(disable ? "eye-off" : "eye", // $NON-NLS-1$ // $NON-NLS-2$
                    JMeterUtils.getResString(disable ? "modern_hover_disable" : "modern_hover_enable")); // $NON-NLS-1$ // $NON-NLS-2$
        }
        JLayeredPane layers = root.getLayeredPane();
        Rectangle visible = table.getVisibleRect();
        Dimension size = quickBar.getPreferredSize();
        int top = Math.max(visible.y, Math.min(top(rows[0]), visible.y + visible.height));
        Point p = SwingUtilities.convertPoint(table, visible.x + (visible.width - size.width) / 2, top - size.height, layers);
        int x = Math.max(0, Math.min(p.x, layers.getWidth() - size.width));
        quickBar.setBounds(x, Math.max(0, p.y), size.width, size.height);
        if (quickBar.getParent() != layers) {
            SwingUtilities.updateComponentTreeUI(quickBar);
            layers.add(quickBar, JLayeredPane.PALETTE_LAYER);
            quickBar.pop();
        }
        quickBar.validate();
        quickBar.repaint();
    }

    private void hideQuickBar() {
        Container parent = quickBar.getParent();
        if (parent != null) {
            parent.remove(quickBar);
            parent.repaint(quickBar.getX(), quickBar.getY(), quickBar.getWidth(), quickBar.getHeight());
        }
    }

    /** Follows the mouse over the table and over what lies on it. */
    private final class Tracker extends MouseAdapter {
        @Override
        public void mouseMoved(MouseEvent e) {
            follow(e);
        }

        @Override
        public void mouseEntered(MouseEvent e) {
            follow(e);
        }

        @Override
        public void mouseExited(MouseEvent e) {
            follow(e);
        }

        private void follow(MouseEvent e) {
            Point p = SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), table);
            setHover(table.getVisibleRect().contains(p) ? table.rowAtPoint(p) : -1);
        }
    }

    // ---- drag and drop ----

    /** The dots at the left end of a row; dragging them moves the row, or all selected rows. */
    private final class Grip extends JComponent {
        private static final long serialVersionUID = 1L;
        private int[] rows = {};
        private int gap;
        private int grabbed;

        Grip() {
            setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
            setToolTipText(text("drag")); // $NON-NLS-1$
            MouseAdapter mouse = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    if (SwingUtilities.isLeftMouseButton(e)) {
                        start(e);
                    }
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (dragging) {
                        drag(SwingUtilities.convertPoint(Grip.this, e.getPoint(), table));
                    }
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    if (dragging) {
                        drop();
                    }
                }
            };
            addMouseListener(mouse);
            addMouseMotionListener(mouse);
        }

        private void start(MouseEvent e) {
            int row = hover;
            int[] selected = table.getSelectedRows();
            if (!isRow(row) || !stopEditing()) {
                return;
            }
            table.requestFocusInWindow();
            rows = IntStream.of(selected).anyMatch(r -> r == row) ? selected : new int[] {row};
            reselect(rows);
            gap = -1;
            // the image starts at the first dragged row, whichever row was grabbed
            grabbed = IntStream.of(rows).filter(r -> r < row).map(table::getRowHeight).sum()
                    + SwingUtilities.convertPoint(this, e.getPoint(), table).y - top(row);
            dragImage.take(rows);
            dragging = true;
            place();
            updateQuickBar();
        }

        private void drag(Point p) {
            int height = table.getRowHeight();
            int row = table.rowAtPoint(new Point(1, Math.max(0, p.y)));
            if (row < 0) {
                gap = table.getRowCount();
            } else {
                gap = p.y < top(row) + table.getRowHeight(row) / 2 ? row : row + 1;
            }
            table.scrollRectToVisible(new Rectangle(p.x, p.y - height / 2, 1, height));
            int thickness = Math.max(2, UIScale.scale(2));
            dropLine.setBounds(0, Math.max(0, top(gap) - thickness), table.getWidth(), thickness);
            dropLine.setVisible(true);
            dragImage.setLocation(0, p.y - grabbed);
            dragImage.setVisible(true);
        }

        private void drop() {
            dragging = false;
            dropLine.setVisible(false);
            dragImage.setVisible(false);
            if (gap >= 0) {
                moveRows(rows, gap);
            }
            hover = rowAtMouse();
            place();
            updateQuickBar();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(rowColor());
                int dot = Math.max(2, UIScale.scale(2));
                int step = UIScale.scale(4);
                int x = (getWidth() - step - dot) / 2;
                int y = (getHeight() - 2 * step - dot) / 2;
                for (int i = 0; i < 6; i++) {
                    g2.fillOval(x + i % 2 * step, y + i / 2 * step, dot, dot);
                }
            } finally {
                g2.dispose();
            }
        }
    }

    /** The buttons of the row under the mouse. */
    private final class RowBar extends JPanel {
        private static final long serialVersionUID = 1L;

        @Override
        protected void paintComponent(Graphics g) {
            if (actionColumn == null) {
                // hide the value below the buttons
                g.setColor(table.isRowSelected(hover) ? table.getSelectionBackground() : table.getBackground());
                g.fillRect(0, 0, getWidth(), getHeight());
                paintTint(this, g);
            }
        }
    }

    /** Shows where dragged rows will go. */
    private static final class DropLine extends JComponent {
        private static final long serialVersionUID = 1L;

        @Override
        protected void paintComponent(Graphics g) {
            g.setColor(ModernColors.accent());
            g.fillRect(0, 0, getWidth(), getHeight());
        }
    }

    /** A picture of the dragged rows that follows the mouse. */
    private final class DragImage extends JComponent {
        private static final long serialVersionUID = 1L;
        private transient BufferedImage image;

        void take(int[] rows) {
            rowBar.setVisible(false);
            grip.setVisible(false);
            tint.setVisible(false);
            int shown = Math.min(rows.length, MAX_DRAGGED_ROWS);
            int height = IntStream.of(rows).limit(shown).map(table::getRowHeight).sum();
            double scale = table.getGraphicsConfiguration() == null ? 1
                    : table.getGraphicsConfiguration().getDefaultTransform().getScaleX();
            image = new BufferedImage((int) Math.ceil(table.getWidth() * scale), (int) Math.ceil(height * scale),
                    BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            try {
                g.scale(scale, scale);
                int y = 0;
                for (int i = 0; i < shown; i++) {
                    Graphics part = g.create(0, y, table.getWidth(), table.getRowHeight(rows[i]));
                    part.translate(0, -top(rows[i]));
                    table.print(part);
                    part.dispose();
                    y += table.getRowHeight(rows[i]);
                }
            } finally {
                g.dispose();
            }
            setSize(table.getWidth(), height);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setComposite(AlphaComposite.SrcOver.derive(0.85f));
                g2.drawImage(image, 0, 0, getWidth(), getHeight(), null);
                g2.setColor(ModernColors.withAlpha(ModernColors.accent(), 140));
                g2.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
            } finally {
                g2.dispose();
            }
        }
    }

    // ---- parts ----

    /** Lights up the row under the mouse, and lets the mouse through. */
    private static final class HoverTint extends JComponent {
        private static final long serialVersionUID = 1L;

        @Override
        public boolean contains(int x, int y) {
            return false;
        }

        @Override
        protected void paintComponent(Graphics g) {
            paintTint(this, g);
        }
    }

    private static void paintTint(JComponent c, Graphics g) {
        g.setColor(ModernColors.withAlpha(ModernColors.foreground(), 10));
        g.fillRect(0, 0, c.getWidth(), c.getHeight());
    }

    /** The line after the last row: a click adds a row, or pastes rows. */
    private final class AddRow extends JPanel {
        private static final long serialVersionUID = 1L;

        AddRow() {
            super(new FlowLayout(FlowLayout.LEADING, UIScale.scale(4), UIScale.scale(3)));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(0, UIScale.scale(2), 0, 0));
            boolean plain = JMeterUtils.getResString(ADD[0]).equals(buttons.add().getText());
            add(new Link("plus", plain ? text("add") : buttons.add().getText(), // $NON-NLS-1$ // $NON-NLS-2$
                    e -> insertRow(table.getRowCount())));
            if (buttons.paste() != null) {
                Link paste = new Link("clipboard", text("paste"), e -> paste()); // $NON-NLS-1$ // $NON-NLS-2$
                paste.setToolTipText(buttons.paste().getText());
                add(paste);
            }
        }
    }

    /** A quiet text button. */
    private static final class Link extends JButton {
        private static final long serialVersionUID = 1L;

        Link(String icon, String text, ActionListener action) {
            super(text, TablerIcon.of(icon, 14).withColor(ModernColors::muted));
            setRolloverIcon(TablerIcon.of(icon, 14).withColor(ModernColors::foreground));
            setFocusable(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setIconTextGap(UIScale.scale(6));
            setBorder(BorderFactory.createEmptyBorder(UIScale.scale(4), UIScale.scale(6), UIScale.scale(4), UIScale.scale(8)));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addActionListener(action);
        }

        @Override
        public Color getForeground() {
            return getModel() != null && getModel().isRollover() ? ModernColors.foreground() : ModernColors.muted();
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (getModel().isRollover()) {
                QuickBar.paintHover(this, g, ModernColors.foreground(), 24);
            }
            super.paintComponent(g);
        }
    }

    private final class BlankRenderer extends DefaultTableCellRenderer {
        private static final long serialVersionUID = 1L;

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus,
                int row, int column) {
            if (row == table.getRowCount() - 1 && addRow.getY() != top(row + 1)) {
                // the height of a row changed, which tables do not report
                SwingUtilities.invokeLater(TableActions.this::refresh);
            }
            return super.getTableCellRendererComponent(table, "", isSelected, false, row, column); // $NON-NLS-1$
        }
    }

    /** Keeps the column of the buttons from being edited. */
    private static final class BlankEditor extends DefaultCellEditor {
        private static final long serialVersionUID = 1L;

        BlankEditor() {
            super(new JTextField());
        }

        @Override
        public boolean isCellEditable(EventObject event) {
            return false;
        }
    }
}
