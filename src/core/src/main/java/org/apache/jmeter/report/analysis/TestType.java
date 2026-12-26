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

/** What a run is meant to find out. */
enum TestType {
    LOAD("Load test", "Does the system hold the expected load?"), // $NON-NLS-1$ // $NON-NLS-2$
    STRESS("Stress test", "How does the system behave as the load grows beyond the expected one?"), // $NON-NLS-1$ // $NON-NLS-2$
    SPIKE("Spike test", "Does the system survive a sudden peak, and recover from it?"), // $NON-NLS-1$ // $NON-NLS-2$
    SOAK("Soak test", "Does the system stay as fast over a long time?"), // $NON-NLS-1$ // $NON-NLS-2$
    BREAKPOINT("Breakpoint test", "At which load does the system stop keeping up?"); // $NON-NLS-1$ // $NON-NLS-2$

    private final String title;
    private final String question;

    TestType(String title, String question) {
        this.title = title;
        this.question = question;
    }

    String title() {
        return title;
    }

    String question() {
        return question;
    }
}
