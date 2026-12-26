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

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;

import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableModel;

import org.apache.jorphan.gui.ObjectTableModel;

/**
 * Reads and reorders the rows of the tables of the element editors, whatever model they use.
 */
final class TableRows {
    /** Column that JMeter's "Add from Clipboard" does not know: it goes last in copied text. */
    private static final String CONTENT_TYPE = "content_type"; // $NON-NLS-1$
    private static final String HIDDEN = "********"; // $NON-NLS-1$

    private TableRows() {
    }

    /**
     * The order of the rows after some of them moved together.
     *
     * @param count number of rows
     * @param rows the rows to move, ascending
     * @param gap where to: before row {@code gap}, or at the end when it equals {@code count}
     * @return for each new position, the row that is there now
     */
    static int[] moved(int count, int[] rows, int gap) {
        Set<Integer> moving = new HashSet<>();
        for (int row : rows) {
            moving.add(row);
        }
        int[] order = new int[count];
        int n = 0;
        for (int i = 0; i <= count; i++) {
            if (i == gap) {
                for (int row : rows) {
                    order[n++] = row;
                }
            }
            if (i < count && !moving.contains(i)) {
                order[n++] = i;
            }
        }
        return order;
    }

    static boolean isUnchanged(int[] order) {
        for (int i = 0; i < order.length; i++) {
            if (order[i] != i) {
                return false;
            }
        }
        return true;
    }

    /**
     * Puts the rows of a model in another order.
     *
     * @param model the model
     * @param order for each new position, the row that is there now
     */
    static void reorder(TableModel model, int[] order) {
        if (model instanceof ObjectTableModel objects) {
            // move the objects themselves: they can hold more than the columns show
            List<Object> list = objects.getObjectListAsList();
            Object[] before = list.toArray();
            for (int i = 0; i < order.length; i++) {
                list.set(i, before[order[i]]);
            }
        } else {
            Object[][] before = new Object[order.length][];
            for (int i = 0; i < order.length; i++) {
                before[i] = values(model, i);
            }
            for (int i = 0; i < order.length; i++) {
                if (order[i] != i) {
                    set(model, i, before[order[i]]);
                }
            }
        }
        if (model instanceof AbstractTableModel table) {
            table.fireTableDataChanged();
        }
    }

    static Object[] values(TableModel model, int row) {
        Object[] values = new Object[model.getColumnCount()];
        Arrays.setAll(values, column -> model.getValueAt(row, column));
        return values;
    }

    static void set(TableModel model, int row, Object[] values) {
        for (int column = 0; column < values.length; column++) {
            if (values[column] != null) {
                model.setValueAt(values[column], row, column);
            }
        }
    }

    static List<String> columnNames(TableModel model) {
        String[] names = new String[model.getColumnCount()];
        Arrays.setAll(names, model::getColumnName);
        return Arrays.asList(names);
    }

    /**
     * The rows as text that spreadsheets and JMeter's "Add from Clipboard" read: a line per row, starting with the
     * name and the value. An on/off column in front is left out.
     *
     * @param columns the names of the columns
     * @param rows the values of the rows
     * @param separator text between two columns
     * @param secret tells the columns whose values must not be readable
     * @return the text
     */
    static String text(List<String> columns, Object[][] rows, String separator, IntPredicate secret) {
        StringBuilder sb = new StringBuilder();
        for (Object[] row : rows) {
            if (!sb.isEmpty()) {
                sb.append('\n');
            }
            StringBuilder last = new StringBuilder();
            boolean first = true;
            for (int column = 0; column < row.length; column++) {
                if (column == 0 && row.length > 1 && row[column] instanceof Boolean) {
                    continue;
                }
                String value = secret.test(column) ? HIDDEN : cell(row[column], rows.length > 1);
                if (CONTENT_TYPE.equals(columns.get(column))) {
                    last.append(separator).append(value);
                    continue;
                }
                if (!first) {
                    sb.append(separator);
                }
                first = false;
                sb.append(value);
            }
            sb.append(last);
        }
        return sb.toString();
    }

    private static String cell(Object value, boolean oneLine) {
        String text = value == null ? "" : value.toString(); // $NON-NLS-1$
        // a line break inside a value would start a new row
        return oneLine ? text.replaceAll("[\\t\\r\\n]+", " ") : text; // $NON-NLS-1$ // $NON-NLS-2$
    }
}
