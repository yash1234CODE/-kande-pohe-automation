package com.kandepohe.listeners;

import com.kandepohe.config.ConfigReader;
import org.openqa.selenium.Capabilities;
import org.openqa.selenium.HasCapabilities;
import org.openqa.selenium.WebDriver;
import org.testng.ITestResult;
import org.testng.Reporter;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Collects the result of every test and writes ONE self-contained HTML report (plus a CSV for Excel)
 * after the run:
 *
 *   test-reports/Test-Report_yyyy-MM-dd_HH-mm-ss.html   (a new file every run - old reports are kept)
 *   test-reports/latest-report.html                      (always the newest run)
 *   test-reports/Test-Report_yyyy-MM-dd_HH-mm-ss.csv
 *
 * The folder is NOT inside target/, so "Maven clean" does not delete it.
 * Nothing in here may ever stop the test run, so every public method swallows its own errors.
 */
public final class RunReport {

    private static final List<Row> ROWS = Collections.synchronizedList(new ArrayList<>());
    private static final Map<String, String> ENV = new LinkedHashMap<>();
    private static final Pattern TC_ID = Pattern.compile("^(TC_[A-Za-z0-9_]+)\\s*-\\s*(.*)$");
    private static final DateTimeFormatter FILE_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private static final DateTimeFormatter HUMAN = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm:ss");
    private static final Path REPORT_DIR = Paths.get("test-reports");

    private static final String RUN_STAMP = LocalDateTime.now().format(FILE_STAMP);
    private static volatile long runStartMillis = System.currentTimeMillis();
    private static volatile boolean envCaptured;
    private static volatile String suiteName = "";

    private RunReport() { }

    // ------------------------------------------------------------------
    // Called from tests: shows up in the console AND under the test in the report
    // ------------------------------------------------------------------

    public static void log(String message) {
        System.out.println(message);
        try {
            Reporter.log(message, false);
        } catch (Exception ignored) {
            // report logging must never break a test
        }
    }

    // ------------------------------------------------------------------
    // Called from TestListener
    // ------------------------------------------------------------------

    public static void begin(String suite) {
        suiteName = suite == null ? "" : suite;
        if (ROWS.isEmpty()) {
            runStartMillis = System.currentTimeMillis();
        }
    }

    /** Reads browser details while the browser is still open (it is closed before the run ends). */
    public static synchronized void captureEnvironment(WebDriver driver) {
        if (envCaptured) {
            return;
        }
        try {
            ENV.put("Application URL", ConfigReader.get("baseUrl"));
            ENV.put("Search page", ConfigReader.get("baseUrl") + ConfigReader.get("searchPath"));

            String browser = ConfigReader.get("browser");
            String version = "";
            String driverVersion = "";
            String window = "";
            String platform = "";
            if (driver instanceof HasCapabilities) {
                Capabilities caps = ((HasCapabilities) driver).getCapabilities();
                browser = caps.getBrowserName();
                version = caps.getBrowserVersion();
                platform = String.valueOf(caps.getPlatformName());
                Object chrome = caps.getCapability("chrome");
                if (chrome instanceof Map) {
                    Object v = ((Map<?, ?>) chrome).get("chromedriverVersion");
                    if (v != null) {
                        driverVersion = v.toString().split(" ")[0];
                    }
                }
            }
            try {
                if (driver != null) {
                    window = driver.manage().window().getSize().getWidth() + " x "
                            + driver.manage().window().getSize().getHeight();
                }
            } catch (Exception ignored) {
                // window size not available
            }
            ENV.put("Browser", browser.isEmpty() ? "(not started)" : browser + (version.isEmpty() ? "" : " " + version));
            if (!driverVersion.isEmpty()) {
                ENV.put("Driver", "chromedriver " + driverVersion);
            }
            ENV.put("Headless", String.valueOf(ConfigReader.getBool("headless")));
            if (!window.isEmpty()) {
                ENV.put("Browser window", window);
            }
            ENV.put("Operating system", System.getProperty("os.name") + " " + System.getProperty("os.version")
                    + " (" + System.getProperty("os.arch") + ")" + (platform.isEmpty() || "null".equals(platform) ? "" : ", " + platform));
            ENV.put("Java", System.getProperty("java.version"));
            ENV.put("Selenium", safeSeleniumVersion());
            ENV.put("TestNG", safeTestNgVersion());
            ENV.put("Machine", hostName());
            ENV.put("Executed by", System.getProperty("user.name"));
            ENV.put("Test account", mask(ConfigReader.get("login.user")));
            ENV.put("Time zone", ZoneId.systemDefault().getId());
            envCaptured = driver != null;      // keep trying until a browser has really been seen
        } catch (Exception e) {
            System.out.println("(report) could not read environment: " + e);
        }
    }

