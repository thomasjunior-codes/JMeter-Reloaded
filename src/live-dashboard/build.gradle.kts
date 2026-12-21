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

plugins {
    id("build-logic.build-params")
    id("build-logic.jvm-published-library")
}

// OpenJFX publishes one jar per platform, and its POMs pick the platform with Maven profiles that Gradle
// does not evaluate. So every module is listed with an explicit classifier and without transitive dependencies.
val javafxModules = listOf("base", "graphics", "controls", "media", "swing", "web")
val javafxPlatforms = buildParameters.javafxPlatforms.split(",").map { it.trim() }.filter { it.isNotEmpty() }

dependencies {
    api(projects.src.core)

    implementation("com.fasterxml.jackson.core:jackson-core")
    for (module in javafxModules) {
        for (platform in javafxPlatforms) {
            implementation(group = "org.openjfx", name = "javafx-$module", classifier = platform) {
                isTransitive = false
            }
        }
    }

    testImplementation(testFixtures(projects.src.core))
}
