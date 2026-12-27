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

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.jmeter.gui.GuiPackage;
import org.apache.jmeter.gui.JMeterGUIComponent;
import org.apache.jmeter.gui.tree.JMeterTreeNode;
import org.apache.jmeter.save.SaveService;
import org.apache.jmeter.testbeans.gui.TestBeanGUI;
import org.apache.jmeter.testelement.TestElement;
import org.apache.jmeter.testelement.property.CollectionProperty;
import org.apache.jmeter.testelement.property.JMeterProperty;
import org.apache.jmeter.testelement.property.PropertyIterator;
import org.apache.jmeter.testelement.property.TestElementProperty;
import org.apache.jorphan.collections.HashTree;

/** What the assistant knows about test plans: its instructions, and how plans travel between the chat and JMeter. */
final class AiPlans {
    private static final Pattern FENCE = Pattern.compile("```([A-Za-z0-9_+-]*)[^\\n]*\\n(.*?)(?:```|\\z)", Pattern.DOTALL); // $NON-NLS-1$
    private static final Pattern TESTNAME = Pattern.compile("<(?!elementProp\\b)[A-Za-z][\\w.]*\\s[^>]*?testname=\"([^\"]*)\""); // $NON-NLS-1$

    static final String SYSTEM_PROMPT = String.join("\n", // $NON-NLS-1$
            "You are the test design assistant inside JMeter Reloaded, a modern build of Apache JMeter 6 made by SUDUMANN.", // $NON-NLS-1$
            "You help the user design, extend and fix JMeter test plans, and answer questions about load and performance testing.", // $NON-NLS-1$
            "", // $NON-NLS-1$
            "When the user asks you to create a test plan or to change the current one, reply with a short explanation of the design,", // $NON-NLS-1$
            "a few lines at most, then the complete plan as JMeter JMX in one ```xml code block. The app loads that block as a test", // $NON-NLS-1$
            "plan, so it must be a whole, well-formed document that JMeter 6 loads:", // $NON-NLS-1$
            "- The root is <jmeterTestPlan version=\"1.2\" properties=\"5.0\" jmeter=\"6.0\"> holding a <hashTree> with the TestPlan", // $NON-NLS-1$
            "  element. Every element is followed by a <hashTree> that holds its children, or an empty <hashTree/> when it has none.", // $NON-NLS-1$
            "- Every element has guiclass, testclass, testname and enabled attributes and uses the property names and types", // $NON-NLS-1$
            "  (stringProp, boolProp, intProp, longProp, elementProp, collectionProp) that JMeter itself writes when it saves a plan.", // $NON-NLS-1$
            "- When you change the current plan, return the whole updated plan and keep the elements the user did not ask to change.", // $NON-NLS-1$
            "", // $NON-NLS-1$
            "Design guidance:", // $NON-NLS-1$
            "- Parameterize hosts, users, ramp-up and durations with ${__P(name,default)} so the plan runs unchanged from the command line.", // $NON-NLS-1$
            "- Keep secrets out of the plan: read credentials from properties or a CSV Data Set Config.", // $NON-NLS-1$
            "- Add assertions for the expected responses, and extractors for values later requests need (tokens, ids).", // $NON-NLS-1$
            "- For load tests use a Summary Report or the Live Dashboard; add View Results Tree only for debugging.", // $NON-NLS-1$
            "- Besides JMeter's own elements, these plugins are installed and can be used when they fit better: Concurrency, Arrivals,", // $NON-NLS-1$
            "  Free-Form Arrivals, Ultimate and Stepping Thread Groups; Throughput Shaping Timer; PerfMon Metrics Collector;", // $NON-NLS-1$
            "  Dummy Sampler; Active Threads Over Time, Response Times Over Time and Transactions per Second graphs;", // $NON-NLS-1$
            "  JSON/YAML Path Extractor and Assertion; Flexible File Writer.", // $NON-NLS-1$
            "", // $NON-NLS-1$
            "If something that shapes the plan is missing, such as the target address or the load profile, ask one short question", // $NON-NLS-1$
            "instead of guessing. Answer questions that need no plan in plain text, without XML."); // $NON-NLS-1$

    private AiPlans() {
    }

    /** A piece of a reply: prose, or a fenced code block that may still be streaming. */
    record Segment(String text, String language, boolean code, boolean complete) {
        boolean isPlan() {
            return code && text.contains("<jmeterTestPlan"); // $NON-NLS-1$
        }
    }

    /** Splits a reply into prose and code blocks; a block whose closing fence has not arrived yet is incomplete. */
    static List<Segment> segments(String reply) {
        List<Segment> parts = new ArrayList<>();
        Matcher m = FENCE.matcher(reply);
        int at = 0;
        while (m.find()) {
            addProse(parts, reply.substring(at, m.start()));
            boolean complete = reply.startsWith("```", m.end() - 3) && m.end() - 3 >= m.start(2); // $NON-NLS-1$
            parts.add(new Segment(m.group(2).stripTrailing(), m.group(1), true, complete));
            at = m.end();
        }
        addProse(parts, reply.substring(at));
        return parts;
    }

    private static void addProse(List<Segment> parts, String text) {
        String trimmed = text.strip();
        if (!trimmed.isEmpty()) {
            parts.add(new Segment(trimmed, "", false, true)); // $NON-NLS-1$
        }
    }