    /** Stores one finished test (status = PASSED / FAILED / SKIPPED). */
    public static void add(ITestResult r, String status, String screenshotBase64, String pageUrl) {
        try {
            Row row = new Row();
            String desc = r.getMethod().getDescription() == null ? "" : r.getMethod().getDescription().trim();
            Matcher m = TC_ID.matcher(desc);
            if (m.find()) {
                row.id = m.group(1);
                row.description = m.group(2).trim();
            } else {
                row.id = "-";
                row.description = desc.isEmpty() ? humanize(r.getMethod().getMethodName()) : desc;
            }
            row.className = r.getTestClass().getRealClass().getSimpleName();
            row.method = r.getMethod().getMethodName();
            row.data = describeParameters(r.getParameters());
            row.status = status;
            row.startMillis = r.getStartMillis();
            row.durationMillis = Math.max(0, r.getEndMillis() - r.getStartMillis());
            row.pageUrl = pageUrl == null ? "" : pageUrl;
            row.screenshot = screenshotBase64;

            Throwable t = r.getThrowable();
            if (t != null) {
                row.exceptionType = t.getClass().getName();
                row.message = cleanMessage(t.getMessage() == null ? t.toString() : t.getMessage());
                row.trace = stackTrace(t);
                row.cause = explain(t, status);
            }
            for (String line : Reporter.getOutput(r)) {
                if (line != null && !line.trim().isEmpty()) {
                    row.log.add(line.trim());
                }
            }
            ROWS.add(row);
        } catch (Exception e) {
            System.out.println("(report) could not store result: " + e);
        }
    }

    /** Writes the HTML + CSV. Safe to call after every test group: it simply rewrites the same files. */
    public static synchronized void write() {
        try {
            if (!envCaptured) {
                captureEnvironment(null);
            }
            List<Row> rows;
            synchronized (ROWS) {
                rows = new ArrayList<>(ROWS);
            }
            rows.sort(Comparator.comparingLong(x -> x.startMillis));
            Files.createDirectories(REPORT_DIR);

            Path html = REPORT_DIR.resolve("Test-Report_" + RUN_STAMP + ".html");
            Path csv = REPORT_DIR.resolve("Test-Report_" + RUN_STAMP + ".csv");
            Path latest = REPORT_DIR.resolve("latest-report.html");

            Files.write(html, buildHtml(rows).getBytes(StandardCharsets.UTF_8));
            Files.write(csv, buildCsv(rows).getBytes(StandardCharsets.UTF_8));
            Files.copy(html, latest, StandardCopyOption.REPLACE_EXISTING);

            System.out.println(">>> TEST REPORT: " + html.toAbsolutePath());
            System.out.println(">>> (also saved as) " + latest.toAbsolutePath());
        } catch (IOException | RuntimeException e) {
            System.out.println("(report) could not write test report: " + e);
        }
    }

    // ------------------------------------------------------------------
    // HTML
    // ------------------------------------------------------------------

