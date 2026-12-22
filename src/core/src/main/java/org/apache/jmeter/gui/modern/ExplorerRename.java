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
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.EventObject;

import javax.swing.JComponent;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.tree.DefaultTreeCellEditor;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.TreePath;

import org.apache.jmeter.gui.GuiPackage;
import org.apache.jmeter.gui.tree.JMeterTreeNode;
import org.apache.jmeter.testelement.TestElement;

import com.formdev.flatlaf.util.UIScale;

/**
 * Renames elements in the explorer: F2, or a click on the selected element, edits its name in place, as in a
 * file explorer. Enter keeps the new name and Escape cancels. The editor panel no longer needs a name field.
 */
final class ExplorerRename extends DefaultTreeCellEditor {
    private TestElement editedElement;

    private ExplorerRename(JTree tree, DefaultTreeCellRenderer renderer) {
        super(tree, renderer);
    }

    static void install(JTree tree, DefaultTreeCellRenderer renderer) {
        ExplorerRename editor = new ExplorerRename(tree, renderer);
        tree.setCellEditor(editor);
        tree.setEditable(true);
        tree.setInvokesStopCellEditing(true);
        tree.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_F2, 0), "startEditing"); // $NON-NLS-1$
    }

    /** Starts editing the name of the selected element. */
    static void renameSelected(JTree tree) {
        TreePath path = tree.getSelectionPath();
        if (path != null) {
            tree.startEditingAtPath(path);
        }
    }

    @Override
    public boolean isCellEditable(EventObject event) {
        TreePath path = event instanceof MouseEvent me ? tree.getPathForLocation(me.getX(), me.getY())
                : tree.getSelectionPath();
        if (path == null || !(path.getLastPathComponent() instanceof JMeterTreeNode node)
                || node.getParent() == null) {
            return false;
        }
        return super.isCellEditable(event);
    }

    @Override
    public Component getTreeCellEditorComponent(JTree t, Object value, boolean isSelected, boolean expanded,
            boolean leaf, int row) {
        String name = value instanceof JMeterTreeNode node ? node.getName() : String.valueOf(value);
        editedElement = value instanceof JMeterTreeNode node ? node.getTestElement() : null;
        Component c = super.getTreeCellEditorComponent(t, name, isSelected, expanded, leaf, row);
        if (value instanceof JMeterTreeNode node) {
            editingIcon = ElementKind.iconFor(node.getTestElement(), ExplorerCellRenderer.ICON_SIZE);
            offset = editingIcon.getIconWidth() + UIScale.scale(8);
        }
        if (editingComponent instanceof JTextField field) {
            field.selectAll();
        }
        return c;
    }

    @Override
    protected void determineOffset(JTree t, Object value, boolean isSelected, boolean expanded, boolean leaf,
            int row) {
        super.determineOffset(t, value, isSelected, expanded, leaf, row);
        if (value instanceof JMeterTreeNode node) {
            editingIcon = ElementKind.iconFor(node.getTestElement(), ExplorerCellRenderer.ICON_SIZE);
            offset = editingIcon.getIconWidth() + UIScale.scale(8);
        }
    }

    /**
     * Applies the new name, then returns the element itself: the tree model stores the returned value as the
     * node's user object, which must stay the test element.
     */
    @Override
    public Object getCellEditorValue() {
        Object value = super.getCellEditorValue();
        TestElement element = editedElement;
        if (element == null) {
            return value;
        }
        String name = value == null ? "" : value.toString().trim(); // $NON-NLS-1$
        if (!name.isEmpty() && !name.equals(element.getName())) {
            apply(element, name);
        }
        return element;
    }

    private static void apply(TestElement element, String name) {
        GuiPackage gui = GuiPackage.getInstance();
        if (gui == null) {
            element.setName(name);
            return;
        }
        // keep the edits made in the editor, then rename, then show the new name in the editor
        gui.updateCurrentNode();
        element.setName(name);
        JMeterTreeNode current = gui.getCurrentNode();
        if (current != null && current.getTestElement() == element) {
            gui.refreshCurrentGui();
        }
        gui.setDirty(true);
    }
}
