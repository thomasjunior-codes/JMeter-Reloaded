<h1 align="center"><img src="https://jmeter.apache.org/images/logo.svg" alt="Apache JMeter logo" /></h1>

An Open Source Java application designed to measure performance and load test applications.

By The Apache Software Foundation

[![CI](https://github.com/apache/jmeter/actions/workflows/main.yml/badge.svg?branch=master)](https://github.com/apache/jmeter/actions/workflows/main.yml)
[![codecov](https://codecov.io/gh/apache/jmeter/branch/master/graph/badge.svg)](https://codecov.io/gh/apache/jmeter)
[![License](https://img.shields.io/:license-apache-brightgreen.svg)](https://www.apache.org/licenses/LICENSE-2.0.html)
[![Stack Overflow](https://img.shields.io/:stack%20overflow-jmeter-brightgreen.svg)](https://stackoverflow.com/questions/tagged/jmeter)
[![Maven Central](https://img.shields.io/maven-central/v/org.apache.jmeter/ApacheJMeter.svg?label=Maven%20Central)](https://search.maven.org/artifact/org.apache.jmeter/ApacheJMeter)
[![Javadocs](https://www.javadoc.io/badge/org.apache.jmeter/ApacheJMeter_core.svg)](https://www.javadoc.io/doc/org.apache.jmeter/ApacheJMeter_core)
[![X](https://img.shields.io/badge/X-Follow%20%40ApacheJMeter-000000?logo=x)](https://x.com/ApacheJMeter)

## JMeter Reloaded

<p align="center"><img src=".github/screenshots/logo.png" alt="JMeter Reloaded, made by SUDUMANN" width="520"></p>

> **JMeter Reloaded** is a fork of Apache JMeter with a modern interface, a new HTML report and built-in extras,
> made by **SUDUMANN**. It is not an official Apache Software Foundation release. Test plans (`.jmx`), properties, plugins and the
> command line work as in Apache JMeter 6.0.

<p align="center">
  <img src=".github/screenshots/live-dashboard-dark.png" alt="JMeter Reloaded running a test, with the Live Dashboard open">
  <br><sub>A running test, with the explorer on the left and the Live Dashboard on the right</sub>
</p>

### Quick start

```sh
./gradlew createDist      # build; close JMeter first
bin/jmeter                # Windows: bin\jmeter.bat
```

### Themes

Six Soft UI themes and four accent colors (teal, blue, violet, orange), in **Options > Look and Feel**.

<table>
  <tr>
    <td width="33%" align="center"><img src=".github/screenshots/main-dark.png" alt="Soft Dark theme"><br><sub>Soft Dark (the default)</sub></td>
    <td width="33%" align="center"><img src=".github/screenshots/main-light.png" alt="Soft Light theme"><br><sub>Soft Light</sub></td>
    <td width="33%" align="center"><img src=".github/screenshots/theme-full-dark.png" alt="Full Dark theme"><br><sub>Full Dark, blue accent</sub></td>
  </tr>
  <tr>
    <td width="33%" align="center"><img src=".github/screenshots/theme-warm-brown.png" alt="Warm Brown theme"><br><sub>Warm Brown, orange accent</sub></td>
    <td width="33%" align="center"><img src=".github/screenshots/theme-dark-teal.png" alt="Dark Teal theme"><br><sub>Dark Teal</sub></td>
    <td width="33%" align="center"><img src=".github/screenshots/theme-high-contrast.png" alt="Soft High Contrast theme"><br><sub>Soft High Contrast</sub></td>
  </tr>
</table>

### Main window and explorer

- **Command palette** (`Ctrl+K`), a tool rail, and a run panel with live charts.
- **Editor tabs**: drag to reorder; right-click to close the others, or those to the left or right.
- **Explorer** in VS Code style: method badges, filter suggestions, run and enable buttons on each row, rename with `F2`,
  and smooth folding.
- **Pause and resume** a running test.

<table>
  <tr>
    <td width="50%" align="center"><img src=".github/screenshots/command-palette.png" alt="Command palette"><br><sub>Command palette</sub></td>
    <td width="50%" align="center"><img src=".github/screenshots/run-summary.png" alt="Run panel"><br><sub>Run panel with live throughput and response times</sub></td>
  </tr>
  <tr>
    <td width="50%" align="center"><img src=".github/screenshots/explorer-filter.png" alt="Filter suggestions in the explorer"><br><sub>Filter suggestions</sub></td>
    <td width="50%" align="center"><img src=".github/screenshots/explorer-menu.png" alt="Explorer right-click menu"><br><sub>Right-click menu</sub></td>
  </tr>
</table>

### Editors

- **Tables** are edited on the rows: copy, add, delete, drag to move, or select several and use the floating bar.
- **HTTP method** is a drop-down, with **Custom...** for any other method.
- Forms fit the window, and long groups of radio buttons are drop-downs.

<table>
  <tr>
    <td width="50%" align="center"><img src=".github/screenshots/table-rows.png" alt="Selected table rows with the floating bar"><br><sub>Several rows selected</sub></td>
    <td width="50%" align="center"><img src=".github/screenshots/http-method.png" alt="HTTP method drop-down"><br><sub>HTTP method drop-down</sub></td>
  </tr>
</table>

### HTML report

Interactive charts with zoom, a transaction filter, table view, PNG download, and light and dark themes. It works offline.
Generate it as before:

```sh
jmeter -g results.csv -o report
```

<table>
  <tr>
    <td width="50%" align="center"><img src=".github/screenshots/report-overview-light.png" alt="Report overview, light"><br><sub>Overview, light</sub></td>
    <td width="50%" align="center"><img src=".github/screenshots/report-overview-dark.png" alt="Report overview, dark"><br><sub>Overview, dark</sub></td>
  </tr>
  <tr>
    <td width="50%" align="center"><img src=".github/screenshots/report-response-times.png" alt="Response time charts"><br><sub>Response times</sub></td>
    <td width="50%" align="center"><img src=".github/screenshots/report-errors.png" alt="Errors page"><br><sub>Errors</sub></td>
  </tr>
</table>

### Limits, comparison and test types

The report can also judge a run. Each part is off until you set it:

- **Limits**: pass or fail for the whole run or one request. A missed limit ends JMeter with exit code 2, so a CI build
  can stop.
- **Comparison**: what got faster or slower since an earlier run.
- **Test types**: findings for a `load`, `stress`, `spike`, `soak` or `breakpoint` test.

```sh
jmeter -n -t plan.jmx -l results.csv -e -o report \
  -Jjmeter.reportgenerator.sla="p95<800;errors<=1;Login:avg<300" \
  -Jjmeter.reportgenerator.baseline=old-report \
  -Jjmeter.reportgenerator.test_type=load
```

<table>
  <tr>
    <td width="50%" align="center"><img src=".github/screenshots/report-limits.png" alt="Limits in the report"><br><sub>Limits kept and missed</sub></td>
    <td width="50%" align="center"><img src=".github/screenshots/report-comparison.png" alt="Comparison with an earlier run"><br><sub>Compared with an earlier run</sub></td>
  </tr>
  <tr>
    <td width="50%" align="center"><img src=".github/screenshots/report-breakpoint.png" alt="Breakpoint test page"><br><sub>Breakpoint: where the system stops keeping up</sub></td>
    <td width="50%" align="center"><img src=".github/screenshots/report-spike.png" alt="Spike test page"><br><sub>Spike: what it did, and the recovery</sub></td>
  </tr>
  <tr>
    <td width="50%" align="center"><img src=".github/screenshots/report-soak.png" alt="Soak test page"><br><sub>Soak: slower over time</sub></td>
    <td width="50%" align="center"><img src=".github/screenshots/report-heat-map.png" alt="Response time heat map"><br><sub>Response time heat map</sub></td>
  </tr>
</table>

<sub>These six pictures show simulated results.</sub>

### Live Dashboard

Add the **Live Dashboard** listener to see the report inside JMeter while the test runs, in the colors of your theme.

<p align="center">
  <img src=".github/screenshots/live-dashboard-light.png" alt="Live Dashboard in the Soft Light theme">
</p>

### AI assistant

Describe the test you need, and the assistant writes the plan. Apply it to the open plan, add it, or open it as a new one.

Works with Claude, OpenAI, Gemini, OpenRouter, Groq, Mistral, DeepSeek, any OpenAI-compatible server, and Ollama on your own
computer. All but Ollama usually need an API key. Your open plan is sent only while **Share the open plan** is ticked.

<p align="center">
  <img src=".github/screenshots/ai-assistant.png" alt="AI assistant beside the editor">
</p>

### Bundled plugins

Ready to use: Custom Thread Groups, Throughput Shaping Timer, PerfMon, Dummy Sampler, 3 Basic Graphs, JSON/YAML,
Flexible File Writer and the Step-by-Step Debugger. Add others in `lib/ext`.

<p align="center">
  <img src=".github/screenshots/plugin-thread-group.png" alt="Ultimate Thread Group in the Soft Dark theme">
  <br><sub>The Ultimate Thread Group</sub>
</p>

### Settings

Put these in `bin/user.properties`, or pass them with `-J`.

<details>
<summary>All settings</summary>

| Property | Values | Default |
|---|---|---|
| `jmeter.laf` | `SoftDarkLaf`, `SoftLightLaf`, `SoftFullDarkLaf`, `SoftWarmBrownLaf`, `SoftDarkTealLaf`, `SoftHighContrastLaf`, each after `org.apache.jmeter.gui.laf.soft.` | Soft Dark |
| `jmeter.laf.accent` | `teal`, `blue`, `violet`, `orange` | `teal` |
| `jmeter.laf.classic_themes` | `true` also lists the classic themes | `false` |
| `jmeter.gui.shell` | `modern`, or `classic` for the JMeter 5 layout | `modern` |
| `jmeter.reportgenerator.exporter.html.property.template_dir` | `report-template-modern`, or `report-template` for the JMeter 5 report | `report-template-modern` |
| `jmeter.reportgenerator.sla` | limits, such as `p95<800;errors<=1;Login:avg<300` | none |
| `jmeter.reportgenerator.sla_exit_code` | exit code for a missed limit; `0` only shows it | `2` |
| `jmeter.reportgenerator.baseline` | report folder or results file of an earlier run | none |
| `jmeter.reportgenerator.baseline_tolerance` | changes up to this percentage count as the same | `10` |
| `jmeter.reportgenerator.test_type` | `load`, `stress`, `spike`, `soak`, `breakpoint` | none |

Limits can use `avg`, `median`, `min`, `max`, `p90`, `p95`, `p99` (milliseconds), `errors` (percent), `throughput`
(per second), `apdex` and `samples`.

</details>

## What Is It?

Apache JMeter can measure performance and load test static and dynamic web applications.

It can be used to simulate a heavy load on a server, group of servers,
network or object to test its strength or to analyze overall performance under different load types.

![JMeter screen](https://raw.githubusercontent.com/apache/jmeter/master/xdocs/images/screenshots/jmeter_screen.png)

## Features

Complete portability and 100% Java.

Multi-threading allows concurrent sampling by many threads and
simultaneous sampling of different functions by separate thread groups.

### Protocols

Ability to load and performance test many applications/server/protocol types:

- Web - HTTP, HTTPS (HTTP/1.1, HTTP/2) (Java, NodeJS, PHP, ASP.NET, ...)
- SOAP / REST Webservices
- FTP
- Database via JDBC
- LDAP
- Message-oriented Middleware (MOM) via JMS
- Mail - SMTP(S), POP3(S) and IMAP(S)
- Native commands or shell scripts
- TCP
- Java Objects

### IDE

Fully featured Test IDE that allows fast Test Plan **recording**
 (from Browsers or native applications), **building** and **debugging**.

### Command Line

[Command-line mode (Non GUI / headless mode)](https://jmeter.apache.org/usermanual/get-started.html#non_gui)
to load test from any Java compatible OS (Linux, Windows, macOS, ...)

### Reporting

A complete and ready to present [dynamic HTML report](https://jmeter.apache.org/usermanual/generating-dashboard.html)

![Dashboard screenshot](https://raw.githubusercontent.com/apache/jmeter/master/xdocs/images/screenshots/dashboard/response_time_percentiles_over_time.png)

[Live reporting](https://jmeter.apache.org/usermanual/realtime-results.html)
into 3rd party databases like InfluxDB or Graphite

![Live report](https://raw.githubusercontent.com/apache/jmeter/master/xdocs/images/screenshots/grafana_dashboard.png)

### Correlation

Easy correlation through ability to extract data from most popular response formats,
[HTML](https://jmeter.apache.org/usermanual/component_reference.html#CSS_Selector_Extractor),
[JSON](https://jmeter.apache.org/usermanual/component_reference.html#JSON_Extractor),
[XML](https://jmeter.apache.org/usermanual/component_reference.html#XPath_Extractor) or
[any textual format](https://jmeter.apache.org/usermanual/component_reference.html#Regular_Expression_Extractor)

### Highly Extensible Core

- Pluggable Samplers allow unlimited testing capabilities.
- **Scriptable Samplers** (JSR223-compatible languages like Groovy).
- Several load statistics can be chosen with **pluggable timers**.
- Data analysis and **visualization plugins** allow great extensibility and personalization.
- Functions can be used to provide dynamic input to a test or provide data manipulation.
- Easy Continuous Integration via 3rd party Open Source libraries for Maven, Gradle and Jenkins.

## The Latest Version

Details of the latest version can be found on the
[JMeter Apache Project web site](https://jmeter.apache.org/)

## Requirements

The following requirements exist for running Apache JMeter:

- Java Interpreter:

  Java 17 or later is required for Apache JMeter 6.0 to execute
  (Java 21 or later is recommended). A JDK with `keytool` utility is better suited
  for Recording HTTPS websites.

- Optional jars:

  Some jars are not included with JMeter.
  If required, these should be downloaded and placed in the lib directory
  - JDBC - available from the database supplier
  - JMS - available from the JMS provider
  - [Bouncy Castle](https://www.bouncycastle.org/) -
  only needed for SMIME Assertion

- Java Compiler (*OPTIONAL*):

  A Java compiler is not needed since the distribution includes a
  precompiled Java binary archive.
  > **Note** that a compiler is required to build plugins for Apache JMeter.

## Installation Instructions

> **Note** that spaces in directory names can cause problems.

- Release builds

  Unpack the binary archive into a suitable directory structure.

## Running JMeter

1. Change to the `bin` directory
2. Run the `jmeter` (Un\*x) or `jmeter.bat` (Windows) file.

### Windows

For Windows, there are also some other scripts which you can drag-and-drop
a JMX file onto:

- `jmeter-n.cmd` - runs the file as a non-GUI test
- `jmeter-n-r.cmd` - runs the file as a non-GUI remote (client-server) test
- `jmeter-t.cmd` - loads the file ready to run it as a GUI test

## Documentation

The documentation available as of the date of this release is
also included, in HTML format, in the [docs](docs) directory,
and it may be browsed starting from the file called [index.html](docs/index.html).

## Reporting a bug/enhancement

See [Issue Tracking](https://jmeter.apache.org/issues.html).

## Build instructions

### Release builds

Unpack the source archive into a suitable directory structure.
Most of the 3rd party library files can be extracted from the binary archive
by unpacking it into the same directory structure.

Any optional jars (see above) should be placed in `lib/opt` and/or `lib`.

Jars in `lib/opt` will be used for building JMeter and running the unit tests,
but won't be used at run-time.

_This is useful for testing what happens if the optional jars are not
downloaded by other JMeter users._

If you are behind a proxy, you can set a few build properties in
`~/.gradle/gradle.properties` for Gradle to use the proxy:

```properties
systemProp.http.proxyHost=proxy.example.invalid
systemProp.http.proxyPort=8080
systemProp.http.proxyUser=your_user_name
systemProp.http.proxyPassword=your_password
systemProp.https.proxyHost=proxy.example.invalid
systemProp.https.proxyPort=8080
systemProp.https.proxyUser=your_user_name
systemProp.https.proxyPassword=your_password
```

### Test builds

JMeter is built using Gradle, and it uses [Gradle's Toolchains for JVM projects](https://docs.gradle.org/current/userguide/toolchains.html)
for provisioning JDKs. It means the code would search for the needed JDKs locally, or download them
if they are not found.

By default, the code uses JDK 21 for build purposes, and sets the target release to 17,
so the resulting artifacts are compatible with Java 17.

The following command builds and tests JMeter:

```sh
./gradlew build
```

If you want to use a custom JDK for building you can set `-PjdkBuildVersion=17`,
and you can select `-PjdkTestVersion=25` if you want to use a different JDK for testing.

You can list the available build parameters by executing

```sh
./gradlew parameters
```

If the system does not have a GUI display then:

```sh
./gradlew build -Djava.awt.headless=true
```

The output artifacts (jars, reports) are placed in the `build` folder.
For instance, binary artifacts can be found under `src/dist/build/distributions`.

The following command would compile the application and enable you to run `jmeter`
from the `bin` directory.

> **Note** that it completely refreshes `lib/` contents,
so it would remove custom plugins should you have them installed to `lib/`. However, it would keep `lib/ext/` plugins intact.

```sh
./gradlew createDist
```

Alternatively, you could get Gradle to start the GUI:

```sh
./gradlew runGui
```

## Developer Information

Building and contributing is explained in detail at
[building JMeter](https://jmeter.apache.org/building.html)
and [CONTRIBUTING.md](CONTRIBUTING.md). More information on the tasks available for
building JMeter with Gradle is available in [gradle.md](gradle.md).

The code can be obtained from:

- https://github.com/apache/jmeter
- https://gitbox.apache.org/repos/asf/jmeter.git

## Licensing and Legal Information

For legal and licensing information, please see the following files:

- [LICENSE](LICENSE)
- [NOTICE](NOTICE)

## Cryptographic Software Notice

This distribution may include software that has been designed for use
with cryptographic software. The country in which you currently reside
may have restrictions on the import, possession, use, and/or re-export
to another country, of encryption software. BEFORE using any encryption
software, please check your country's laws, regulations and policies
concerning the import, possession, or use, and re-export of encryption
software, to see if this is permitted. See <https://www.wassenaar.org/>
for more information.

The U.S. Government Department of Commerce, Bureau of Industry and
Security (BIS), has classified this software as Export Commodity
Control Number (ECCN) 5D002.C.1, which includes information security
software using or performing cryptographic functions with asymmetric
algorithms. The form and manner of this Apache Software Foundation
distribution makes it eligible for export under the License Exception
ENC Technology Software Unrestricted (TSU) exception (see the BIS
Export Administration Regulations, Section 740.13) for both object
code and source code.

The following provides more details on the included software that
may be subject to export controls on cryptographic software:

Apache JMeter interfaces with the
Java Secure Socket Extension (JSSE) API to provide

- HTTPS support

Apache JMeter interfaces (via Apache HttpClient4) with the
Java Cryptography Extension (JCE) API to provide

- NTLM authentication

Apache JMeter does not include any implementation of JSSE or JCE.

## Thanks

**Thank you for using Apache JMeter.**

### Third party notices

* Notice for mxparser:

  >  This product includes software developed by the Indiana
  >  University Extreme! Lab.  For further information please visit
  >  http://www.extreme.indiana.edu/
