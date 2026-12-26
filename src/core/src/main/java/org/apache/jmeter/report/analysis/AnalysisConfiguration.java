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

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

import org.apache.jmeter.report.config.ConfigurationException;

/** Settings of the limits, the baseline and the type of test. All are optional. */
public final class AnalysisConfiguration {
    /** Pass/fail limits, separated by semicolons. */
    public static final String LIMITS = "jmeter.reportgenerator.sla"; // $NON-NLS-1$
    /** Exit code of JMeter when a limit is missed. */
    public static final String EXIT_CODE = "jmeter.reportgenerator.sla_exit_code"; // $NON-NLS-1$
    static final String BASELINE = "jmeter.reportgenerator.baseline"; // $NON-NLS-1$
    static final String TOLERANCE = "jmeter.reportgenerator.baseline_tolerance"; // $NON-NLS-1$
    static final String TEST_TYPE = "jmeter.reportgenerator.test_type"; // $NON-NLS-1$

    private final List<Double> percentiles = RunData.configuredPercentiles();
    private final List<Limit> limits;
    private final int exitCode;
    private final File baseline;
    private final double tolerance;
    private final TestType testType;

    /**
     * Reads the settings.
     *
     * @param properties properties of the report generator, merged with those of JMeter
     * @throws ConfigurationException when a setting is not understood
     */
    public AnalysisConfiguration(Properties properties) throws ConfigurationException {
        limits = Limit.parse(get(properties, LIMITS, ""), percentiles); // $NON-NLS-1$
        exitCode = (int) number(properties, EXIT_CODE, 2);
        String path = get(properties, BASELINE, ""); // $NON-NLS-1$
        baseline = path.isEmpty() ? null : new File(path);
        tolerance = number(properties, TOLERANCE, 10);
        String type = get(properties, TEST_TYPE, ""); // $NON-NLS-1$
        try {
            testType = type.isEmpty() ? null : TestType.valueOf(type.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ConfigurationException("Invalid value \"" + type + "\" of " + TEST_TYPE + ", use one of "
                    + Arrays.toString(TestType.values()).toLowerCase(Locale.ROOT), e);
        }
    }

    private static String get(Properties properties, String key, String defaultValue) {
        return properties.getProperty(key, defaultValue).trim();
    }

    private static double number(Properties properties, String key, double defaultValue) throws ConfigurationException {
        String text = get(properties, key, ""); // $NON-NLS-1$
        try {
            return text.isEmpty() ? defaultValue : Double.parseDouble(text);
        } catch (NumberFormatException e) {
            throw new ConfigurationException("Invalid number \"" + text + "\" of " + key, e); // $NON-NLS-1$ // $NON-NLS-2$
        }
    }

    List<Double> percentiles() {
        return percentiles;
    }

    List<Limit> limits() {
        return limits;
    }

    int exitCode() {
        return exitCode;
    }

    File baseline() {
        return baseline;
    }

    double tolerance() {
        return tolerance;
    }

    TestType testType() {
        return testType;
    }
}
