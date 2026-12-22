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
import java.awt.Dimension;
import java.awt.event.KeyEvent;

import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;

import org.apache.jmeter.gui.GuiPackage;
import org.apache.jmeter.gui.action.ActionNames;
import org.apache.jmeter.gui.action.ActionRouter;
import org.apache.jmeter.gui.tree.JMeterTreeNode;
import org.apache.jmeter.testelement.TestElement;
import org.apache.jmeter.testelement.TestPlan;
import org.apache.jmeter.util.JMeterUtils;

import com.formdev.flatlaf.util.UIScale;

/**
 * Items the modern window adds to the context menu of explorer elements: open in a new tab, rename, edit the
 * comment (the editor no longer shows the name and comment fields), and duplicate for the test plan.
 */
final class ExplorerMenuItems {
    private static final int ICON_SIZE = 16;

    private final JTree tree;
    private final EditorTabs tabs;

    ExplorerMenuItems(JTree tree, EditorTabs tabs) {
        this.tree = tree;
        this.tabs = tabs;
    }

    /** Adds the items to a context menu of the explorer. */
    void addTo(JPopupMenu popup) {
        if (popup.getInvoker() != tree) {
            return;
        }
        // the row right-clicked without selecting it, else the selection
        TreePath path = tree.getClientProperty(ExplorerHoverUI.CONTEXT_PATH) instanceof TreePath context
                ? context : tree.getSelectionPath();
        if (path == null || !(path.getLastPathComponent() instanceof JMeterTreeNode node)) {
            return;
        }
        int at = indexOf(popup, ActionNames.CUT);
        int index = at < 0 ? 0 : at;
        JMenuItem open = item("modern_open_in_new_tab", "app-window"); // $NON-NLS-1$ // $NON-NLS-2$
        open.putClientProperty(ExplorerHoverUI.KEEP_SELECTION, true);
        open.addActionListener(e -> tabs.openInNewTab(node));
        popup.insert(open, index++);
        JMenuItem rename = item("modern_rename", "pencil"); // $NON-NLS-1$ // $NON-NLS-2$
        rename.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F2, 0));
        rename.addActionListener(e -> SwingUtilities.invokeLater(() -> ExplorerRename.renameSelected(tree)));
        popup.insert(rename, index++);
        JMenuItem comment = item("modern_edit_comment", "message-2"); // $NON-NLS-1$ // $NON-NLS-2$
        comment.putClientProperty(ExplorerHoverUI.KEEP_SELECTION, true);
        comment.addActionListener(e -> editComment(node));
        popup.insert(comment, index++);
        if (index < popup.getComponentCount()) {
            popup.insert(new JPopupMenu.Separator(), index);
        }

        if (node.getTestElement() instanceof TestPlan && indexOf(popup, ActionNames.DUPLICATE) < 0) {
            int paste = indexOf(popup, ActionNames.PASTE);
            JMenuItem duplicate = item("duplicate", "stack-2"); // $NON-NLS-1$ // $NON-NLS-2$
            duplicate.setActionCommand(ActionNames.DUPLICATE_TEST_PLAN);
            duplicate.addActionListener(ActionRouter.getInstance());
            popup.insert(duplicate, paste < 0 ? popup.getComponentCount() : paste + 1);
        }
    }

    private static int indexOf(JPopupMenu popup, String command) {
        Component[] items = popup.getComponents();
        for (int i = 0; i < items.length; i++) {
            if (items[i] instanceof JMenuItem item && command.equals(item.getActionCommand())) {
                return i;
            }
        }
        return -1;
    }

    private static JMenuItem item(String resource, String icon) {
        return new JMenuItem(JMeterUtils.getResString(resource),
                TablerIcon.of(icon, ICON_SIZE).withColor(ModernColors::muted));
    }

    private void editComment(JMeterTreeNode node) {
        TestElement element = node.getTestElement();
        GuiPackage gui = GuiPackage.getInstance();
        gui.updateCurrentNode();
        JTextArea area = new JTextArea(element.getComment(), 6, 40);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        JScrollPane scroll = new JScrollPane(area);
        scroll.setPreferredSize(new Dimension(UIScale.scale(440), UIScale.scale(150)));
        SwingUtilities.invokeLater(area::requestFocusInWindow);
        int answer = JOptionPane.showConfirmDialog(gui.getMainFrame(), scroll,
                JMeterUtils.getResString("modern_edit_comment_title") + " " + node.getName(), // $NON-NLS-1$ // $NON-NLS-2$
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }
        String text = area.getText().trim();
        element.setComment(text.isEmpty() ? null : text);
        JMeterTreeNode current = gui.getCurrentNode();
        if (current != null && current.getTestElement() == element) {
            gui.refreshCurrentGui();
        }
        gui.setDirty(true);
        ((DefaultTreeModel) tree.getModel()).nodeChanged(node);
    }
}
