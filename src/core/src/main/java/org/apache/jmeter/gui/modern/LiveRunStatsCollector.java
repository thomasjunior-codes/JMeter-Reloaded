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

import org.apache.jmeter.engine.util.NoThreadClone;
import org.apache.jmeter.samplers.SampleEvent;
import org.apache.jmeter.samplers.SampleListener;
import org.apache.jmeter.samplers.SampleResult;
import org.apache.jmeter.testelement.AbstractTestElement;
import org.apache.jmeter.testelement.TestStateListener;
import org.apiguardian.api.API;

/**
 * Feeds the run summary of the modern window. The GUI adds one to the tree it runs, next to the thread groups,
 * so it hears every sample; it is never part of a saved test plan. All instances report to the same figures.
 */
@API(since = "6.0", status = API.Status.EXPERIMENTAL)
public class LiveRunStatsCollector extends AbstractTestElement implements SampleListener, TestStateListener, NoThreadClone {
    private static final long serialVersionUID = 1L;

    @Override
    public void sampleOccurred(SampleEvent e) {
        SampleResult r = e.getResult();
        if (r != null) {
            LiveRunStats.getInstance().sampleOccurred(r);
        }
    }

    @Override
    public void sampleStarted(SampleEvent e) {
        // not needed
    }

    @Override
    public void sampleStopped(SampleEvent e) {
        // not needed
    }

    @Override
    public void testStarted() {
        LiveRunStats.getInstance().testStarted();
    }

    @Override
    public void testStarted(String host) {
        testStarted();
    }

    @Override
    public void testEnded() {
        LiveRunStats.getInstance().testEnded();
    }

    @Override
    public void testEnded(String host) {
        testEnded();
    }
}
