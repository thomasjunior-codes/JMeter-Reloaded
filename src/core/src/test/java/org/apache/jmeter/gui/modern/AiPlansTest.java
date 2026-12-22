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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class AiPlansTest {
    private static final String PLAN = "<jmeterTestPlan version=\"1.2\">\n  <hashTree>\n"
            + "    <TestPlan guiclass=\"TestPlanGui\" testclass=\"TestPlan\" testname=\"Shop\">\n"
            + "      <elementProp name=\"vars\" elementType=\"Arguments\" testname=\"User Defined Variables\"/>\n    </TestPlan>\n"
            + "    <hashTree>\n      <ThreadGroup testname=\"Users\"/>\n      <hashTree/>\n    </hashTree>\n"
            + "  </hashTree>\n</jmeterTestPlan>";

    @Test
    void splitsProseAndCode() {
        List<AiPlans.Segment> parts = AiPlans.segments("Here is the plan:\n```xml\n" + PLAN + "\n```\nRun it with -n.");
        assertEquals(3, parts.size());
        assertFalse(parts.get(0).code());
        assertTrue(parts.get(1).isPlan());
        assertTrue(parts.get(1).complete());
        assertEquals("xml", parts.get(1).language());
        assertEquals("Run it with -n.", parts.get(2).text());
    }

    @Test
    void streamingBlockIsIncomplete() {
        List<AiPlans.Segment> parts = AiPlans.segments("Plan:\n```xml\n<jmeterTestPlan version=\"1.2\">\n  <hashTree>");
        assertEquals(2, parts.size());
        assertTrue(parts.get(1).code());
        assertFalse(parts.get(1).complete());
        assertNull(AiPlans.extractPlan("Plan:\n```xml\n<jmeterTestPlan version=\"1.2\">\n  <hashTree>"));
    }

    @Test
    void extractsLastCompletePlanWithDeclaration() {
        String reply = "```xml\n<jmeterTestPlan>old</jmeterTestPlan>\n```\nBetter:\n```xml\n" + PLAN + "\n```";
        String plan = AiPlans.extractPlan(reply);
        assertTrue(plan.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<jmeterTestPlan version=\"1.2\">"));
        assertTrue(plan.contains("testname=\"Shop\""));
    }

    @Test
    void extractsPlanWithoutFence() {
        assertTrue(AiPlans.extractPlan("Sure. " + PLAN + " Done.").endsWith("</jmeterTestPlan>"));
    }

    @Test
    void ignoresOtherCode() {
        List<AiPlans.Segment> parts = AiPlans.segments("Run:\n```bash\njmeter -n -t plan.jmx\n```");
        assertEquals(2, parts.size());
        assertFalse(parts.get(1).isPlan());
        assertNull(AiPlans.extractPlan("Run:\n```bash\njmeter -n -t plan.jmx\n```"));
    }

    @Test
    void listsElementNames() {
        assertEquals(List.of("Shop", "Users"), AiPlans.elementNames(PLAN));
    }

    @Test
    void shortensLoadErrors() {
        assertEquals("cannot read the element or class NoSuchSampler", AiPlans.shortReason(
                "Problem loading XML from:'C:\\Temp\\ai-plan-1.jmx'. \nCause:\nNoSuchSampler\n\n"
                + " Detail:com.thoughtworks.xstream...\n---- Debugging information ----"));
        assertEquals("Content is not allowed in prolog.", AiPlans.shortReason("Content is not allowed in prolog."));
        assertEquals("the file is not a valid test plan", AiPlans.shortReason(null));
    }
}