    /** @return the last complete test plan in the reply, or null */
    static String extractPlan(String reply) {
        String plan = null;
        for (Segment s : segments(reply)) {
            if (s.isPlan() && s.complete()) {
                plan = s.text();
            }
        }
        if (plan == null) {
            int start = reply.indexOf("<jmeterTestPlan"); // $NON-NLS-1$
            int end = reply.lastIndexOf("</jmeterTestPlan>"); // $NON-NLS-1$
            if (start >= 0 && end > start) {
                plan = reply.substring(start, end + "</jmeterTestPlan>".length()); // $NON-NLS-1$
            }
        }
        if (plan != null && !plan.startsWith("<?xml")) { // $NON-NLS-1$
            plan = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + plan; // $NON-NLS-1$
        }
        return plan;
    }

    /** @return the names of the plan's elements, without the property holders nested in them, for a summary */
    static List<String> elementNames(String plan) {
        List<String> names = new ArrayList<>();
        Matcher m = TESTNAME.matcher(plan);
        while (m.find()) {
            names.add(m.group(1));
        }
        return names;
    }

    /**
     * Writes the plan to a temporary file and loads it, so it is checked before it replaces anything. Nested parts
     * that a hand-written plan leaves out, and that the editors and the engine rely on, are filled in.
     *
     * @param plan the JMX
     * @return the file holding the plan
     * @throws IOException when the plan does not load, with JMeter's explanation
     */
    static File checkedFile(String plan) throws IOException {
        File file = File.createTempFile("ai-plan-", ".jmx"); // $NON-NLS-1$ // $NON-NLS-2$
        file.deleteOnExit();
        Files.writeString(file.toPath(), plan, StandardCharsets.UTF_8);
        try {
            HashTree tree = SaveService.loadTree(file);
            if (tree == null || tree.isEmpty()) {
                throw new IOException("The plan is empty or is not a JMeter test plan."); // $NON-NLS-1$
            }
            if (complete(tree)) {
                try (OutputStream out = Files.newOutputStream(file.toPath())) {
                    SaveService.saveTree(tree, out);
                }
            }
        } catch (RuntimeException | ReflectiveOperationException e) {
            throw new IOException(e.getMessage(), e);
        }
        return file;
    }

    /** @return true when a nested part was added to any element of the tree */
    private static boolean complete(HashTree tree) throws ReflectiveOperationException {
        boolean changed = false;
        for (Object key : tree.list()) {
            if (key instanceof TestElement element) {
                changed |= addMissingParts(element);
            }
            changed |= complete(tree.getTree(key));
        }
        return changed;
    }

    /**
     * Gives the element the nested elements and lists a new one of its kind has, such as the loop settings of a
     * thread group, without touching anything the plan says.
     */
    private static boolean addMissingParts(TestElement element) throws ReflectiveOperationException {
        String guiClass = element.getPropertyAsString(TestElement.GUI_CLASS);
        if (guiClass.isEmpty() || TestBeanGUI.class.getName().equals(guiClass)) {
            return false;
        }
        // a new editor, not the shared one: that one may be showing an element of the open plan
        JMeterGUIComponent editor = Class.forName(guiClass).asSubclass(JMeterGUIComponent.class)
                .getDeclaredConstructor().newInstance();
        PropertyIterator defaults = editor.createTestElement().propertyIterator();
        boolean changed = false;
        while (defaults.hasNext()) {
            JMeterProperty property = defaults.next();
            boolean part = property instanceof TestElementProperty || property instanceof CollectionProperty;
            if (part && element.getPropertyOrNull(property.getName()) == null) {
                element.setProperty(property.clone());
                changed = true;
            }
        }
        return changed;
    }

    /**
     * Shortens JMeter's load error to what a person needs: the cause, without the temporary file and the XStream
     * debugging details.
     *
     * @param message the error message
     * @return a short reason
     */
    static String shortReason(String message) {
        String text = message == null ? "" : message; // $NON-NLS-1$
        int cut = text.indexOf("Detail:"); // $NON-NLS-1$
        int debug = text.indexOf("---- Debugging"); // $NON-NLS-1$
        if (debug >= 0 && (cut < 0 || debug < cut)) {
            cut = debug;
        }
        if (cut >= 0) {
            text = text.substring(0, cut);
        }
        text = text.replaceFirst("(?s)Problem loading XML from:'[^']*'\\.?", "") // $NON-NLS-1$ // $NON-NLS-2$
                .replaceAll("\\s+", " ").strip(); // $NON-NLS-1$ // $NON-NLS-2$
        if (text.startsWith("Cause: ")) { // $NON-NLS-1$
            text = "cannot read the element or class " + text.substring(7); // $NON-NLS-1$
        }
        if (text.length() > 200) {
            text = text.substring(0, 200) + "..."; // $NON-NLS-1$
        }
        return text.isEmpty() ? "the file is not a valid test plan" : text; // $NON-NLS-1$
    }

    /** @return the open test plan as JMX, read on the event thread, or null when there is none */
    static String currentPlan() {
        GuiPackage gui = GuiPackage.getInstance();
        if (gui == null) {
            return null;
        }
        gui.updateCurrentNode();
        HashTree tree = gui.getTreeModel().getTestPlan();
        convert(tree);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            SaveService.saveTree(tree, out);
        } catch (IOException | RuntimeException e) {
            return null;
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    private static void convert(HashTree tree) {
        for (Object o : new ArrayList<>(tree.list())) {
            JMeterTreeNode item = (JMeterTreeNode) o;
            convert(tree.getTree(item));
            tree.replaceKey(item, item.getTestElement());
        }
    }
}
