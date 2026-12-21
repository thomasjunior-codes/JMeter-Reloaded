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

package org.apache.jmeter.visualizers.live;

import org.apache.jmeter.gui.modern.OpensOnTestStart;
import org.apache.jmeter.reporters.ResultCollector;

/**
 * Test element of the live dashboard: a result collector that also tells its dashboard when a run starts and ends.
 * Like any listener, it sees the samples of its scope, so under a thread group it shows that group only.
 */
public class LiveDashboard extends ResultCollector implements OpensOnTestStart {
    private static final long serialVersionUID = 1L;

    @Override
    public void testStarted(String host) {
        super.testStarted(host);
        if (getVisualizer() instanceof LiveDashboardGui gui) {
            gui.runStarted();
        }
    }

    @Override
    public void testEnded(String host) {
        super.testEnded(host);
        if (getVisualizer() instanceof LiveDashboardGui gui) {
            gui.runEnded();
        }
    }
}
