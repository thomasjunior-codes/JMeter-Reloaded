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

import java.awt.Component;

import javax.swing.BorderFactory;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.TableCellRenderer;

import com.formdev.flatlaf.util.UIScale;

/**
 * Shows text of one or more lines in a table like the values of other tables. A row is as high as its text, and
 * has room for one more line while the text is edited.
 */
final class MultiLineCell implements TableCellRenderer {
    /** Marks a cell editor that resizes its row. */
    private static final String GROWS = "modern.multiLine.grows"; // $NON-NLS-1$

    private final JTextArea area = new JTextArea();

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus,
            int row, int column) {
        area.setFont(table.getFont());
        area.setText(value == null ? "" : value.toString()); // $NON-NLS-1$
        area.setBackground(isSelected ? table.getSelectionBackground() : table.getBackground());
        area.setForeground(isSelected ? table.getSelectionForeground() : table.getForeground());
        int side = UIScale.scale(12);
        int top = topMargin(area);
        area.setBorder(BorderFactory.createEmptyBorder(top, side, top, side));
        if (!table.isEditing() || table.getEditingRow() != row) {
            fit(table, row, area, area.getLineCount());
        }
        return area;
    }

    /** Space above the text that puts a single line in the middle of its row. */
    static int topMargin(JTextArea area) {
        return Math.max(1, (rowHeight() - 1 - lineHeight(area)) / 2);
    }

    private static int rowHeight() {
        int height = UIManager.getInt("Modern.tableRowHeight"); // $NON-NLS-1$
        return UIScale.scale(height > 0 ? height : 30);
    }

    private static int lineHeight(JTextArea area) {
        return area.getFontMetrics(area.getFont()).getHeight();
    }

    private static void fit(JTable table, int row, JTextArea area, int lines) {
        int height = rowHeight() + (lines - 1) * lineHeight(area);
        if (table.getRowHeight(row) != height) {
            table.setRowHeight(row, height);
        }
    }

    /** Makes the row that a text area edits follow the number of lines. */
    static void grow(JTable table, JTextArea editor) {
        fit(table, table.getEditingRow(), editor, editor.getLineCount() + 1);
        if (editor.getClientProperty(GROWS) != null) {
            return;
        }
        editor.putClientProperty(GROWS, true);
        editor.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                update();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                update();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                // attributes only
            }

            private void update() {
                if (table.isEditing() && SwingUtilities.isDescendingFrom(editor, table)) {
                    fit(table, table.getEditingRow(), editor, editor.getLineCount() + 1);
                }
            }
        });
    }
}
