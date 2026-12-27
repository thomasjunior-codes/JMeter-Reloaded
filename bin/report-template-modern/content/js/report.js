/*
   Licensed to the Apache Software Foundation (ASF) under one or more
   contributor license agreements.  See the NOTICE file distributed with
   this work for additional information regarding copyright ownership.
   The ASF licenses this file to You under the Apache License, Version 2.0
   (the "License"); you may not use this file except in compliance with
   the License.  You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
*/
/*
   Renders the JMeter dashboard from window.JMETER_REPORT (content/js/report-data.js) with Apache ECharts.
   The live dashboard of JMeter shows the same page and calls JMeterDashboard.update(data) every second.
*/
(function () {
    "use strict";

    var R = window.JMETER_REPORT || {};
    var graphs = R.graphs || {};
    // Titles to show while a graph has no data yet (live dashboard)
    var titles = R.graphTitles || {};
    var live = !!R.live;

    // ---- colors (validated categorical order; dark steps chosen for the dark surface) ----
    var PALETTE = {
        light: ["#257de0", "#f47230", "#00b894", "#f2a600", "#ee7fac", "#008a17", "#6a4ce2", "#ec4647"],
        dark: ["#338ced", "#e76624", "#00a888", "#d28e05", "#e24d8b", "#0aac23", "#9887ef", "#eb6263"]
    };
    // One-hue ramp for ordered series (percentiles), low to high magnitude
    var RAMP = {
        light: ["#84b9f3", "#519ced", "#257de0", "#2370cd", "#1757ac", "#0e3d7e"],
        dark: ["#1757ac", "#2370cd", "#338ced", "#6aabf1", "#9dc8f7", "#cce3fd"]
    };
    var STATUS = { good: "#0aac23", warning: "#fbb315", serious: "#f18a59", critical: "#dc3c3d" };
    var LINE_TYPES = ["solid", "dashed", "dotted"];

    // ---- what each graph shows ----
    var TIME = "time", PERCENT = "percentiles", DIST = "distribution", SYNTH = "synthetic",
        THREADS = "threads", VS = "vsRequest", ERRORS = "errorsByType";
    var GRAPHS = {
        responseTimesOverTime: { kind: TIME, unit: "ms", entity: true, sub: "Average response time per transaction" },
        latenciesOverTime: { kind: TIME, unit: "ms", entity: true, sub: "Time to first byte per transaction" },
        connectTimeOverTime: { kind: TIME, unit: "ms", entity: true, sub: "Time to open the connection per transaction" },
        responseTimePercentilesOverTime: { kind: TIME, unit: "ms", ramp: true, sub: "All successful requests" },
        activeThreadsOverTime: { kind: TIME, unit: "threads", sub: "Virtual users per thread group" },
        bytesThroughputOverTime: { kind: TIME, unit: "bytes", sub: "Network traffic",
            rename: { "Bytes received per second": "Received", "Bytes sent per second": "Sent" } },
        hitsPerSecond: { kind: TIME, unit: "rate", sub: "Requests sent per second", rename: { hitsPerSecond: "Hits" } },
        codesPerSecond: { kind: TIME, unit: "rate", sub: "Responses per second by response code", sortNames: true },
        transactionsPerSecond: { kind: TIME, unit: "rate", entity: true, sub: "Dashed lines are failures" },
        totalTPS: { kind: TIME, unit: "rate", status: true, sub: "All transactions",
            rename: { "Transaction-success": "Successful", "Transaction-failure": "Failed" } },
        responseTimePercentiles: { kind: PERCENT, unit: "ms", entity: true, sub: "Share of requests answered within a time" },
        responseTimeDistribution: { kind: DIST, unit: "count", entity: true, sub: "Number of responses per response time range" },
        syntheticResponseTimeDistribution: { kind: SYNTH, unit: "count", sub: "Responses by Apdex thresholds" },
        timeVsThreads: { kind: THREADS, unit: "ms", entity: true, sub: "Average response time by number of active threads" },
        responseTimeVsRequest: { kind: VS, unit: "ms", status: true, sub: "Median response time by requests per second" },
        latencyVsRequest: { kind: VS, unit: "ms", status: true, sub: "Median latency by requests per second" },
        errorsByType: { kind: ERRORS, unit: "count", title: "Errors by type", sub: "Number of failed samples" },
        responseTimeHeat: { unit: "count", title: "Response time heat map", sub: "Number of responses by time and response time",
            build: buildHeatOption, table: heatTable },
        compareTimes: { unit: "ms", title: "95th percentile", sub: "By time since the start", build: buildCompareOption, xTitle: "Since the start", field: "p95" },
        compareThroughput: { unit: "rate", title: "Throughput", sub: "By time since the start", build: buildCompareOption, xTitle: "Since the start", field: "throughput" },
        compareErrors: { unit: "percent", title: "Errors", sub: "Failed requests by time since the start", build: buildCompareOption, xTitle: "Since the start", field: "errors" },
        compareUsers: { unit: "threads", title: "Users", sub: "By time since the start", build: buildCompareOption, xTitle: "Since the start", field: "users" },
        typeTimes: { unit: "ms", title: "Response time", sub: "All requests", build: buildTypeOption,
            fields: [["median", "Median", 1], ["p95", "95th pct", 3]] },
        typeUsers: { unit: "threads", title: "Users", sub: "All thread groups", build: buildTypeOption, fields: [["users", "Users", 2]] },
        typeThroughput: { unit: "rate", title: "Throughput", sub: "All requests", build: buildTypeOption, fields: [["throughput", "Throughput", 2]] },
        typeErrors: { unit: "percent", title: "Errors", sub: "Failed requests", build: buildTypeOption, fields: [["errors", "Errors", -1]] },
        levelTimes: { unit: "ms", title: "Response time by load", build: buildLevelOption, fields: [["average", "Average", 1], ["p95", "95th pct", 3]] },
        levelThroughput: { unit: "rate", title: "Throughput by load", build: buildLevelOption, fields: [["throughput", "Throughput", 2]] }
    };

    // ---- formatting ----
    var nf0 = new Intl.NumberFormat(undefined, { maximumFractionDigits: 0 });
    var nf1 = new Intl.NumberFormat(undefined, { maximumFractionDigits: 1 });
    var nf2 = new Intl.NumberFormat(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 });
    var nf3 = new Intl.NumberFormat(undefined, { minimumFractionDigits: 3, maximumFractionDigits: 3 });
    var nf2small = new Intl.NumberFormat(undefined, { maximumFractionDigits: 2 });

    function num(v) { return typeof v === "number" && isFinite(v); }
    function fmtInt(v) { return num(v) ? nf0.format(v) : "–"; }
    function fmtMs(v) {
        if (!num(v)) { return "–"; }
        if (v >= 10000) { return nf1.format(v / 1000) + " s"; }
        if (v >= 1000) { return nf2.format(v / 1000) + " s"; }
        return (v < 10 ? nf1.format(v) : nf0.format(v)) + " ms";
    }
    function fmtRate(v) {
        if (!num(v)) { return "–"; }
        return (v < 10 ? nf2.format(v) : v < 100 ? nf1.format(v) : nf0.format(v)) + "/s";
    }
    function fmtBytes(v) {
        if (!num(v)) { return "–"; }
        var units = ["B/s", "KB/s", "MB/s", "GB/s"], i = 0;
        while (Math.abs(v) >= 1024 && i < units.length - 1) { v /= 1024; i++; }
        return (i === 0 ? nf0.format(v) : nf1.format(v)) + " " + units[i];
    }
    function fmtPct(v) { return num(v) ? nf2.format(v) + "%" : "–"; }
    function fmtCompact(v) {
        if (!num(v)) { return "–"; }
        var a = Math.abs(v);
        if (a >= 1e9) { return nf1.format(v / 1e9) + "B"; }
        if (a >= 1e6) { return nf1.format(v / 1e6) + "M"; }
        if (a >= 1e4) { return nf1.format(v / 1e3) + "K"; }
        return nf0.format(v);
    }
    function fmtDuration(seconds) {
        if (!num(seconds) || seconds <= 0) { return "–"; }
        var s = Math.round(seconds), h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60), r = s % 60;
        if (h) { return h + " h " + m + " min"; }
        if (m) { return m + " min " + (r ? r + " s" : ""); }
        return r + " s";
    }
    function formatter(unit) {
        switch (unit) {
            case "ms": return fmtMs;
            case "rate": return fmtRate;
            case "bytes": return fmtBytes;
            case "count": return fmtInt;
            case "percent": return fmtPct;
            default: return function (v) { return num(v) ? nf1.format(v) : "–"; };
        }
    }
    function axisFormatter(unit) {
        switch (unit) {
            case "ms": return function (v) { return v >= 1000 ? nf1.format(v / 1000) + " s" : nf0.format(v) + " ms"; };
            case "bytes": return fmtBytes;
            case "rate": return function (v) { return fmtCompact(v) + "/s"; };
            case "percent": return function (v) { return nf2small.format(v) + "%"; };
            default: return function (v) { return Math.abs(v) < 10 ? nf2small.format(v) : fmtCompact(v); };
        }
    }
    function esc(s) {
        return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) {
            return { "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#39;" }[c];
        });
    }
    function icon(name) { return "<svg aria-hidden=\"true\"><use href=\"#i-" + name + "\"/></svg>"; }

    // ---- theme ----
    var theme = {};
    function readTheme() {
        var cs = getComputedStyle(document.documentElement);
        var get = function (n) { return cs.getPropertyValue(n).trim(); };
        var mode = document.documentElement.getAttribute("data-theme") === "dark" ? "dark" : "light";
        // an application showing the page may give its own ramp, "--ramp: #111,#222,...", see JMeterDashboard.setTheme
        var hostRamp = get("--ramp");
        theme = {
            mode: mode, palette: PALETTE[mode],
            ramp: hostRamp ? hostRamp.split(",").map(function (c) { return c.trim(); }) : RAMP[mode],
            card: get("--card"), text: get("--text"), text2: get("--text-2"), text3: get("--text-3"),
            grid: get("--grid"), line: get("--line"), accent: get("--accent"), inset: get("--inset")
        };
    }
    function setThemeChoice(choice) {
        try { localStorage.setItem("jmeter-report-theme", choice); } catch (e) { /* ignore */ }
        document.documentElement.setAttribute("data-theme-choice", choice);
        applyTheme();
    }
    function applyTheme() {
        var choice = document.documentElement.getAttribute("data-theme-choice") || "auto";
        var dark = choice === "dark" || (choice === "auto" && window.matchMedia
            && matchMedia("(prefers-color-scheme: dark)").matches);
        document.documentElement.setAttribute("data-theme", dark ? "dark" : "light");
        document.querySelectorAll("[data-theme-set]").forEach(function (b) {
            b.classList.toggle("active", b.getAttribute("data-theme-set") === choice);
            b.setAttribute("aria-checked", b.getAttribute("data-theme-set") === choice ? "true" : "false");
        });
        readTheme();
        redrawAll();
    }

    // ---- statistics helpers ----
    var stats, overall;
    var COL = { label: 0, samples: 1, fail: 2, errPct: 3, avg: 4, min: 5, max: 6, median: 7, p1: 8, p2: 9, p3: 10,
        tps: 11, received: 12, sent: 13 };

    // Transactions keep their slot, so their color follows them through every chart, and through live updates:
    // transactions that appear later take the next free slots
    var transactionIndex = {};
    var transactionCount = 0;

    function loadData(data) {
        R = data || {};
        graphs = R.graphs || {};
        stats = R.statistics || { titles: [], items: [] };
        overall = stats.overall ? stats.overall.data : null;
        (stats.items || []).map(function (it) { return String(it.data[0]); })
            .filter(function (t) { return !transactionIndex.hasOwnProperty(t); })
            .sort(function (a, b) { return a.localeCompare(b); })
            .forEach(function (t) { transactionIndex[t] = transactionCount++; });
    }
    loadData(R);

    function slotStyle(i) {
        return { color: theme.palette[i % theme.palette.length],
            type: LINE_TYPES[Math.min(Math.floor(i / theme.palette.length), LINE_TYPES.length - 1)] };
    }

    // Base transaction of a series label such as "Login-success" or "Login-Aggregated"
    function baseName(label) {
        var m = /^(.*)-(success|failure|Aggregated)$/.exec(label);
        return m && transactionIndex.hasOwnProperty(m[1]) ? m[1] : label;
    }

    // ---- filtering ----
    var filterText = "";
    var filterRegex = null;
    function setFilter(text) {
        filterText = (text || "").trim();
        filterRegex = null;
        var m = /^\/(.*)\/([a-z]*)$/.exec(filterText);
        if (m) {
            try { filterRegex = new RegExp(m[1], m[2] || "i"); } catch (e) { filterRegex = /$^/; }
        }
    }
    function matches(name) {
        if (!filterText) { return true; }
        return filterRegex ? filterRegex.test(name) : name.toLowerCase().indexOf(filterText.toLowerCase()) >= 0;
    }
    function keepSeries(graphResult, series) {
        var discriminates = !!graphResult.supportsControllersDiscrimination;
        if (R.showControllersOnly && discriminates && !series.isController) { return false; }
        if (!filterText || (R.filtersOnlySampleSeries && !discriminates)) { return true; }
        return matches(baseName(series.label));
    }

    // ---- data access ----
    function graphResult(id) {
        var g = graphs[id];
        return g && g.data && g.data.result ? g.data.result : null;
    }
    function graphTitle(id) {
        var def = GRAPHS[id] || {};
        if (def.title) { return def.title; }
        var g = graphs[id];
        return g && g.title ? g.title : titles[id] || id;
    }
    function sortedPoints(data, shift) {
        return data.map(function (p) { return [p[0] + (shift || 0), p[1]]; })
            .sort(function (a, b) { return a[0] - b[0]; });
    }
    function percentileRank(label) {
        if (/^min/i.test(label)) { return 0; }
        if (/^median/i.test(label)) { return 50; }
        if (/^max/i.test(label)) { return 101; }
        var m = /([\d.]+)/.exec(label);
        return m ? parseFloat(m[1]) : 100;
    }

    // ---- chart option builders ----
    function baseOption(def, extra) {
        var axisText = { color: theme.text2, fontSize: 11.5 };
        var opt = {
            // Live updates come every second: animating them would make the charts wobble
            animation: !live,
            animationDuration: 400,
            textStyle: { fontFamily: "system-ui, -apple-system, Segoe UI, Roboto, sans-serif", color: theme.text },
            grid: { left: 12, right: 24, top: 44, bottom: 12, containLabel: true },
            tooltip: {
                backgroundColor: theme.card, borderColor: theme.line, borderWidth: 1,
                textStyle: { color: theme.text, fontSize: 12 }, confine: true,
                extraCssText: "border-radius:10px;box-shadow:0 8px 24px rgba(0,0,0,.18);"
            },
            legend: {
                type: "scroll", top: 0, left: 0, right: 0, textStyle: { color: theme.text2, fontSize: 12 },
                pageIconColor: theme.text2, pageIconInactiveColor: theme.line, pageTextStyle: { color: theme.text2 },
                itemGap: 14, inactiveColor: theme.text3
            },
            xAxis: {
                axisLine: { lineStyle: { color: theme.line } }, axisTick: { show: false },
                axisLabel: axisText, splitLine: { show: false },
                nameTextStyle: { color: theme.text2 }
            },
            yAxis: {
                type: "value", axisLine: { show: false }, axisTick: { show: false },
                minInterval: def.unit === "rate" || def.unit === "value" || def.unit === "percent" ? 0 : 1,
                axisLabel: Object.assign({ formatter: axisFormatter(def.unit) }, axisText),
                splitLine: { lineStyle: { color: theme.grid } },
                nameTextStyle: { color: theme.text2 }
            }
        };
        return Object.assign(opt, extra || {});
    }

    function lineSeries(name, data, style, opts) {
        return Object.assign({
            name: name, type: "line", data: data, showSymbol: false, symbolSize: 8, smooth: false,
            lineStyle: { width: 2, color: style.color, type: style.type },
            itemStyle: { color: style.color, borderColor: theme.card, borderWidth: 2 },
            emphasis: { focus: "series", lineStyle: { width: 3 } }
        }, opts || {});
    }

    function axisTooltip(def, xFormat) {
        var f = formatter(def.unit);
        return {
            trigger: "axis",
            axisPointer: { type: "line", lineStyle: { color: theme.text3, type: "dashed" } },
            formatter: function (items) {
                if (!items.length) { return ""; }
                items = items.slice().sort(function (a, b) { return (b.value[1] || 0) - (a.value[1] || 0); });
                var head = xFormat(items[0].value[0]);
                var rows = items.slice(0, 12).map(function (it) {
                    return "<div style=\"display:flex;gap:16px;justify-content:space-between\"><span>" + it.marker
                        + esc(it.seriesName) + "</span><b>" + f(it.value[1]) + "</b></div>";
                }).join("");
                var more = items.length > 12 ? "<div style=\"color:" + theme.text2 + "\">+" + (items.length - 12)
                    + " more</div>" : "";
                return "<div style=\"color:" + theme.text2 + ";margin-bottom:4px\">" + esc(head) + "</div>" + rows + more;
            }
        };
    }

    function timeLabel(v) {
        return echarts.format.formatTime("yyyy-MM-dd hh:mm:ss", v, true);
    }

    // Direct labels at line ends only when the ends are far enough apart not to collide
    function endsApart(series) {
        var max = 0, lasts = [];
        series.forEach(function (s) {
            s.data.forEach(function (p) { if (p[1] > max) { max = p[1]; } });
            lasts.push(s.data.length ? s.data[s.data.length - 1][1] : 0);
        });
        if (max <= 0) { return false; }
        lasts.sort(function (a, b) { return a - b; });
        for (var i = 1; i < lasts.length; i++) {
            if ((lasts[i] - lasts[i - 1]) / max < 0.08) { return false; }
        }
        return true;
    }

    function buildTimeOption(id, def, result) {
        var shift = R.timeZoneOffset || 0;
        var list = (result.series || []).filter(function (s) { return keepSeries(result, s); });
        if (def.ramp) {
            list.sort(function (a, b) { return percentileRank(a.label) - percentileRank(b.label); });
        } else if (def.sortNames) {
            list.sort(function (a, b) { return String(a.label).localeCompare(String(b.label)); });
        }
        var series = list.map(function (s, i) {
            var name = (def.rename && def.rename[s.label]) || s.label;
            var style;
            if (def.ramp) {
                style = { color: theme.ramp[Math.min(i, theme.ramp.length - 1)], type: "solid" };
            } else if (def.status) {
                style = { color: /fail/i.test(s.label) ? STATUS.critical : STATUS.good, type: "solid" };
            } else if (def.entity && transactionIndex.hasOwnProperty(baseName(s.label))) {
                style = slotStyle(transactionIndex[baseName(s.label)]);
                if (/-failure$/.test(s.label)) { style = { color: style.color, type: "dashed" }; }
            } else {
                style = slotStyle(i);
            }
            return lineSeries(name, sortedPoints(s.data, shift), style);
        });
        var few = series.length > 1 && series.length <= 4 && endsApart(series);
        if (few) {
            series.forEach(function (s) {
                s.endLabel = { show: true, formatter: "{a}", color: theme.text2, fontSize: 11.5, distance: 6 };
            });
        }
        var opt = baseOption(def, {
            useUTC: true,
            tooltip: Object.assign(baseOption(def).tooltip, axisTooltip(def, timeLabel)),
            series: series
        });
        opt.xAxis = Object.assign(opt.xAxis, { type: "time" });
        opt.legend.show = series.length > 1;
        if (!opt.legend.show) { opt.grid.top = 16; }
        if (few) { opt.grid.right = 96; }
        if (series.length > 6) {
            opt.legend.selector = [{ type: "all", title: "All" }, { type: "inverse", title: "Invert" }];
            opt.legend.selectorLabel = { color: theme.text2, borderColor: theme.line };
        }
        return opt;
    }

    function buildXYOption(id, def, result, xName, xFormat) {
        var list = (result.series || []).filter(function (s) {
            return keepSeries(result, s) && !(def.kind === THREADS && /-Aggregated$/.test(s.label));
        });
        var series = list.map(function (s, i) {
            var style = def.entity && transactionIndex.hasOwnProperty(baseName(s.label))
                ? slotStyle(transactionIndex[baseName(s.label)]) : slotStyle(i);
            return lineSeries(s.label, sortedPoints(s.data), style,
                def.kind === THREADS ? { showSymbol: true, symbolSize: 7 } : {});
        });
        var opt = baseOption(def, {
            tooltip: Object.assign(baseOption(def).tooltip, axisTooltip(def, xFormat)),
            series: series
        });
        opt.xAxis = Object.assign(opt.xAxis, { type: "value", name: xName, nameLocation: "middle", nameGap: 28,
            min: def.kind === PERCENT ? 0 : null, max: def.kind === PERCENT ? 100 : null, axisLabel: Object.assign(opt.xAxis.axisLabel, { formatter: xFormat }) });
        opt.grid.bottom = 30;
        opt.legend.show = series.length > 1;
        return opt;
    }

    function buildDistributionOption(id, def, result) {
        var list = (result.series || []).filter(function (s) { return keepSeries(result, s); });
        var buckets = {};
        list.forEach(function (s) { s.data.forEach(function (p) { buckets[p[0]] = true; }); });
        var xs = Object.keys(buckets).map(Number).sort(function (a, b) { return a - b; });
        var width = result.granularity || (xs.length > 1 ? xs[1] - xs[0] : 100);
        var cats = xs.map(function (x) { return fmtMs(x) + " – " + fmtMs(x + width); });
        var series = list.map(function (s, i) {
            var map = {};
            s.data.forEach(function (p) { map[p[0]] = p[1]; });
            var style = transactionIndex.hasOwnProperty(s.label) ? slotStyle(transactionIndex[s.label]) : slotStyle(i);
            return {
                name: s.label, type: "bar", data: xs.map(function (x) { return map[x] || 0; }), barMaxWidth: 28,
                itemStyle: { color: style.color, borderRadius: [4, 4, 0, 0], borderColor: theme.card, borderWidth: 1 },
                emphasis: { focus: "series" }
            };
        });
        var opt = baseOption(def, {
            tooltip: Object.assign(baseOption(def).tooltip, { trigger: "item",
                formatter: function (p) {
                    return esc(p.name) + "<br>" + p.marker + esc(p.seriesName) + " <b>" + fmtInt(p.value) + "</b>";
                } }),
            series: series
        });
        opt.xAxis = Object.assign(opt.xAxis, { type: "category", data: cats });
        opt.legend.icon = "roundRect";
        opt.legend.show = series.length > 1;
        return opt;
    }

    function syntheticLabel(label) {
        var l = String(label).replace(/\s+/g, " ").trim();
        var m;
        if (/error/i.test(l)) { return "Failed"; }
        if ((m = /> ([\d,.]+ ?ms) and <= ([\d,.]+ ?ms)/.exec(l))) { return m[1] + " – " + m[2]; }
        if ((m = /<= ([\d,.]+ ?ms)/.exec(l))) { return "≤ " + m[1]; }
        if ((m = /> ([\d,.]+ ?ms)/.exec(l))) { return "> " + m[1]; }
        return l;
    }

    function buildSyntheticOption(id, def, result) {
        var statusOrder = [STATUS.good, STATUS.warning, STATUS.serious, STATUS.critical];
        var list = result.series || [];
        var total = list.reduce(function (sum, s) { return sum + (s.data.length ? s.data[0][1] : 0); }, 0);
        var data = list.map(function (s, i) {
            var value = s.data.length ? s.data[0][1] : 0;
            var color = /error/i.test(s.label) ? STATUS.critical : statusOrder[Math.min(i, 2)];
            return { value: value, itemStyle: { color: color, borderRadius: [4, 4, 0, 0] } };
        });
        var opt = baseOption(def, {
            tooltip: Object.assign(baseOption(def).tooltip, { trigger: "item",
                formatter: function (p) {
                    return esc(p.name) + "<br><b>" + fmtInt(p.value) + "</b> (" + fmtPct(total ? 100 * p.value / total : 0) + ")";
                } }),
            series: [{
                type: "bar", data: data, barMaxWidth: 56,
                label: { show: true, position: "top", color: theme.text2, fontSize: 11.5,
                    formatter: function (p) { return fmtCompact(p.value) + " · " + nf1.format(total ? 100 * p.value / total : 0) + "%"; } }
            }]
        });
        opt.xAxis = Object.assign(opt.xAxis, { type: "category", data: list.map(function (s) { return syntheticLabel(s.label); }) });
        opt.xAxis.axisLabel = Object.assign({}, opt.xAxis.axisLabel, { interval: 0 });
        opt.legend.show = false;
        opt.grid.top = 28;
        return opt;
    }

    function buildVsOption(id, def, result) {
        var series = (result.series || []).map(function (s) {
            var color = /fail/i.test(s.label) ? STATUS.critical : STATUS.good;
            return {
                name: s.label, type: "scatter", data: sortedPoints(s.data), symbolSize: 9,
                itemStyle: { color: color, borderColor: theme.card, borderWidth: 2, opacity: 0.9 },
                emphasis: { focus: "series" }
            };
        });
        var opt = baseOption(def, {
            tooltip: Object.assign(baseOption(def).tooltip, { trigger: "item",
                formatter: function (p) {
                    return p.marker + esc(p.seriesName) + "<br>" + fmtRate(p.value[0]) + " → <b>" + fmtMs(p.value[1]) + "</b>";
                } }),
            series: series
        });
        opt.xAxis = Object.assign(opt.xAxis, { type: "value", name: "Global requests per second", nameLocation: "middle",
            nameGap: 28, axisLabel: Object.assign(opt.xAxis.axisLabel, { formatter: function (v) { return fmtCompact(v) + "/s"; } }) });
        opt.grid.bottom = 30;
        return opt;
    }

    function errorRows() {
        return ((R.errors && R.errors.items) || []).map(function (it) {
            return { type: String(it.data[0]), count: it.data[1], pctErrors: it.data[2], pctAll: it.data[3] };
        }).sort(function (a, b) { return b.count - a.count; });
    }

    function buildErrorsOption(id, def) {
        var rows = errorRows().slice(0, 10).reverse();
        var opt = baseOption(def, {
            tooltip: Object.assign(baseOption(def).tooltip, { trigger: "item",
                formatter: function (p) { return esc(p.name) + "<br><b>" + fmtInt(p.value) + "</b> errors"; } }),
            series: [{
                type: "bar", data: rows.map(function (r) { return r.count; }), barMaxWidth: 22,
                itemStyle: { color: STATUS.critical, borderRadius: [0, 4, 4, 0] },
                label: { show: true, position: "right", color: theme.text2, fontSize: 11.5, formatter: function (p) { return fmtInt(p.value); } }
            }]
        });
        opt.yAxis = Object.assign(opt.xAxis, { type: "category", data: rows.map(function (r) { return r.type; }),
            axisLabel: { color: theme.text2, fontSize: 11.5, width: 220, overflow: "truncate" } });
        opt.xAxis = { type: "value", axisLabel: { color: theme.text2, fontSize: 11.5, formatter: fmtCompact },
            splitLine: { lineStyle: { color: theme.grid } } };
        opt.legend.show = false;
        opt.grid.top = 10;
        opt.grid.right = 48;
        return opt;
    }

    // ---- limits, comparison with a baseline, and type of test (R.analysis; the live dashboard has none) ----
    function analysis() { return R.analysis || {}; }

    function elapsedLabel(v) { return v <= 0 ? "0 s" : fmtDuration(v / 1000); }

    function elapsedPoints(points, field) {
        return points.map(function (p) { return [p.time - points[0].time, p[field]]; });
    }

    function buildCompareOption(def) {
        var a = analysis();
        if (!a.comparison || !a.comparison.points.length) { return null; }
        var opt = baseOption(def, {
            tooltip: Object.assign(baseOption(def).tooltip, axisTooltip(def, elapsedLabel)),
            series: [
                lineSeries("Baseline", elapsedPoints(a.comparison.points, def.field), { color: theme.text3, type: "dashed" }),
                lineSeries("This run", elapsedPoints(a.points, def.field), slotStyle(0))
            ]
        });
        opt.xAxis = Object.assign(opt.xAxis, { type: "value", max: "dataMax",
            axisLabel: Object.assign(opt.xAxis.axisLabel, { formatter: elapsedLabel, hideOverlap: true, showMaxLabel: false }) });
        return opt;
    }

    function buildTypeOption(def) {
        var a = analysis(), shift = R.timeZoneOffset || 0;
        if (!a.profile || !a.points.length) { return null; }
        var series = def.fields.map(function (f) {
            return lineSeries(f[1], a.points.map(function (p) { return [p.time + shift, p[f[0]]]; }),
                { color: f[2] < 0 ? STATUS.critical : theme.ramp[f[2]], type: "solid" });
        });
        series[0].markArea = { silent: true, data: a.profile.areas.map(function (area) {
            return [{ name: area.name, xAxis: area.from + shift,
                itemStyle: { color: STATUS[area.level] || theme.accent, opacity: 0.13 },
                label: { color: theme.text2, fontSize: 11.5, position: "insideTop" } }, { xAxis: area.to + shift }];
        }) };
        var opt = baseOption(def, {
            useUTC: true,
            tooltip: Object.assign(baseOption(def).tooltip, axisTooltip(def, timeLabel)),
            series: series
        });
        opt.xAxis = Object.assign(opt.xAxis, { type: "time" });
        opt.legend.show = series.length > 1;
        if (!opt.legend.show) { opt.grid.top = 16; }
        return opt;
    }

    function loadLabel(v) { return analysis().profile.loadUnit === "users" ? nf0.format(v) : fmtRate(v); }

    function buildLevelOption(def) {
        var a = analysis();
        if (!a.profile || !a.profile.levels.length) { return null; }
        var series = def.fields.map(function (f) {
            var line = lineSeries(f[1], a.profile.levels.map(function (l) {
                return { value: [l.to, l[f[0]]], itemStyle: l.failing ? { color: STATUS.critical } : null,
                    symbol: l.failing ? "diamond" : "circle", symbolSize: l.failing ? 12 : 8 };
            }), { color: theme.ramp[f[2]], type: "solid" }, { showSymbol: true });
            return line;
        });
        var opt = baseOption(def, {
            tooltip: Object.assign(baseOption(def).tooltip, axisTooltip(def, function (v) {
                return a.profile.loadUnit === "users" ? "Up to " + nf0.format(v) + " users" : "Up to " + fmtRate(v);
            })),
            series: series
        });
        opt.xAxis = Object.assign(opt.xAxis, { type: "value", name: a.profile.loadUnit === "users" ? "Users" : "Requests per second",
            nameLocation: "middle", nameGap: 28, axisLabel: Object.assign(opt.xAxis.axisLabel, { formatter: loadLabel }) });
        opt.grid.bottom = 30;
        opt.legend.show = series.length > 1;
        if (!opt.legend.show) { opt.grid.top = 16; }
        return opt;
    }

    // Rows of the heat map between the fastest and the slowest response
    function heatRows() {
        var heat = analysis().heat;
        if (!heat || !heat.cells.length) { return null; }
        var used = heat.cells.map(function (c) { return c[1]; });
        var first = Math.min.apply(null, used), last = Math.max.apply(null, used);
        var name = function (v) { return v >= 60000 ? nf0.format(v / 60000) + " min" : v >= 1000 ? nf1.format(v / 1000) + " s" : v + " ms"; };
        return { first: first, names: heat.rows.slice(first, last + 1).map(function (v, i) {
            return v == null ? "> " + name(heat.rows[first + i - 1]) : "≤ " + name(v);
        }) };
    }

    function buildHeatOption(def) {
        var rows = heatRows();
        if (!rows) { return null; }
        var heat = analysis().heat, shift = R.timeZoneOffset || 0;
        // a few ranges hold most responses: color by the logarithm, or the slow ones would not show
        var data = heat.cells.map(function (c) { return [c[0], c[1] - rows.first, Math.log(c[2] + 1), c[2]]; });
        var opt = baseOption(def, {
            tooltip: Object.assign(baseOption(def).tooltip, { trigger: "item",
                formatter: function (p) {
                    return timeLabel(heat.times[p.value[0]] + shift) + "<br>" + esc(rows.names[p.value[1]]) + " <b>" + fmtInt(p.value[3]) + "</b> responses";
                } }),
            visualMap: { type: "continuous", dimension: 2, min: 0, max: Math.max.apply(null, data.map(function (d) { return d[2]; })),
                inRange: { color: theme.ramp }, orient: "horizontal", right: 0, top: 0, itemWidth: 10, itemHeight: 120,
                text: ["Many", "Few"], textStyle: { color: theme.text2, fontSize: 11.5 } },
            series: [{ type: "heatmap", data: data, itemStyle: { borderColor: theme.card, borderWidth: 1, borderRadius: 2 },
                emphasis: { itemStyle: { borderColor: theme.text } } }]
        });
        opt.xAxis = Object.assign(opt.xAxis, { type: "category", data: heat.times.map(function (t) {
            return echarts.format.formatTime("hh:mm:ss", t + shift, true);
        }) });
        opt.yAxis = Object.assign(opt.yAxis, { type: "category", data: rows.names, splitLine: { show: false },
            axisLabel: { color: theme.text2, fontSize: 11.5 } });
        delete opt.yAxis.minInterval;
        opt.legend.show = false;
        return opt;
    }

    function heatTable() {
        var rows = heatRows(), heat = analysis().heat, shift = R.timeZoneOffset || 0, counts = {};
        heat.cells.forEach(function (c) { counts[c[0] + "/" + (c[1] - rows.first)] = c[2]; });
        return "<table class=\"data\"><thead><tr><th>Time</th>" + rows.names.map(function (n) {
            return "<th class=\"num\">" + esc(n) + "</th>";
        }).join("") + "</tr></thead><tbody>" + heat.times.map(function (t, x) {
            return "<tr><td>" + esc(timeLabel(t + shift)) + "</td>" + rows.names.map(function (n, y) {
                return "<td class=\"num\">" + fmtInt(counts[x + "/" + y] || 0) + "</td>";
            }).join("") + "</tr>";
        }).join("") + "</tbody></table>";
    }

    var LEVELS = {
        good: { cls: "good", icon: "circle-check", text: "Good" },
        info: { cls: "neutral", icon: "info-circle", text: "Note" },
        warning: { cls: "warning", icon: "alert-triangle", text: "Warning" },
        critical: { cls: "critical", icon: "circle-x", text: "Problem" }
    };
    var CHANGES = {
        ERRORS: { cls: "critical", icon: "circle-x", text: "More errors" },
        SLOWER: { cls: "serious", icon: "trending-up", text: "Slower" },
        FASTER: { cls: "good", icon: "trending-down", text: "Faster" },
        SAME: { cls: "neutral", icon: "minus", text: "Same" },
        FEW: { cls: "neutral", icon: "info-circle", text: "Too few samples" },
        NEW: { cls: "neutral", icon: "info-circle", text: "New" },
        GONE: { cls: "neutral", icon: "info-circle", text: "Not in this run" }
    };

    function statusIcon(s) {
        return "<span class=\"status " + s.cls + "\" role=\"img\" aria-label=\"" + esc(s.text) + "\">" + icon(s.icon) + "</span>";
    }

    function changeCount(state) {
        return analysis().comparison.rows.filter(function (r) { return r.state === state; }).length;
    }

    // Overall judgement of the comparison: the worst change counts
    function comparisonVerdict() {
        var parts = [[changeCount("ERRORS"), "with more errors"], [changeCount("SLOWER"), "slower"], [changeCount("FASTER"), "faster"]]
            .filter(function (p) { return p[0]; }).map(function (p) { return p[0] + " " + p[1]; });
        return { status: changeCount("ERRORS") ? CHANGES.ERRORS : changeCount("SLOWER") ? CHANGES.SLOWER
            : changeCount("FASTER") ? CHANGES.FASTER : LEVELS.good,
            text: parts.length ? "Transactions: " + parts.join(", ") : "No transaction got faster or slower" };
    }

    // The finding that matters most: the first of the worst level
    function mainFinding(findings) {
        return ["critical", "warning", "good", "info"].map(function (level) {
            return findings.filter(function (f) { return f.level === level; })[0];
        }).filter(Boolean)[0];
    }

    function verdict(status, title, text, page) {
        var tag = page ? "a" : "div";
        return "<" + tag + " class=\"card verdict\"" + (page ? " href=\"#" + page + "\"" : "") + ">" + statusIcon(status)
            + "<div><b>" + esc(title) + "</b><small>" + esc(text) + "</small></div></" + tag + ">";
    }

    function setupAnalysis() {
        var a = analysis(), html = "";
        var remove = function (selector) { document.querySelectorAll(selector).forEach(function (el) { el.remove(); }); };
        if (a.limits) {
            var missed = a.limits.filter(function (l) { return !l.passed; }).length;
            html += missed ? verdict(LEVELS.critical, "Failed", missed + " of " + a.limits.length + " limits missed")
                : verdict(LEVELS.good, "Passed", a.limits.length === 1 ? "The limit was kept" : "All " + a.limits.length + " limits kept");
        }
        document.getElementById("limits-card").hidden = !a.limits;
        if (a.comparison) {
            var v = comparisonVerdict();
            html += verdict(v.status, "Compared with " + a.comparison.baseline, v.text, "comparison");
            document.getElementById("nav-comparison").hidden = false;
            if (!a.comparison.points.length) { remove(".baseline-chart"); }
        } else {
            remove("#page-comparison, #nav-comparison");
            if (a.baselineProblem) { html += verdict(LEVELS.warning, "No comparison", a.baselineProblem); }
        }
        if (a.profile) {
            var main = mainFinding(a.profile.findings);
            html += verdict(LEVELS[main.level], a.profile.title, main.title, "test-type");
            var nav = document.getElementById("nav-test-type");
            nav.hidden = false;
            nav.querySelector("span").textContent = a.profile.title;
            document.getElementById("type-title").textContent = a.profile.title;
            document.getElementById("type-question").textContent = a.profile.question;
            document.getElementById("findings").innerHTML = a.profile.findings.map(function (f) {
                return "<li>" + statusIcon(LEVELS[f.level]) + "<div><b>" + esc(f.title) + "</b><small>" + esc(f.text) + "</small></div></li>";
            }).join("");
            if (!a.profile.levels.length) { remove("#level-charts, #levels-card"); }
        } else {
            remove("#page-test-type, #nav-test-type");
        }
        if (!a.heat) { remove("#heat-card"); }
        var el = document.getElementById("verdicts");
        el.innerHTML = html;
        el.hidden = !html;
    }

    function change(before, after) {
        return num(before) && num(after) && before > 0 ? 100 * (after - before) / before : null;
    }
    function fmtChange(v) { return num(v) ? (v > 0 ? "+" : v < 0 ? "−" : "") + nf1.format(Math.abs(v)) + "%" : "–"; }

    function renderComparison() {
        var c = analysis().comparison;
        if (!c) { return; }
        var v = comparisonVerdict();
        document.getElementById("comparison-head").innerHTML = "<ul class=\"findings\"><li>" + statusIcon(v.status) + "<div><b>" + esc(v.text)
            + "</b><small>Baseline: " + esc(c.baseline) + (c.begin ? ", " + esc(timeLabel(c.begin + (R.timeZoneOffset || 0))) : "")
            + (c.points.length ? "" : ". It has no figures over time, so there are no charts") + "</small></div></li></ul>";
        document.getElementById("comparison-sub").textContent = "Judged by the " + c.judgedBy.replace("Average", "average")
            + ": changes up to " + nf1.format(c.tolerance) + "% count as the same";
        var hasPct = c.percentiles.length > 0;
        if (c.total) {
            var b = c.total.before, a = c.total.after;
            var versus = function (before, after, f) { return "was " + esc(f(before)) + " (" + esc(fmtChange(change(before, after))) + ")"; };
            document.getElementById("comparison-tiles").innerHTML =
                tile("stopwatch", "Average response", esc(fmtMs(a.average)), versus(b.average, a.average, fmtMs))
                + (hasPct ? tile("gauge", c.percentiles[1], esc(fmtMs(a.percentiles[1])), versus(b.percentiles[1], a.percentiles[1], fmtMs)) : "")
                + tile("alert-triangle", "Error rate", esc(fmtPct(a.errors)), "was " + esc(fmtPct(b.errors)))
                + tile("bolt", "Throughput", esc(fmtRate(a.throughput)), versus(b.throughput, a.throughput, fmtRate))
                + tile("activity", "Samples", esc(fmtCompact(a.samples)), "was " + esc(fmtCompact(b.samples)));
        }
        var columns = [
            { title: "Transaction", cls: "label", render: function (v) { return swatchFor(v) + esc(v); } },
            { title: "Result", render: function (v, r) { return statusHtml(r.state); } }
        ];
        var before = function (f) { return { title: "Before", num: true, render: f }; };
        var after = function (f) { return { title: "Now", num: true, render: f }; };
        var changed = { title: "Change", num: true, render: fmtChange };
        var group = [["", 2]];
        if (hasPct) { columns.push(before(fmtMs), after(fmtMs), changed); group.push([c.percentiles[1], 3]); }
        columns.push(before(fmtMs), after(fmtMs), changed, before(fmtPct), after(fmtPct), before(fmtRate), after(fmtRate));
        group.push(["Average", 3], ["Errors", 2], ["Throughput", 2]);
        var order = Object.keys(CHANGES);
        var toRow = function (row) {
            var b = row.before || {}, a = row.after || {}, values = [row.name, order.indexOf(row.state)];
            if (hasPct) {
                var pb = row.before ? b.percentiles[1] : null, pa = row.after ? a.percentiles[1] : null;
                values.push(pb, pa, change(pb, pa));
            }
            return { state: CHANGES[row.state], values: values.concat([b.average, a.average, change(b.average, a.average),
                b.errors, a.errors, b.throughput, a.throughput]) };
        };
        sortableTable("comparison-table", columns, c.rows.filter(function (r) { return matches(r.name); }).map(toRow),
            c.total ? toRow(c.total) : null, [1, "asc"], group);
    }

    function renderAnalysisTables() {
        var a = analysis();
        if (a.limits) {
            sortableTable("limits-table", [
                { title: "Result", render: function (v) { return v ? statusHtml(LEVELS.good, "Kept") : statusHtml(LEVELS.critical, "Missed"); } },
                { title: "Requests", cls: "label", render: function (v) { return v ? swatchFor(v) + esc(v) : "Whole run"; } },
                { title: "Metric", render: esc },
                { title: "Limit", num: true, render: esc },
                { title: "Measured", num: true, render: esc }
            ], a.limits.filter(function (l) { return !l.transaction || matches(l.transaction); }).map(function (l) {
                return { values: [l.passed ? 1 : 0, l.transaction || "", l.metric, l.limit, l.actual] };
            }), null, [0, "asc"]);
        }
        renderComparison();
        if (a.profile && a.profile.levels.length) {
            sortableTable("levels-table", [
                { title: a.profile.loadUnit === "users" ? "Users" : "Request rate", render: function (v, r) {
                    return esc(r.from === v ? loadLabel(v) : loadLabel(r.from) + " – " + loadLabel(v)); } },
                { title: "Result", render: function (v) { return v ? statusHtml(LEVELS.critical, "Too much") : statusHtml(LEVELS.good, "Held"); } },
                { title: "Average", num: true, render: fmtMs },
                { title: "95th pct", num: true, render: fmtMs },
                { title: "Errors", num: true, render: fmtPct },
                { title: "Throughput", num: true, render: fmtRate },
                { title: "Samples", num: true, render: fmtInt }
            ], a.profile.levels.map(function (l) {
                return { from: l.from, values: [l.to, l.failing ? 1 : 0, l.average, l.p95, l.errors, l.throughput, l.samples] };
            }), null, [0, "asc"]);
        }
    }

    function buildOption(id) {
        var def = GRAPHS[id] || { kind: TIME, unit: "value" };
        if (def.build) { return def.build(def); }
        if (def.kind === ERRORS) {
            return errorRows().length ? buildErrorsOption(id, def) : null;
        }
        var result = graphResult(id);
        if (!result || !result.series || !result.series.length) { return null; }
        switch (def.kind) {
            case PERCENT: return buildXYOption(id, def, result, "Percentile", function (v) { return nf1.format(v) + "%"; });
            case THREADS: return buildXYOption(id, def, result, "Active threads", function (v) { return nf0.format(v); });
            case DIST: return buildDistributionOption(id, def, result);
            case SYNTH: return buildSyntheticOption(id, def, result);
            case VS: return buildVsOption(id, def, result);
            default: return buildTimeOption(id, def, result);
        }
    }

    // ---- chart cards ----
    var cards = [];

    function setupCard(el, id) {
        var def = GRAPHS[id] || {};
        var g = graphs[id] || {};
        var sub = def.sub || g.yAxis || "";
        el.innerHTML = "<div class=\"card-head\"><div class=\"card-titles\"><h2>" + esc(graphTitle(id)) + "</h2>"
            + "<span class=\"card-sub\"" + (sub ? "" : " hidden") + ">" + esc(sub) + "</span></div>"
            + "<div class=\"card-tools\">"
            + "<button type=\"button\" class=\"btn\" data-act=\"reset\" title=\"Reset zoom (drag over the chart to zoom)\">"
            + icon("zoom-reset") + "</button>"
            + "<button type=\"button\" class=\"btn\" data-act=\"table\" title=\"Show the data as a table\">" + icon("table") + "</button>"
            + "<button type=\"button\" class=\"btn\" data-act=\"png\" title=\"Download as PNG\">" + icon("download") + "</button>"
            + "</div></div><div class=\"chart\"></div><div class=\"table-wrap chart-table\" hidden></div>";
        var chartEl = el.querySelector(".chart");
        if (el.getAttribute("data-height")) { chartEl.style.height = el.getAttribute("data-height") + "px"; }
        var card = { el: el, id: id, chartEl: chartEl, tableEl: el.querySelector(".chart-table"), chart: null,
            rendered: false, showTable: false, page: el.closest(".page").getAttribute("data-page") };
        el.querySelector("[data-act=reset]").addEventListener("click", function () {
            if (card.chart) { card.chart.dispatchAction({ type: "dataZoom", start: 0, end: 100 }); }
        });
        el.querySelector("[data-act=table]").addEventListener("click", function (e) {
            card.showTable = !card.showTable;
            e.currentTarget.classList.toggle("on", card.showTable);
            render(card);
        });
        el.querySelector("[data-act=png]").addEventListener("click", function () {
            if (!card.chart || card.showTable) { return; }
            var a = document.createElement("a");
            a.href = card.chart.getDataURL({ type: "png", pixelRatio: 2, backgroundColor: theme.card });
            a.download = id + ".png";
            a.click();
        });
        cards.push(card);
    }

    function zoomable(option) {
        return option.yAxis && option.yAxis.type !== "category" && option.xAxis && (option.xAxis.type === "time" || option.xAxis.type === "value");
    }

    function render(card, update) {
        card.rendered = true;
        var option = buildOption(card.id);
        var tools = card.el.querySelector(".card-tools");
        if (!option) {
            if (card.chart) { card.chart.dispose(); card.chart = null; }
            card.chartEl.hidden = true;
            card.tableEl.hidden = true;
            tools.hidden = true;
            var empty = card.el.querySelector(".empty");
            if (!empty) {
                empty = document.createElement("div");
                empty.className = "empty";
                card.el.appendChild(empty);
            }
            empty.textContent = filterText ? "No series match the transaction filter."
                : live && !overall ? "Waiting for samples…" : "No data for this graph.";
            return;
        }
        var oldEmpty = card.el.querySelector(".empty");
        if (oldEmpty) { oldEmpty.remove(); }
        tools.hidden = false;
        card.el.querySelector("[data-act=reset]").hidden = !zoomable(option);
        if (card.showTable) {
            card.chartEl.hidden = true;
            card.tableEl.hidden = false;
            var def = GRAPHS[card.id] || {};
            card.tableEl.innerHTML = def.table ? def.table() : optionTable(option, def);
            return;
        }
        card.tableEl.hidden = true;
        card.chartEl.hidden = false;
        if (zoomable(option)) {
            option.dataZoom = [{ type: "inside", xAxisIndex: 0, zoomOnMouseWheel: "ctrl", moveOnMouseWheel: false,
                moveOnMouseMove: false }];
            // The zoom tool only exists with a visible toolbox: keep it, with invisible icons
            option.toolbox = { show: true, itemSize: 0, itemGap: 0, showTitle: false,
                iconStyle: { opacity: 0, borderWidth: 0 }, emphasis: { iconStyle: { opacity: 0 } },
                feature: { dataZoom: { yAxisIndex: "none" } } };
        }
        // The chart library looks series up by name in plain objects, so a transaction named __proto__ breaks it
        [].concat(option.series || []).forEach(function (series) {
            if (series.name in Object.prototype) { series.name += "\u200B"; }
        });
        if (card.chart && update) {
            // New data for the same chart: keep the zoom and the series hidden in the legend
            card.chart.setOption(option, { replaceMerge: ["series"] });
            return;
        }
        if (!card.chart) {
            card.chart = echarts.init(card.chartEl, null, { renderer: "canvas" });
            card.chart.group = "page-" + card.page;
            new ResizeObserver(function () { if (card.chart) { card.chart.resize(); } }).observe(card.chartEl);
        }
        card.chart.setOption(option, true);
        if (zoomable(option)) {
            card.chart.dispatchAction({ type: "takeGlobalCursor", key: "dataZoomSelect", dataZoomSelectActive: true });
        }
    }

    // Table view of a chart option (the accessible fallback for every chart)
    function optionTable(option, def) {
        var f = formatter(def.unit);
        var series = option.series || [];
        var xAxis = Array.isArray(option.xAxis) ? option.xAxis[0] : option.xAxis;
        var yAxis = option.yAxis;
        var html = "<table class=\"data\"><thead><tr>";
        if (yAxis && yAxis.type === "category") {
            html += "<th>Type</th><th class=\"num\">Count</th></tr></thead><tbody>";
            yAxis.data.slice().reverse().forEach(function (c, i) {
                var v = series[0].data[series[0].data.length - 1 - i];
                html += "<tr><td class=\"label\">" + esc(c) + "</td><td class=\"num\">" + fmtInt(v) + "</td></tr>";
            });
            return html + "</tbody></table>";
        }
        if (xAxis.type === "category") {
            html += "<th>" + esc(xAxis.name || "") + "</th>" + series.map(function (s) {
                return "<th class=\"num\">" + esc(s.name || "Count") + "</th>";
            }).join("") + "</tr></thead><tbody>";
            xAxis.data.forEach(function (c, i) {
                html += "<tr><td>" + esc(c) + "</td>" + series.map(function (s) {
                    var v = s.data[i];
                    return "<td class=\"num\">" + f(v && typeof v === "object" ? v.value : v) + "</td>";
                }).join("") + "</tr>";
            });
            return html + "</tbody></table>";
        }
        var xs = {};
        series.forEach(function (s) { s.data.forEach(function (p) { xs[(p.value || p)[0]] = true; }); });
        var keys = Object.keys(xs).map(Number).sort(function (a, b) { return a - b; });
        var xf = xAxis.type === "time" ? timeLabel : (xAxis.axisLabel && xAxis.axisLabel.formatter) || nf1.format;
        html += "<th>" + esc(xAxis.type === "time" ? "Time" : xAxis.name || def.xTitle || "X") + "</th>" + series.map(function (s) {
            return "<th class=\"num\">" + esc(s.name) + "</th>";
        }).join("") + "</tr></thead><tbody>";
        var maps = series.map(function (s) {
            var m = {};
            s.data.forEach(function (p) { p = p.value || p; m[p[0]] = p[1]; });
            return m;
        });
        keys.forEach(function (x) {
            html += "<tr><td>" + esc(xf(x)) + "</td>" + maps.map(function (m) {
                return "<td class=\"num\">" + (m.hasOwnProperty(x) ? f(m[x]) : "") + "</td>";
            }).join("") + "</tr>";
        });
        return html + "</tbody></table>";
    }

    function redrawAll() {
        cards.forEach(function (c) { if (c.rendered) { render(c); } });
        renderTables();
    }

    // ---- tables ----
    var sortState = {};

    function sortableTable(tableId, columns, rows, totalRow, defaultSort, groupRow) {
        var table = document.getElementById(tableId);
        if (!table) { return; }
        var st = sortState[tableId] || (sortState[tableId] = { col: defaultSort[0], dir: defaultSort[1] });
        var sorted = rows.slice().sort(function (a, b) {
            var va = a.values[st.col], vb = b.values[st.col];
            var r = typeof va === "number" && typeof vb === "number" ? va - vb : String(va).localeCompare(String(vb));
            return st.dir === "asc" ? r : -r;
        });
        var html = "<thead>";
        if (groupRow) {
            html += "<tr class=\"group\">" + groupRow.map(function (g) {
                return "<th colspan=\"" + g[1] + "\">" + esc(g[0]) + "</th>";
            }).join("") + "</tr>";
        }
        html += "<tr>" + columns.map(function (c, i) {
            var cls = (c.num ? "num " : "") + (st.col === i ? "sorted-" + st.dir : "");
            return "<th class=\"" + cls + "\" data-col=\"" + i + "\" title=\"Sort\">" + esc(c.title) + "</th>";
        }).join("") + "</tr></thead>";
        var row = function (r) {
            return "<tr>" + columns.map(function (c, i) {
                return "<td class=\"" + (c.num ? "num" : "") + (c.cls ? " " + c.cls : "") + "\">" + c.render(r.values[i], r) + "</td>";
            }).join("") + "</tr>";
        };
        if (totalRow) { html += "<tbody class=\"total\">" + row(totalRow) + "</tbody>"; }
        html += "<tbody>" + sorted.map(row).join("") + "</tbody>";
        if (!rows.length) {
            html += "<tbody><tr><td colspan=\"" + columns.length + "\" class=\"empty-row\">"
                + (filterText ? "No transaction matches the filter." : "No data.") + "</td></tr></tbody>";
        }
        table.innerHTML = html;
        table.querySelectorAll("thead th[data-col]").forEach(function (th) {
            th.addEventListener("click", function () {
                var col = Number(th.getAttribute("data-col"));
                st.dir = st.col === col && st.dir === "desc" ? "asc" : st.col === col ? "desc" : (columns[col].num ? "desc" : "asc");
                st.col = col;
                sortableTable(tableId, columns, rows, totalRow, defaultSort, groupRow);
            });
        });
    }

    function swatchFor(label) {
        if (!transactionIndex.hasOwnProperty(label)) { return ""; }
        return "<span class=\"swatch\" style=\"background:" + slotStyle(transactionIndex[label]).color + "\"></span>";
    }

    function errorStatus(pct) {
        if (!num(pct) || pct === 0) { return { cls: "good", icon: "circle-check", text: "No errors" }; }
        if (pct < 1) { return { cls: "warning", icon: "alert-triangle", text: "Low" }; }
        if (pct < 5) { return { cls: "serious", icon: "alert-triangle", text: "Elevated" }; }
        return { cls: "critical", icon: "circle-x", text: "High" };
    }
    function statusHtml(s, text) {
        return "<span class=\"status " + s.cls + "\">" + icon(s.icon) + esc(text == null ? s.text : text) + "</span>";
    }
    function apdexRating(v) {
        if (!num(v)) { return null; }
        if (v >= 0.94) { return { cls: "good", icon: "circle-check", text: "Excellent" }; }
        if (v >= 0.85) { return { cls: "good", icon: "circle-check", text: "Good" }; }
        if (v >= 0.7) { return { cls: "warning", icon: "alert-triangle", text: "Fair" }; }
        if (v >= 0.5) { return { cls: "serious", icon: "alert-triangle", text: "Poor" }; }
        return { cls: "critical", icon: "circle-x", text: "Unacceptable" };
    }

    function visibleItem(info, item, labelIndex) {
        if (R.showControllersOnly && info.supportsControllersDiscrimination && !item.isController) { return false; }
        return matches(String(item.data[labelIndex]));
    }

    function renderStatistics() {
        var t = stats.titles || [];
        if (!t.length) { return; }
        var maxP2 = Math.max.apply(null, (stats.items || []).map(function (it) { return it.data[COL.p2] || 0; }).concat([1]));
        var ms = function (v) { return num(v) ? nf2.format(v) : "–"; };
        var columns = t.map(function (title, i) {
            // a run that takes no time has an infinite throughput: show a dash rather than "Infinity"
            var c = { title: title, num: i > 0,
                render: function (v) { return typeof v !== "number" ? esc(v) : num(v) ? nf2.format(v) : "–"; } };
            if (i === COL.label) { c.cls = "label"; c.render = function (v) { return swatchFor(v) + esc(v); }; }
            if (i === COL.samples || i === COL.fail) { c.render = fmtInt; }
            if (i === COL.errPct) {
                c.render = function (v) { return v > 0 ? statusHtml(errorStatus(v), fmtPct(v)) : fmtPct(v); };
            }
            if (i >= COL.avg && i <= COL.p3) { c.render = ms; }
            if (i === COL.p2) {
                c.render = function (v) {
                    return "<span class=\"bar-cell\"><i style=\"width:" + Math.round(36 * (v || 0) / maxP2) + "px\"></i>"
                        + ms(v) + "</span>";
                };
            }
            return c;
        });
        var rows = (stats.items || []).filter(function (it) { return visibleItem(stats, it, 0); })
            .map(function (it) { return { values: it.data }; });
        var group = t.length === 14 ? [["Requests", 1], ["Executions", 3], ["Response times (ms)", 7],
            ["Throughput", 1], ["Network (KB/s)", 2]] : null;
        sortableTable("stats-table", columns, rows, overall ? { values: overall } : null, [0, "asc"], group);
        var sub = document.getElementById("stats-sub");
        if (sub) {
            sub.textContent = rows.length + " of " + (stats.items || []).length + " transactions"
                + (filterText ? " match the filter" : "");
        }
    }

    function renderApdex() {
        var a = R.apdex;
        if (!a || !a.items) { return; }
        var columns = [
            { title: "Label", cls: "label", render: function (v) { return swatchFor(v) + esc(v); } },
            { title: "Apdex", num: true, render: function (v) { return num(v) ? nf3.format(v) : "–"; } },
            { title: "Rating", render: function (v, r) { var s = apdexRating(r.values[1]); return s ? statusHtml(s) : ""; } },
            { title: "Satisfied up to", num: true, render: fmtMs },
            { title: "Tolerated up to", num: true, render: fmtMs }
        ];
        var toRow = function (d) { return { values: [d[3], d[0], d[0], d[1], d[2]] }; };
        var rows = a.items.filter(function (it) { return visibleItem(a, it, 3); }).map(function (it) { return toRow(it.data); });
        sortableTable("apdex-table", columns, rows, a.overall ? toRow(a.overall.data) : null, [1, "asc"]);
    }

    function renderErrors() {
        var e = R.errors;
        if (e && e.items) {
            sortableTable("errors-table", [
                { title: "Type of error", cls: "label", render: esc },
                { title: "Errors", num: true, render: fmtInt },
                { title: "% of errors", num: true, render: function (v) {
                    return "<span class=\"bar-cell\"><i style=\"width:" + Math.round(0.6 * (v || 0)) + "px;background:"
                        + STATUS.critical + "\"></i>" + fmtPct(v) + "</span>"; } },
                { title: "% of all samples", num: true, render: fmtPct }
            ], e.items.map(function (it) { return { values: it.data }; }), null, [1, "desc"]);
        }
        var top = R.topErrors;
        if (top && top.titles) {
            // Drop the error columns that are empty for every row
            var all = (top.items || []).concat(top.overall ? [top.overall] : []);
            var keep = top.titles.map(function (t, i) {
                return i < 3 || all.some(function (it) { return it.data[i] !== "" && it.data[i] != null; });
            });
            var titles = [];
            top.titles.forEach(function (t, i) { if (keep[i]) { titles.push({ t: t, i: i }); } });
            var columns = titles.map(function (c, k) {
                var isCount = c.i === 1 || c.i === 2 || (c.i > 3 && c.i % 2 === 0);
                return { title: c.t, num: isCount, cls: k === 0 ? "label" : "",
                    render: k === 0 ? function (v) { return swatchFor(v) + esc(v); } : isCount ? fmtInt : esc };
            });
            var pick = function (d) { return { values: titles.map(function (c) { return d[c.i]; }) }; };
            var rows = (top.items || []).filter(function (it) { return visibleItem(top, it, 0); })
                .map(function (it) { return pick(it.data); });
            sortableTable("top-errors-table", columns, rows, top.overall ? pick(top.overall.data) : null, [2, "desc"]);
        }
    }

    function renderTables() {
        renderStatistics();
        renderApdex();
        renderErrors();
        renderAnalysisTables();
    }

    // ---- header and tiles ----
    function durationSeconds() {
        if (live) {
            var l = R.live || {};
            if (l.running && l.startedAt) { return (Date.now() - l.startedAt) / 1000; }
            return l.lastSample > l.firstSample ? (l.lastSample - l.firstSample) / 1000 : null;
        }
        if (overall && num(overall[COL.samples]) && num(overall[COL.tps]) && overall[COL.tps] > 0) {
            return overall[COL.samples] / overall[COL.tps];
        }
        return null;
    }

    function peakThreads() {
        var r = graphResult("activeThreadsOverTime");
        if (!r || !r.series) { return null; }
        var sums = {};
        r.series.forEach(function (s) { s.data.forEach(function (p) { sums[p[0]] = (sums[p[0]] || 0) + p[1]; }); });
        var vals = Object.keys(sums).map(function (k) { return sums[k]; });
        return vals.length ? Math.round(Math.max.apply(null, vals)) : null;
    }

    function renderMeta() {
        var parts = [];
        if (live) {
            var running = R.live && R.live.running;
            parts.push("<span class=\"live-state" + (running ? " on" : "") + "\"><i></i>"
                + (running ? "Live" : overall ? "Test finished" : "Waiting for a test to start") + "</span>");
            document.getElementById("report-title").textContent = R.title || "Live Dashboard";
        }
        if (R.testFile) { parts.push("<span>" + icon("file-text") + "<b>" + esc(R.testFile) + "</b></span>"); }
        if (R.beginDate) {
            parts.push("<span>" + icon("calendar") + esc(R.beginDate) + (R.endDate ? " → " + esc(R.endDate) : "") + "</span>");
        }
        var d = durationSeconds();
        if (d) { parts.push("<span>" + icon("hourglass") + "<span id=\"run-duration\">" + esc(fmtDuration(d)) + "</span></span>"); }
        if (R.overallFilter) { parts.push("<span>" + icon("search") + "Sample filter: " + esc(R.overallFilter) + "</span>"); }
        document.getElementById("report-meta").innerHTML = parts.join("");
    }

    function tile(iconName, label, value, note, extra) {
        return "<div class=\"card tile\"><div class=\"tile-label\">" + icon(iconName) + esc(label) + "</div>"
            + "<div class=\"tile-value\">" + value + "</div>"
            + (note ? "<div class=\"tile-note\">" + note + "</div>" : "") + (extra || "") + "</div>";
    }

    function renderTiles() {
        var el = document.getElementById("kpi-tiles");
        var errTiles = document.getElementById("error-tiles");
        var badge = document.getElementById("nav-error-count");
        if (!el) { return; }
        if (!overall) {
            if (live) {
                el.innerHTML = "<div class=\"card tile waiting\"><div class=\"tile-label\">" + icon("hourglass") + "Waiting for samples</div>"
                    + "<div class=\"tile-note\">Start the test: this dashboard updates every second while it runs.</div></div>";
                errTiles.innerHTML = "";
                badge.hidden = true;
            }
            return;
        }
        var t = stats.titles || [];
        var errPct = overall[COL.errPct];
        var okPct = 100 - (errPct || 0);
        var meter = "<div class=\"meter\" title=\"" + esc(nf2.format(okPct) + "% passed, " + nf2.format(errPct || 0) + "% failed") + "\">"
            + "<span style=\"width:" + okPct + "%;background:" + STATUS.good + "\"></span>"
            + (errPct > 0 ? "<span style=\"width:" + Math.max(errPct, 0.8) + "%;background:" + STATUS.critical + "\"></span>" : "")
            + "</div>";
        var apdex = R.apdex && R.apdex.overall ? R.apdex.overall.data[0] : null;
        var rating = apdexRating(apdex);
        var peak = peakThreads();
        var html = tile("activity", "Samples", esc(fmtCompact(overall[COL.samples])),
            esc(fmtInt(overall[COL.fail])) + " failed")
            + tile("bolt", "Throughput", esc(fmtRate(overall[COL.tps])), "Transactions per second")
            + tile("stopwatch", "Average response", esc(fmtMs(overall[COL.avg])), "Median " + esc(fmtMs(overall[COL.median])))
            + tile("gauge", t[COL.p2] || "95th pct", esc(fmtMs(overall[COL.p2])),
                esc((t[COL.p1] || "90th") + " " + fmtMs(overall[COL.p1]) + " · " + (t[COL.p3] || "99th") + " " + fmtMs(overall[COL.p3])))
            + tile("alert-triangle", "Error rate", esc(fmtPct(errPct)), statusHtml(errorStatus(errPct)), meter);
        if (apdex != null) {
            html += tile("circle-check", "Apdex", esc(nf3.format(apdex)), rating ? statusHtml(rating) : "");
        }
        if (peak != null) {
            html += tile("users", "Peak threads", esc(fmtInt(peak)), "Active virtual users");
        }
        el.innerHTML = html;

        var rows = errorRows();
        var worst = (stats.items || []).slice().sort(function (a, b) { return b.data[COL.errPct] - a.data[COL.errPct]; })[0];
        errTiles.innerHTML = tile("circle-x", "Failed samples", esc(fmtInt(overall[COL.fail])), "of " + esc(fmtInt(overall[COL.samples])))
            + tile("alert-triangle", "Error rate", esc(fmtPct(errPct)), statusHtml(errorStatus(errPct)), meter)
            + tile("list-details", "Error types", esc(fmtInt(rows.length)),
                rows.length ? "Most common: " + esc(rows[0].type) : "No errors")
            + (worst && worst.data[COL.errPct] > 0 ? tile("flask", "Most affected", "<span style=\"font-size:18px\">" + swatchFor(String(worst.data[0]))
                + esc(worst.data[0]) + "</span>", esc(fmtPct(worst.data[COL.errPct])) + " of its samples failed") : "");
        badge.hidden = !(overall[COL.fail] > 0);
        badge.textContent = fmtCompact(overall[COL.fail]);
    }

    // ---- pages ----
    function customGraphIds() {
        return Object.keys(graphs).filter(function (k) { return graphs[k].custom; });
    }

    function setupCustomPage() {
        var ids = customGraphIds();
        if (!ids.length) { return; }
        document.getElementById("nav-custom").hidden = false;
        var page = document.getElementById("page-custom");
        ids.forEach(function (id) {
            var card = document.createElement("div");
            card.className = "card chart-card";
            card.setAttribute("data-graph", id);
            page.appendChild(card);
        });
    }

    var currentPage = "overview";

    function showPage(name) {
        var pages = document.querySelectorAll(".page");
        var found = false;
        pages.forEach(function (p) { if (p.getAttribute("data-page") === name) { found = true; } });
        if (!found) { name = "overview"; }
        currentPage = name;
        window.scrollTo(0, 0);
        pages.forEach(function (p) { p.hidden = p.getAttribute("data-page") !== name; });
        document.querySelectorAll(".nav a").forEach(function (a) {
            a.classList.toggle("active", a.getAttribute("data-page") === name);
        });
        cards.forEach(function (c) {
            if (c.page === name) {
                if (!c.rendered) { render(c); } else if (c.chart) { c.chart.resize(); }
            }
        });
        echarts.connect("page-" + name);
    }

    function init() {
        readTheme();
        setupCustomPage();
        setupAnalysis();
        document.querySelectorAll(".chart-card").forEach(function (el) { setupCard(el, el.getAttribute("data-graph")); });

        var input = document.getElementById("series-filter");
        if (R.seriesFilter) { input.value = "/" + R.seriesFilter + "/"; }
        setFilter(input.value);
        var timer = null;
        input.addEventListener("input", function () {
            clearTimeout(timer);
            timer = setTimeout(function () { setFilter(input.value); redrawAll(); }, 200);
        });

        document.querySelectorAll("[data-theme-set]").forEach(function (b) {
            b.addEventListener("click", function () { setThemeChoice(b.getAttribute("data-theme-set")); });
        });
        if (window.matchMedia) {
            var mq = matchMedia("(prefers-color-scheme: dark)");
            var onChange = function () { if (document.documentElement.getAttribute("data-theme-choice") === "auto") { applyTheme(); } };
            if (mq.addEventListener) { mq.addEventListener("change", onChange); }
        }
        document.getElementById("print-btn").addEventListener("click", function () { window.print(); });
        window.addEventListener("beforeprint", function () {
            // Charts need a size: show every page while they render for printing
            document.querySelectorAll(".page").forEach(function (p) { p.hidden = false; });
            cards.forEach(function (c) { if (!c.rendered) { render(c); } else if (c.chart) { c.chart.resize(); } });
        });
        window.addEventListener("afterprint", function () { showPage(location.hash.slice(1) || "overview"); });

        if (live) {
            var sub = document.querySelector(".brand-text small");
            if (sub) { sub.textContent = "Live dashboard"; }
            var foot = document.querySelector(".sidebar-foot .generated");
            if (foot) { foot.textContent = "Live in Apache JMeter"; }
            // The page has no address of its own: switch pages without navigating
            document.querySelectorAll(".nav a").forEach(function (a) {
                a.addEventListener("click", function (e) {
                    e.preventDefault();
                    showPage(a.getAttribute("data-page"));
                });
            });
            setInterval(function () {
                var el = document.getElementById("run-duration");
                if (el && R.live && R.live.running) { el.textContent = fmtDuration(durationSeconds()); }
            }, 1000);
        }

        renderMeta();
        renderTiles();
        renderTables();
        applyTheme();
        if (!live) {
            window.addEventListener("hashchange", function () { showPage(location.hash.slice(1)); });
        }
        showPage(live ? "overview" : location.hash.slice(1) || "overview");
    }

    // The live dashboard starts without data: subtitles come with the first samples
    function refreshHead(card) {
        var def = GRAPHS[card.id] || {};
        var g = graphs[card.id] || {};
        var sub = def.sub || g.yAxis || "";
        var h = card.el.querySelector(".card-titles h2");
        var span = card.el.querySelector(".card-sub");
        var title = graphTitle(card.id);
        if (h && h.textContent !== title) { h.textContent = title; }
        if (span && span.textContent !== sub) { span.textContent = sub; span.hidden = !sub; }
    }

    // New data for the live dashboard: redraw what is on screen, and the rest when its page is shown
    function update(data) {
        loadData(Object.assign({}, data, { live: data && data.live ? data.live : {} }));
        renderMeta();
        renderTiles();
        renderTables();
        cards.forEach(function (c) {
            refreshHead(c);
            if (c.page === currentPage) {
                render(c, true);
            } else {
                c.rendered = false;
            }
        });
    }

    window.JMeterDashboard = {
        update: update,
        // colors: optional CSS custom properties, such as { "--page": "#262a32" }, from the application showing the page
        setTheme: function (choice, colors) {
            Object.keys(colors || {}).forEach(function (name) {
                if (name.indexOf("--") === 0) {
                    document.documentElement.style.setProperty(name, colors[name]);
                }
            });
            setThemeChoice(choice);
        }
    };

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", init);
    } else {
        init();
    }
})();
