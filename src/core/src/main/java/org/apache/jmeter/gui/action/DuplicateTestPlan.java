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

import java.awt.event.ActionEvent;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Set;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileNameExtensionFilter;

import org.apache.jmeter.gui.GuiPackage;
import org.apache.jmeter.gui.tree.JMeterTreeNode;
import org.apache.jmeter.save.SaveService;
import org.apache.jmeter.util.JMeterUtils;
import org.apache.jorphan.collections.HashTree;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.auto.service.AutoService;

/**
 * Duplicates the whole test plan: saves a copy of it under a new file name, then offers to open the copy.
 * JMeter shows one test plan at a time, so the copy is a new file rather than a second plan in the tree.
 */
@AutoService(Command.class)
public class DuplicateTestPlan extends AbstractAction {
    private static final Logger log = LoggerFactory.getLogger(DuplicateTestPlan.class);
    private static final Set<String> COMMANDS = Set.of(ActionNames.DUPLICATE_TEST_PLAN);

    @Override
    public Set<String> getActionNames() {
        return COMMANDS;
    }

    @Override
    public void doAction(ActionEvent e) {
        GuiPackage gui = GuiPackage.getInstance();
        gui.updateCurrentNode();
        File copy = chooseFile(gui);
        if (copy == null) {
            return;
        }
        HashTree tree = gui.getTreeModel().getTestPlan();
        convert(tree);
        try (FileOutputStream out = new FileOutputStream(copy)) {
            SaveService.saveTree(tree, out);
        } catch (IOException | RuntimeException ex) {
            log.error("Unable to save a copy of the test plan to {}", copy, ex);
            JOptionPane.showMessageDialog(gui.getMainFrame(), ex.getMessage(),
                    JMeterUtils.getResString("error_title"), JOptionPane.ERROR_MESSAGE); // $NON-NLS-1$
            return;
        }
        String question = MessageFormat.format(JMeterUtils.getResString("modern_duplicate_plan_open"), // $NON-NLS-1$
                copy.getName());
        int answer = JOptionPane.showConfirmDialog(gui.getMainFrame(), question,
                JMeterUtils.getResString("duplicate"), JOptionPane.YES_NO_OPTION); // $NON-NLS-1$
        if (answer == JOptionPane.YES_OPTION && Close.performAction(e)) {
            Load.loadProjectFile(e, copy, false);
        }
    }

    private static File chooseFile(GuiPackage gui) {
        String current = gui.getTestPlanFile();
        File dir = current == null ? new File(JMeterUtils.getJMeterBinDir()) : new File(current).getAbsoluteFile().getParentFile();
        String base = current == null ? planName(gui) : new File(current).getName().replaceFirst("(?i)\\.jmx$", ""); // $NON-NLS-1$ // $NON-NLS-2$
        JFileChooser chooser = new JFileChooser(dir);
        chooser.setDialogTitle(JMeterUtils.getResString("duplicate")); // $NON-NLS-1$
        chooser.setFileFilter(new FileNameExtensionFilter("JMeter test plan (*.jmx)", "jmx")); // $NON-NLS-1$ // $NON-NLS-2$
        chooser.setSelectedFile(new File(dir, base + " - Copy.jmx")); // $NON-NLS-1$
        if (chooser.showSaveDialog(gui.getMainFrame()) != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        File file = chooser.getSelectedFile();
        if (!file.getName().toLowerCase(java.util.Locale.ROOT).endsWith(Save.JMX_FILE_EXTENSION)) {
            file = new File(file.getParentFile(), file.getName() + Save.JMX_FILE_EXTENSION);
        }
        if (file.exists() && JOptionPane.showConfirmDialog(gui.getMainFrame(),
                JMeterUtils.getResString("save_overwrite_existing_file"), // $NON-NLS-1$
                JMeterUtils.getResString("save?"), JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) { // $NON-NLS-1$
            return null;
        }
        return file;
    }

    private static String planName(GuiPackage gui) {
        JMeterTreeNode root = (JMeterTreeNode) gui.getTreeModel().getRoot();
        String name = root.getChildCount() > 0 ? ((JMeterTreeNode) root.getChildAt(0)).getName() : null;
        return name == null || name.isBlank() ? "Test Plan" : name.replaceAll("[\\\\/:*?\"<>|]", "_"); // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
    }

    /** Replaces the tree nodes with their test elements, as saving expects. */
    private static void convert(HashTree tree) {
        for (Object o : new ArrayList<>(tree.list())) {
            JMeterTreeNode item = (JMeterTreeNode) o;
            convert(tree.getTree(item));
            tree.replaceKey(item, item.getTestElement());
        }
    }
}