    private static String buildHtml(List<Row> rows) {
        int passed = count(rows, "PASSED");
        int failed = count(rows, "FAILED");
        int skipped = count(rows, "SKIPPED");
        int total = rows.size();
        long first = rows.isEmpty() ? runStartMillis : Math.min(runStartMillis, rows.get(0).startMillis);
        long last = first;
        for (Row r : rows) {
            last = Math.max(last, r.startMillis + r.durationMillis);
        }
        String overall = failed > 0 ? "FAILED" : (passed == 0 ? "NO RESULT" : "PASSED");
        String overallClass = failed > 0 ? "fail" : (passed == 0 ? "skip" : "pass");
        int rate = total == 0 ? 0 : (int) Math.round(passed * 100.0 / total);

        StringBuilder h = new StringBuilder(64 * 1024);
        h.append("<!DOCTYPE html>\n<html lang=\"en\"><head><meta charset=\"UTF-8\">")
         .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
         .append("<title>Kande Pohe Test Report</title><style>").append(CSS).append("</style></head><body>");

        // header
        h.append("<header><div class=\"wrap head\"><div><h1>Kande Pohe &ndash; Test Execution Report</h1>")
         .append("<p>").append(esc(suiteName.isEmpty() ? "Automated UI tests" : suiteName))
         .append(" &middot; ").append(esc(time(first))).append("</p></div>")
         .append("<div class=\"overall ").append(overallClass).append("\">").append(overall).append("</div></div></header>");

        h.append("<main class=\"wrap\">");

        // summary cards
        h.append("<section class=\"cards\">")
         .append(card("Total tests", String.valueOf(total), ""))
         .append(card("Passed", String.valueOf(passed), "pass"))
         .append(card("Failed", String.valueOf(failed), "fail"))
         .append(card("Skipped", String.valueOf(skipped), "skip"))
         .append(card("Pass rate", rate + "%", ""))
         .append(card("Duration", duration(last - first), ""))
         .append("</section>");
        h.append("<div class=\"bar\" title=\"passed / failed / skipped\">")
         .append(seg("pass", passed, total)).append(seg("fail", failed, total)).append(seg("skip", skipped, total))
         .append("</div>");

        // environment
        h.append("<h2>Test environment</h2><table class=\"env\">");
        Map<String, String> env = new LinkedHashMap<>(ENV);
        env.put("Run started", time(first));
        env.put("Run finished", time(last));
        for (Map.Entry<String, String> e : env.entrySet()) {
            h.append("<tr><th>").append(esc(e.getKey())).append("</th><td>").append(esc(e.getValue())).append("</td></tr>");
        }
        h.append("</table>");

        // failures at a glance
        if (failed > 0) {
            h.append("<h2>Failures at a glance</h2><ul class=\"glance\">");
            for (int i = 0; i < rows.size(); i++) {
                Row r = rows.get(i);
                if ("FAILED".equals(r.status)) {
                    h.append("<li><a href=\"#t").append(i + 1).append("\"><b>").append(esc(r.id)).append("</b> ")
                     .append(esc(r.title())).append("</a><span>").append(esc(shorten(firstLine(r.message), 220)))
                     .append("</span></li>");
                }
            }
            h.append("</ul>");
        }

        // table
        h.append("<h2>All test cases</h2><div class=\"tools\">")
         .append("<button class=\"f on\" data-f=\"ALL\">All (").append(total).append(")</button>")
         .append("<button class=\"f\" data-f=\"PASSED\">Passed (").append(passed).append(")</button>")
         .append("<button class=\"f\" data-f=\"FAILED\">Failed (").append(failed).append(")</button>")
         .append("<button class=\"f\" data-f=\"SKIPPED\">Skipped (").append(skipped).append(")</button>")
         .append("<input id=\"q\" type=\"search\" placeholder=\"Search test cases...\"></div>");

        h.append("<table class=\"tests\"><thead><tr><th>#</th><th>Test case ID</th><th>Test case</th>")
         .append("<th>Data used</th><th>Status</th><th>Time</th><th>Result / reason</th></tr></thead><tbody>");
        for (int i = 0; i < rows.size(); i++) {
            appendRow(h, i + 1, rows.get(i));
        }
        if (rows.isEmpty()) {
            h.append("<tr><td colspan=\"7\" class=\"none\">No test results were recorded.</td></tr>");
        }
        h.append("</tbody></table>");

        h.append("<footer>Generated ").append(esc(time(System.currentTimeMillis())))
         .append(" &middot; the CSV with the same results is next to this file.</footer></main>")
         .append("<script>").append(JS).append("</script></body></html>");
        return h.toString();
    }

