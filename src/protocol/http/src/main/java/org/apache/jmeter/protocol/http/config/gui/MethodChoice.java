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

package org.apache.jmeter.protocol.http.config.gui;

import java.awt.Component;

import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;

import org.apache.jmeter.gui.modern.TablerIcon;
import org.apache.jmeter.util.JMeterUtils;
import org.apache.jorphan.gui.JLabeledChoice;

/**
 * Drop-down list of HTTP methods. Its last entry asks for another method, such as a custom verb or
 * <code>${method}</code>; a method of a test plan that is not in the list is added to it.
 */
class MethodChoice extends JLabeledChoice {
    private static final long serialVersionUID = 1L;
    private static final int MAX_ROWS = 24;

    /** The entry that asks for a method. */
    private final String askEntry = JMeterUtils.getResString("modern_method_custom"); // $NON-NLS-1$
    private final int standardMethods;
    private final JComboBox<String> list;
    /** The selected method; stays the same while {@link #askEntry} is selected. */
    private String current;

    @SuppressWarnings("unchecked")
    MethodChoice(String label, String[] methods) {
        super(label, methods);
        standardMethods = methods.length;
        list = (JComboBox<String>) getComponentList().get(1);
        list.addItem(askEntry);
        list.setMaximumRowCount(MAX_ROWS);
        list.setRenderer(new MethodRenderer());
        current = super.getText();
        list.addItemListener(e -> {
            Object selected = list.getSelectedItem();
            if (!askEntry.equals(selected)) {
                current = selected == null ? "" : selected.toString(); // $NON-NLS-1$
            }
        });
        // a click selects the entry before the list closes, the arrow keys may only pass over it
        list.addActionListener(e -> SwingUtilities.invokeLater(this::askIfChosen));
        list.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                // nothing to do
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
                SwingUtilities.invokeLater(MethodChoice.this::askIfChosen);
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
                // popupMenuWillBecomeInvisible follows
            }
        });
    }

    private void askIfChosen() {
        if (!askEntry.equals(list.getSelectedItem()) || list.isPopupVisible()) {
            return;
        }
        String before = current;
        setText(before);
        Object answer = JOptionPane.showInputDialog(this, JMeterUtils.getResString("modern_method_prompt"), // $NON-NLS-1$
                JMeterUtils.getResString("modern_method_title"), JOptionPane.PLAIN_MESSAGE, null, null, // $NON-NLS-1$
                indexOf(before) < standardMethods ? "" : before); // $NON-NLS-1$
        if (answer != null && !answer.toString().isBlank()) {
            setText(answer.toString().trim());
        }
    }

    /** Selects a method, adding it to the list if needed. An empty text selects nothing. */
    @Override
    public void setText(String method) {
        if (method == null || method.isEmpty()) {
            setSelectedIndex(-1);
            current = ""; // $NON-NLS-1$
            return;
        }
        if (indexOf(method) < 0) {
            // one entry for the current custom method, right above the one that asks for another
            int index = list.getItemCount() - 1;
            list.insertItemAt(method, index);
            list.setSelectedIndex(index);
            if (index > standardMethods) {
                list.removeItemAt(index - 1);
            }
        } else {
            super.setText(method);
        }
        current = method;
    }

    /** The selected method, never the entry that asks for one. */
    @Override
    public String getText() {
        return askEntry.equals(list.getSelectedItem()) ? current : super.getText();
    }

    private int indexOf(String method) {
        for (int i = 0; i < list.getItemCount(); i++) {
            if (method.equals(list.getItemAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private final class MethodRenderer extends DefaultListCellRenderer {
        private static final long serialVersionUID = 1L;

        @Override
        public Component getListCellRendererComponent(JList<?> values, Object value, int index, boolean isSelected,
                boolean cellHasFocus) {
            super.getListCellRendererComponent(values, value, index, isSelected, cellHasFocus);
            setIcon(askEntry.equals(value) ? TablerIcon.of("pencil", 14) : null); // $NON-NLS-1$
            return this;
        }
    }
}
