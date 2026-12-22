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

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import org.apache.jmeter.gui.tree.JMeterTreeNode;
import org.apache.jmeter.testelement.TestPlan;
import org.apache.jmeter.threads.AbstractThreadGroup;

/**
 * Which elements of the explorer run, for its run and stop buttons. Used on the event dispatch thread only.
 */
final class RunState {
    private static final Set<JMeterTreeNode> RUNNING = Collections.newSetFromMap(new IdentityHashMap<>());
    private static JMeterTreeNode starting;
    private static boolean running;

    private RunState() {
    }

    static boolean isTestPlan(JMeterTreeNode node) {
        return node.getTestElement() instanceof TestPlan;
    }

    private static boolean isThreadGroup(JMeterTreeNode node) {
        return node.getTestElement() instanceof AbstractThreadGroup;
    }

    /** The test plan and enabled thread groups can be run on their own, when no test runs. */
    static boolean canRun(JMeterTreeNode node) {
        return !running && (isTestPlan(node) || (isThreadGroup(node) && node.isEnabled()));
    }

    /** Every element but the test plan can be disabled. */
    static boolean canToggle(JMeterTreeNode node) {
        return !isTestPlan(node);
    }

    /** @return whether a test runs in this GUI */
    static boolean isAnyRunning() {
        return running;
    }

    static boolean isRunning(JMeterTreeNode node) {
        return running && RUNNING.contains(node);
    }

    /** Remembers the element whose run button was pressed, so the test that starts next marks it only. */
    static void starting(JMeterTreeNode node) {
        starting = node;
    }

    /**
     * Called when a test starts or ends.
     *
     * @param isRunning whether a test runs
     * @param root the root of the test plan tree
     */
    static void setRunning(boolean isRunning, JMeterTreeNode root) {
        running = isRunning;
        RUNNING.clear();
        if (isRunning && root != null) {
            JMeterTreeNode plan = root.getChildCount() > 0 ? (JMeterTreeNode) root.getChildAt(0) : null;
            if (plan != null) {
                RUNNING.add(plan);
                if (starting != null && isThreadGroup(starting)) {
                    RUNNING.add(starting);
                } else {
                    for (int i = 0; i < plan.getChildCount(); i++) {
                        JMeterTreeNode child = (JMeterTreeNode) plan.getChildAt(i);
                        if (isThreadGroup(child) && child.isEnabled()) {
                            RUNNING.add(child);
                        }
                    }
                }
            }
        }
        starting = null;
    }
}