    private static void appendRow(StringBuilder h, int no, Row r) {
        String cls = r.status.toLowerCase();
        h.append("<tr id=\"t").append(no).append("\" class=\"row ").append(cls)
         .append("\" data-status=\"").append(r.status).append("\">")
         .append("<td>").append(no).append("</td>")
         .append("<td class=\"mono\">").append(esc(r.id)).append("</td>")
         .append("<td><div class=\"title\">").append(esc(r.description)).append("</div>")
         .append("<div class=\"sub mono\">").append(esc(r.className + "." + r.method)).append("</div></td>")
         .append("<td class=\"data\">").append(r.data.isEmpty() ? "&ndash;" : esc(r.data)).append("</td>")
         .append("<td><span class=\"badge ").append(cls).append("\">").append(r.status).append("</span></td>")
         .append("<td class=\"nowrap\">").append(esc(duration(r.durationMillis))).append("</td><td>");

        if ("PASSED".equals(r.status)) {
            h.append("<span class=\"ok\">Passed as expected</span>");
        } else {
            h.append("<div class=\"why\"><b>").append("SKIPPED".equals(r.status) ? "Why skipped: " : "Why it failed: ")
             .append("</b>").append(esc(r.cause)).append("</div>")
             .append("<pre class=\"msg\">").append(esc(r.message)).append("</pre>");
            if (!r.pageUrl.isEmpty()) {
                h.append("<div class=\"sub\">Page at that moment: <span class=\"mono\">").append(esc(r.pageUrl)).append("</span></div>");
            }
        }
        if (!r.log.isEmpty()) {
            h.append("<details><summary>Test log (").append(r.log.size()).append(")</summary><pre>")
             .append(esc(String.join("\n", r.log))).append("</pre></details>");
        }
        if (r.trace != null && !r.trace.isEmpty()) {
            h.append("<details><summary>Error type &amp; stack trace</summary><div class=\"sub mono\">")
             .append(esc(r.exceptionType)).append("</div><pre>").append(esc(r.trace)).append("</pre></details>");
        }
        if (r.screenshot != null && !r.screenshot.isEmpty()) {
            h.append("<details open><summary>Screenshot at failure</summary><img class=\"shot\" alt=\"Failure screenshot\" ")
             .append("onclick=\"this.classList.toggle('zoom')\" src=\"data:image/png;base64,").append(r.screenshot).append("\"></details>");
        }
        h.append("</td></tr>");
    }

    private static String card(String label, String value, String cls) {
        return "<div class=\"card " + cls + "\"><span>" + esc(label) + "</span><b>" + esc(value) + "</b></div>";
    }

    private static String seg(String cls, int n, int total) {
        if (n == 0 || total == 0) {
            return "";
        }
        return "<i class=\"" + cls + "\" style=\"width:" + (n * 100.0 / total) + "%\"></i>";
    }

    // ------------------------------------------------------------------
    // CSV
    // ------------------------------------------------------------------

    private static String buildCsv(List<Row> rows) {
        StringBuilder c = new StringBuilder("﻿");
        c.append("No,Test case ID,Test case,Class,Method,Data used,Status,Duration (ms),Why it failed / skipped,Error message\r\n");
        int n = 1;
        for (Row r : rows) {
            c.append(n++).append(',')
             .append(csv(r.id)).append(',').append(csv(r.description)).append(',')
             .append(csv(r.className)).append(',').append(csv(r.method)).append(',')
             .append(csv(r.data)).append(',').append(r.status).append(',').append(r.durationMillis).append(',')
             .append(csv(r.cause)).append(',').append(csv(r.message)).append("\r\n");
        }
        return c.toString();
    }

