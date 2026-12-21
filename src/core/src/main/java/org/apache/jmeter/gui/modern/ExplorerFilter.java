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

import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreeNode;

import org.apache.jmeter.gui.tree.JMeterTreeNode;

/**
 * Text filter of the explorer. Elements whose name contains the text are matches; the renderer shows them in
 * bold and dims every element that is neither a match nor on the way to one.
 */
final class ExplorerFilter {
    private String query = "";
    private final List<JMeterTreeNode> matches = new ArrayList<>();
    private final Set<TreeNode> matchSet = new HashSet<>();
    private final Set<TreeNode> ancestors = new HashSet<>();

    boolean isActive() {
        return !query.isEmpty();
    }

    boolean matches(TreeNode node) {
        return matchSet.contains(node);
    }

    boolean leadsToMatch(TreeNode node) {
        return ancestors.contains(node);
    }

    List<JMeterTreeNode> getMatches() {
        return Collections.unmodifiableList(matches);
    }

    void update(String text, TreeNode root) {
        query = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        matches.clear();
        matchSet.clear();
        ancestors.clear();
        if (query.isEmpty() || !(root instanceof DefaultMutableTreeNode rootNode)) {
            return;
        }
        Enumeration<TreeNode> all = rootNode.preorderEnumeration();
        while (all.hasMoreElements()) {
            if (all.nextElement() instanceof JMeterTreeNode node && node != root
                    && node.getName() != null
                    && node.getName().toLowerCase(Locale.ROOT).contains(query)) {
                matches.add(node);
                matchSet.add(node);
                for (TreeNode p = node.getParent(); p != null; p = p.getParent()) {
                    ancestors.add(p);
                }
            }
        }
    }
}
