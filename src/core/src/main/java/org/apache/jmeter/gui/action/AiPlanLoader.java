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

package org.apache.jmeter.gui.action;

import java.awt.Component;
import java.awt.event.ActionEvent;
import java.io.File;
import java.io.IOException;

import javax.swing.JTree;

import org.apache.jmeter.exceptions.IllegalUserActionException;
import org.apache.jmeter.gui.GuiPackage;
import org.apache.jmeter.save.SaveService;
import org.apache.jmeter.testelement.TestElement;
import org.apache.jmeter.testelement.TestPlan;
import org.apache.jorphan.collections.HashTree;
import org.apiguardian.api.API;

/**
 * Puts a test plan the AI assistant wrote into the GUI: in place of the open plan and tied to its file, as a new plan
 * without a file of its own (like a template), or merged into the open plan.
 */
@API(since = "6.0", status = API.Status.EXPERIMENTAL)
public final class AiPlanLoader {
    private AiPlanLoader() {
    }

    /**
     * Opens the plan in place of the current one, after the usual question about unsaved changes, or merges it into
     * the selected element.
     *
     * @param source the component the user clicked
     * @param plan the JMX file, already checked to load
     * @param merge {@code true} to add the plan's elements to the current plan
     */
    public static void load(Component source, File plan, boolean merge) {
        ActionEvent e = new ActionEvent(source, ActionEvent.ACTION_PERFORMED, merge ? ActionNames.MERGE : ActionNames.OPEN);
        if (!merge && !Close.performAction(e)) {
            return;
        }
        Load.loadProjectFile(e, plan, merge, false);
    }

    /**
     * Replaces the open plan with the given one but keeps the open plan's file, so Save writes the change there. The
     * plan is marked as changed, so closing JMeter asks to save it.
     *
     * @param source the component the user clicked
     * @param plan the JMX file, already checked to load
     * @throws IOException when the file cannot be read or does not hold a whole test plan
     */
    public static void apply(Component source, File plan) throws IOException {
        HashTree tree;
        try {
            tree = SaveService.loadTree(plan);
        } catch (RuntimeException e) {
            throw new IOException(e.getMessage(), e);
        }
        if (tree == null || tree.isEmpty() || !(tree.getArray()[0] instanceof TestPlan)) {
            throw new IOException("The plan has no Test Plan element at its root"); // $NON-NLS-1$
        }
        GuiPackage gui = GuiPackage.getInstance();
        ActionRouter router = ActionRouter.getInstance();
        router.doActionNow(new ActionEvent(source, ActionEvent.ACTION_PERFORMED, ActionNames.STOP_THREAD));
        // unlike clearTestPlan(), this keeps the test plan file and the folder relative paths resolve against
        gui.clearTestPlan((TestElement) tree.getArray()[0]);
        try {
            gui.addSubTree(tree);
        } catch (IllegalUserActionException | RuntimeException e) {
            throw new IOException(e.getMessage(), e);
        }
        gui.updateCurrentGui();
        JTree jTree = gui.getMainFrame().getTree();
        for (int i = 0; i < jTree.getRowCount(); i++) {
            jTree.expandRow(i);
        }
        jTree.setSelectionPath(jTree.getPathForRow(1));
        // the dirty check treats elements it has not recorded as changes, as after a merge
        router.actionPerformed(new ActionEvent(source, ActionEvent.ACTION_PERFORMED, ActionNames.SUB_TREE_MERGED));
        gui.getMainFrame().repaint();
    }
}