    private static String csv(String v) {
        String s = v == null ? "" : v.replace("\"", "\"\"");
        return "\"" + s + "\"";
    }

    // ------------------------------------------------------------------
    // Explaining failures in plain words
    // ------------------------------------------------------------------

    private static String explain(Throwable top, String status) {
        if ("SKIPPED".equals(status)) {
            String msg = top.getMessage() == null ? "" : top.getMessage().toLowerCase();
            if (msg.contains("login") || msg.contains("profile") || top instanceof IllegalStateException) {
                return "Not run because the setup step (opening the browser / logging in) failed.";
            }
            return "The test was skipped on purpose (a precondition was not met) or an earlier step it depends on failed.";
        }
        for (Throwable t = top; t != null; t = t.getCause() == t ? null : t.getCause()) {
            String n = t.getClass().getSimpleName();
            String msg = t.getMessage() == null ? "" : t.getMessage().toLowerCase();
            switch (n) {
                case "NoSuchWindowException":
                case "NoSuchSessionException":
                    return "The browser window was closed or Chrome crashed while the test was running.";
                case "SessionNotCreatedException":
                    return "The browser could not be started (browser / driver version mismatch, or Chrome is not installed).";
                case "NoSuchElementException":
                    return "An element the test needed was not found. The page did not finish loading, or the page layout / locator has changed.";
                case "TimeoutException":
                    return "The page or element did not reach the expected state within the waiting time (slow site, or it never appeared).";
                case "StaleElementReferenceException":
                    return "The page re-rendered while the test was using an element (a timing problem, normally fixed by waiting).";
                case "ElementClickInterceptedException":
                case "ElementNotInteractableException":
                    return "The element could not be clicked or typed into: another element covered it, or it was not visible yet.";
                case "UnhandledAlertException":
                    return "An unexpected pop-up / alert was open and blocked the test.";
                default:
                    break;
            }
            if (n.equals("WebDriverException") && (msg.contains("chrome not reachable") || msg.contains("disconnected")
                    || msg.contains("target window already closed") || msg.contains("session deleted"))) {
                return "The browser window was closed or Chrome crashed while the test was running.";
            }
        }
        if (top instanceof IllegalStateException && top.getMessage() != null && top.getMessage().toLowerCase().contains("login")) {
            return "Login did not complete, so the test could not start. Check the account in config.properties.";
        }
        if (top instanceof AssertionError) {
            return "The application did not behave as the test expected. The message below shows the expected and the actual value "
                    + "(a real application bug, or the test data has changed).";
        }
        return "Unexpected error. See the error type and stack trace below.";
    }

    // ------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------

    private static final class Row {
        String id = "-";
        String description = "";
        String className = "";
        String method = "";
        String data = "";
        String status = "";
        long startMillis;
        long durationMillis;
        String pageUrl = "";
        String exceptionType = "";
        String message = "";
        String cause = "";
        String trace = "";
        String screenshot;
        final List<String> log = new ArrayList<>();

        String title() {
            return data.isEmpty() ? description : description + " [" + data + "]";
        }
    }

    private static int count(List<Row> rows, String status) {
        int n = 0;
        for (Row r : rows) {
            if (status.equals(r.status)) {
                n++;
            }
        }
        return n;
    }

    private static String describeParameters(Object[] params) {
        if (params == null || params.length == 0) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (Object p : params) {
            String s = String.valueOf(p).replace("\n", " ");
            parts.add(shorten(s.trim().isEmpty() ? "(blank: \"" + s + "\")" : s, 40));
        }
        return String.join(" | ", parts);
    }

    /** Selenium exceptions append long "Build info / System info / Driver info" blocks; they only add noise. */
    private static String cleanMessage(String msg) {
        String s = msg;
        for (String marker : new String[] {"\nBuild info:", "\n  (Session info", "\nFor documentation on this error", "\nSystem info:"}) {
            int i = s.indexOf(marker);
            if (i > 0) {
                s = s.substring(0, i);
            }
        }
        return shorten(s.trim(), 4000);
    }

