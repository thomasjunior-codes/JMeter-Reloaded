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

package org.apache.jmeter.report.analysis;

import org.apache.jmeter.report.core.Sample;
import org.apache.jmeter.report.processor.AbstractSampleConsumer;

/** Collects the {@link Timeline} of a run from its samples. */
public final class TimelineConsumer extends AbstractSampleConsumer {
    static final String NAME = "timeline"; // $NON-NLS-1$

    private final Timeline timeline = new Timeline();

    public TimelineConsumer() {
        setName(NAME);
    }

    @Override
    public void startConsuming() {
        startProducing();
    }

    @Override
    public void consume(Sample sample, int channel) {
        if (!sample.isController()) {
            // "Shoppers 1-12" is a thread of the group "Shoppers 1"
            String thread = sample.getThreadName();
            int dash = thread.lastIndexOf('-');
            timeline.add(sample.getEndTime(), sample.getElapsedTime(), sample.getSuccess(),
                    dash > 0 ? thread.substring(0, dash) : thread, sample.getGroupThreads());
        }
    }

    @Override
    public void stopConsuming() {
        setDataToContext(getName(), timeline);
        stopProducing();
    }
}
