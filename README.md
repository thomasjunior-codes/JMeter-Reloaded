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

> **JMeter Reloaded** is a fork of Apache JMeter with a modern interface, a new HTML dashboard and built-in extras,
> made by **SUDUMANN**. It is not an official Apache Software Foundation release. Test plans (`.jmx`), properties, plugins and the
> command line work as in Apache JMeter 6.0, and the fork follows upstream closely.

<p align="center">
  <img src=".github/screenshots/live-dashboard-dark.png" alt="JMeter Reloaded running a test, with the Live Dashboard open">
  <br><sub>A test running in the Soft Dark theme: the explorer with method badges on the left, the Live Dashboard on the right.</sub>
</p>

### What's new

#### Soft UI themes

- Six themes built on [FlatLaf](https://www.formdev.com/flatlaf/): **Soft Dark** (the default), Soft Light,
  Full Dark, Warm Brown, Dark Teal and Soft High Contrast. They have raised buttons and cards, and flat, rounded fields with an accent ring on the one in use.
- Accent colors: teal (the default), blue, violet or orange.
- Pick a theme and accent in **Options > Look and Feel**.
- Themed dialogs and title bars, Tabler icons, and a new logo and splash screen.
- The splash screen, the About dialog, the HTML report and the Live Dashboard carry a small "made by SUDUMANN" line.

<table>
  <tr>
    <td width="50%" align="center"><img src=".github/screenshots/main-dark.png" alt="Soft Dark theme"><br><sub>Soft Dark (the default)</sub></td>
    <td width="50%" align="center"><img src=".github/screenshots/main-light.png" alt="Soft Light theme"><br><sub>Soft Light</sub></td>
  </tr>
</table>

#### Modern main window

- A title bar with the menus, a search box and Run / Stop buttons.
- A vertical tool rail with the common actions: new, open, save, run, stop, **pause**, clear and more.
- A command palette that searches elements and actions: `Ctrl+K` (`Cmd+K` on macOS) or `Ctrl+Shift+P`.
- Editor tabs with a breadcrumb. Double-click an element in the explorer to keep its tab open.
- A run panel with live throughput and response time charts, docked beside the editor or under it.
- A status bar.
- Larger menus, with icons for actions and element types.
- Set `jmeter.gui.shell=classic` to get the JMeter 5 layout back.

<table>
  <tr>
    <td width="50%" align="center"><img src=".github/screenshots/command-palette.png" alt="Command palette"><br><sub>The command palette: <code>Ctrl+K</code> finds elements and actions</sub></td>
    <td width="50%" align="center"><img src=".github/screenshots/run-summary.png" alt="Run summary panel"><br><sub>The run panel: live throughput and response times while a test runs</sub></td>
  </tr>
</table>

#### Explorer in VS Code style

- Compact rows, the same indent at every level, and indent guides.
- Elements unfold and fold smoothly. Start JMeter with `-Dflatlaf.animation=false` to turn this off.
- Element icons, and HTTP method badges (`GET`, `POST`, …) for requests.
- A filter box that suggests matching elements as you type.
- Hover buttons on each row:
  - **Run** and **Stop** for the test plan and thread groups;
  - **Enable/Disable**;
  - **⋯**, which opens the element's menu.
- Mouse and keyboard:
  - Rename with `F2` or a second click.
  - A middle click, or **Open in new tab**, opens an element in a tab of its own.
  - A right click shows the element's menu without opening it.
  - **Edit comment...** edits an element's comment.
  - **Duplicate** on the test plan saves a copy of the plan.

<p align="center">
  <img src=".github/screenshots/explorer-menu.png" alt="Explorer right-click menu">
  <br><sub>Right-click shows the element menu, with icons and shortcuts, without opening the element.</sub>
</p>

#### Cleaner editors

- The Name and Comments fields move out of the editors: rename in the explorer, comment from the menu.
- Test bean properties sit two per line.
- Groups of three or more radio buttons become drop-downs.
- Tables of parameters, variables, headers and the like are edited on the rows themselves:
  - Point at a row for its buttons: copy, add a row below, delete.
  - Drag a row by the handle at its left to move it.
  - Drag over rows, or use `Shift` / `Ctrl` + click, to select several. A floating bar then offers copy, duplicate,
    enable or disable (HTTP parameters), move up, move down and delete.
  - Keys: `Ctrl+C`, `Ctrl+X`, `Ctrl+V`, `Delete`, `Alt+Up` and `Alt+Down`.
- The HTTP method is a drop-down. **Custom...** at its end takes any other method, or a variable such as `${method}`.
- Forms narrow their fields to fit the window instead of running off its right edge.
- Response Assertion keeps its patterns list under the matching rules.

<p align="center">
  <img src=".github/screenshots/table-rows.png" alt="Selected table rows with the floating action bar">
  <br><sub>Several parameters selected: the floating bar copies, duplicates, disables, moves or deletes them together.</sub>
</p>

#### Pause and resume

The **Pause** button holds a running GUI test: threads wait before their next sample until you resume. Stop and
Shutdown still end a paused test.

#### New HTML dashboard

- Drawn with Apache ECharts, which is bundled, so the dashboard works offline.
- Overview tiles, sortable statistics and Apdex tables, and light and dark themes.
- A transaction filter that applies to every chart.
- On every chart: zoom, synchronized crosshairs, a table view and PNG download. Print to PDF.
- Generate it as before with `jmeter -g results.jtl -o report/`. The `jmeter.reportgenerator.*` properties and
  custom graphs keep working.
- Set `jmeter.reportgenerator.exporter.html.property.template_dir=report-template` to get the JMeter 5 dashboard.

<table>
  <tr>
    <td width="50%" align="center"><img src=".github/screenshots/report-overview-light.png" alt="HTML report overview, light"><br><sub>Overview, light theme</sub></td>
    <td width="50%" align="center"><img src=".github/screenshots/report-overview-dark.png" alt="HTML report overview, dark"><br><sub>Overview, dark theme</sub></td>
  </tr>
  <tr>
    <td width="50%" align="center"><img src=".github/screenshots/report-response-times.png" alt="Response time charts"><br><sub>Response time percentiles and distribution per transaction</sub></td>
    <td width="50%" align="center"><img src=".github/screenshots/report-errors.png" alt="Errors page"><br><sub>Errors by type, by response code and by sampler</sub></td>
  </tr>
</table>

#### Live Dashboard

- A new **Live Dashboard** listener shows the HTML dashboard inside JMeter while a test runs, updated every second.
- It opens in its own tab when the test starts.
- It follows the colors of the current theme.
- It uses a bundled OpenJFX web view. Build with `-PjavafxPlatforms=win` (or `linux`, `mac`, `mac-aarch64`) to ship
  fewer platforms.

<p align="center">
  <img src=".github/screenshots/live-dashboard-light.png" alt="Live Dashboard in the Soft Light theme">
  <br><sub>The Live Dashboard follows the theme: here in Soft Light, 45 seconds into a test.</sub>
</p>

#### AI assistant

Open it from the ✨ button at the bottom of the tool rail. Describe the test you need, and the assistant writes a
complete test plan. JMeter checks that the plan loads, then you can:

- **Apply to this plan**: replaces the open plan but keeps its file, so **Save** writes there. **Undo** brings back
  the previous plan.
- **Open as new plan**.
- **Add to the open plan**.

If a plan doesn't load, **Ask the assistant to fix it** sends JMeter's error back to the assistant.

Supported providers:

| Provider | API key |
|---|---|
| Claude (Anthropic) | `ANTHROPIC_API_KEY` |
| OpenAI | `OPENAI_API_KEY` |
| Google Gemini | `GEMINI_API_KEY` |
| OpenRouter | `OPENROUTER_API_KEY` |
| Groq | `GROQ_API_KEY` |
| Mistral | `MISTRAL_API_KEY` |
| DeepSeek | `DEEPSEEK_API_KEY` |
| Ollama (runs on your computer) | none |
| Any OpenAI-compatible server | none, or set in the settings |

Notes:

- Set the key as an environment variable, or type it in the assistant's settings, which can remember it on this
  computer.
- The open plan is sent with your messages only while **Share the open plan** is ticked.
- Subscription logins (claude.ai, ChatGPT) can't be used by other applications, so the assistant needs an API key
  or a local model.

<p align="center">
  <img src=".github/screenshots/ai-assistant.png" alt="AI assistant panel">
  <br><sub>The AI assistant docked beside the editor, with example requests to start from.</sub>
</p>

#### Bundled plugins

These plugins ship in `lib/ext`, ready to use:

- From jmeter-plugins.org and BlazeMeter:
  - Custom Thread Groups (Concurrency, Arrivals, Free-Form Arrivals, Ultimate and Stepping Thread Group);
  - Throughput Shaping Timer;
  - PerfMon Metrics Collector;
  - Dummy Sampler;
  - 3 Basic Graphs;
  - JSON/YAML plugins;
  - Flexible File Writer;
  - the Step-by-Step Debugger.
- Other plugins can still be added by putting their jars in `lib/ext`.

### Settings

Put these in `bin/user.properties`:

| Property | Values | Default |
|---|---|---|
| `jmeter.laf` | `org.apache.jmeter.gui.laf.soft.SoftDarkLaf`, `SoftLightLaf`, `SoftFullDarkLaf`, `SoftWarmBrownLaf`, `SoftDarkTealLaf`, `SoftHighContrastLaf` (all in `org.apache.jmeter.gui.laf.soft`) | Soft Dark |
| `jmeter.laf.accent` | `teal`, `blue`, `violet`, `orange` | `teal` |
| `jmeter.laf.classic_themes` | `true` also lists the classic Darklaf and Swing themes | `false` |
| `jmeter.gui.shell` | `modern`, `classic` | `modern` |
| `jmeter.reportgenerator.exporter.html.property.template_dir` | `report-template-modern`, `report-template` | `report-template-modern` |

### Quick start

```sh
./gradlew createDist      # build JMeter into bin/ and lib/
bin/jmeter                # Windows: bin\jmeter.bat
```

> Close JMeter before running `createDist`. Rebuilding replaces the jars under a running JMeter, which then fails
> with errors such as "Cannot find class".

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