    private static String stackTrace(Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        return shorten(sw.toString(), 8000);
    }

    private static String firstLine(String s) {
        if (s == null) {
            return "";
        }
        String t = s.trim();
        if (t.startsWith("The following asserts failed:")) {
            t = t.substring("The following asserts failed:".length()).trim();
        }
        int i = t.indexOf('\n');
        t = i < 0 ? t : t.substring(0, i).trim();
        return t.endsWith(",") ? t.substring(0, t.length() - 1) : t;
    }

    private static String shorten(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "... (shortened)";
    }

    private static String humanize(String method) {
        String s = method.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replace('_', ' ').trim();
        return s.isEmpty() ? method : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String duration(long ms) {
        if (ms < 1000) {
            return ms + " ms";
        }
        long sec = ms / 1000;
        if (sec < 60) {
            return String.format("%.1f s", ms / 1000.0);
        }
        return (sec / 60) + " min " + (sec % 60) + " s";
    }

    private static String time(long millis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault()).format(HUMAN);
    }

    private static String mask(String user) {
        if (user == null || user.length() < 6) {
            return user == null || user.isEmpty() ? "(not set)" : "******";
        }
        return user.substring(0, 2) + "******" + user.substring(user.length() - 2);
    }

    private static String hostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "(unknown)";
        }
    }

    private static String safeSeleniumVersion() {
        try {
            return new org.openqa.selenium.BuildInfo().getReleaseLabel();
        } catch (Throwable e) {
            return "(unknown)";
        }
    }

    private static String safeTestNgVersion() {
        try {
            return org.testng.internal.Version.getVersionString();
        } catch (Throwable e) {
            return "(unknown)";
        }
    }

    private static String esc(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&': b.append("&amp;"); break;
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '"': b.append("&quot;"); break;
                case '\'': b.append("&#39;"); break;
                default: b.append(c);
            }
        }
        return b.toString();
    }

    // ------------------------------------------------------------------
    // Page style and filter script (no external files, works offline)
    // ------------------------------------------------------------------

    private static final String CSS = """
        :root{--bg:#f4f5f7;--card:#fff;--ink:#1f2328;--mute:#656d76;--line:#d8dee4;
              --pass:#1a7f37;--passbg:#dafbe1;--fail:#cf222e;--failbg:#ffebe9;--skip:#9a6700;--skipbg:#fff8c5;--brand:#b53443}
        *{box-sizing:border-box}
        body{margin:0;background:var(--bg);color:var(--ink);font:14px/1.5 -apple-system,Segoe UI,Roboto,Helvetica,Arial,sans-serif}
        .wrap{max-width:1280px;margin:0 auto;padding:0 20px}
        header{background:var(--brand);color:#fff;padding:22px 0}
        .head{display:flex;justify-content:space-between;align-items:center;gap:16px;flex-wrap:wrap}
        h1{margin:0;font-size:24px}header p{margin:4px 0 0;opacity:.9}
        h2{margin:30px 0 10px;font-size:18px}
        .overall{font-weight:700;font-size:18px;padding:8px 22px;border-radius:999px;background:#fff}
        .overall.pass{color:var(--pass)}.overall.fail{color:var(--fail)}.overall.skip{color:var(--skip)}
        .cards{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:12px;margin-top:20px}
        .card{background:var(--card);border:1px solid var(--line);border-radius:8px;padding:14px 16px}
        .card span{display:block;color:var(--mute);font-size:12px;text-transform:uppercase;letter-spacing:.04em}
        .card b{font-size:26px}.card.pass b{color:var(--pass)}.card.fail b{color:var(--fail)}.card.skip b{color:var(--skip)}
        .bar{display:flex;height:10px;border-radius:999px;overflow:hidden;background:var(--line);margin-top:14px}
        .bar i.pass{background:var(--pass)}.bar i.fail{background:var(--fail)}.bar i.skip{background:#d4a72c}
        table{width:100%;border-collapse:collapse;background:var(--card);border:1px solid var(--line);border-radius:8px;overflow:hidden}
        th,td{padding:9px 12px;border-bottom:1px solid var(--line);text-align:left;vertical-align:top}
        .env th{width:220px;background:#f6f8fa;font-weight:600;color:var(--mute)}
        .tests thead th{background:#f6f8fa;font-size:12px;text-transform:uppercase;letter-spacing:.04em;color:var(--mute)}
        .tests tr.row.failed{background:#fffafa}
        .mono{font-family:ui-monospace,Consolas,Menlo,monospace;font-size:12.5px}
        .sub{color:var(--mute);font-size:12px;margin-top:2px;word-break:break-all}
        .title{font-weight:600}.data{max-width:200px;word-break:break-word}.nowrap{white-space:nowrap}
        .badge{display:inline-block;padding:2px 10px;border-radius:999px;font-size:12px;font-weight:700}
        .badge.passed{background:var(--passbg);color:var(--pass)}.badge.failed{background:var(--failbg);color:var(--fail)}
        .badge.skipped{background:var(--skipbg);color:var(--skip)}
        .ok{color:var(--pass)}
        .why{margin-bottom:6px}
        pre{margin:6px 0 0;padding:10px;background:#f6f8fa;border:1px solid var(--line);border-radius:6px;white-space:pre-wrap;
            word-break:break-word;font:12px/1.45 ui-monospace,Consolas,Menlo,monospace;max-height:340px;overflow:auto}
        pre.msg{background:var(--failbg);border-color:#ffcecb}
        details{margin-top:8px}summary{cursor:pointer;color:#0969da;font-size:13px}
        .shot{max-width:420px;border:1px solid var(--line);border-radius:6px;margin-top:8px;cursor:zoom-in}
        .shot.zoom{max-width:100%;cursor:zoom-out}
        .glance{list-style:none;margin:0;padding:0;background:var(--card);border:1px solid var(--line);border-radius:8px}
        .glance li{padding:10px 14px;border-bottom:1px solid var(--line)}.glance li:last-child{border:0}
        .glance a{color:var(--fail);text-decoration:none;display:block}.glance span{color:var(--mute);font-size:13px}
        .tools{display:flex;gap:8px;flex-wrap:wrap;margin-bottom:10px;align-items:center}
        .f{border:1px solid var(--line);background:var(--card);padding:6px 14px;border-radius:999px;cursor:pointer;font:inherit}
        .f.on{background:var(--ink);color:#fff;border-color:var(--ink)}
        #q{margin-left:auto;padding:7px 12px;border:1px solid var(--line);border-radius:6px;min-width:240px;font:inherit}
        .none{text-align:center;color:var(--mute);padding:30px}
        footer{color:var(--mute);font-size:12px;margin:26px 0 40px}
        @media (max-width:800px){.tests{display:block;overflow-x:auto}#q{margin-left:0;width:100%}}
        @media print{header{background:#fff;color:#000;border-bottom:2px solid #000}.tools{display:none}pre{max-height:none}.shot{max-width:300px}}
        """;

    private static final String JS = """
        (function(){
          var rows=[].slice.call(document.querySelectorAll('tr.row'));
          var cur='ALL', box=document.getElementById('q');
          function apply(){
            var t=(box.value||'').toLowerCase();
            rows.forEach(function(r){
              var ok=(cur==='ALL'||r.getAttribute('data-status')===cur)&&(!t||r.textContent.toLowerCase().indexOf(t)>-1);
              r.style.display=ok?'':'none';
            });
          }
          [].slice.call(document.querySelectorAll('.f')).forEach(function(b){
            b.addEventListener('click',function(){
              [].slice.call(document.querySelectorAll('.f')).forEach(function(x){x.classList.remove('on');});
              b.classList.add('on'); cur=b.getAttribute('data-f'); apply();
            });
          });
          box.addEventListener('input',apply);
        })();
        """;
}
