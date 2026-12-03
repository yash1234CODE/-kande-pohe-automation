package com.kandepohe.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Writes a self-contained HTML report plus a CSV of the main table. */
final class HtmlReport {

    private HtmlReport() { }

    static void write(String folder, String title, List<String[]> info, String[] head, List<String[]> rows) {
        List<String[]> env = new ArrayList<>(info);
        env.add(new String[] {"Server", ApiClient.baseUrl()});
        env.add(new String[] {"Report time", LocalDateTime.now().toString().replace('T', ' ')});
        env.add(new String[] {"Java", System.getProperty("java.version")});
        env.add(new String[] {"Operating system", System.getProperty("os.name")});

        StringBuilder h = new StringBuilder("<!doctype html><meta charset='utf-8'><title>").append(esc(title))
                .append("</title><style>body{font:14px Arial;margin:24px}table{border-collapse:collapse;margin:12px 0}")
                .append("td,th{border:1px solid #ccc;padding:6px 10px;text-align:left}th{background:#f2f2f2}")
                .append(".PASSED{color:#087f23;font-weight:bold}.FAILED{color:#c62828;font-weight:bold}")
                .append(".SKIPPED{color:#a66300;font-weight:bold}</style><h1>").append(esc(title))
                .append("</h1><table>");
        for (String[] e : env) {
            h.append("<tr><th>").append(esc(e[0])).append("</th><td>").append(esc(e[1])).append("</td></tr>");
        }
        h.append("</table><table><tr>");
        for (String c : head) {
            h.append("<th>").append(esc(c)).append("</th>");
        }
        h.append("</tr>");
        StringBuilder csv = new StringBuilder(csvLine(head));
        for (String[] row : rows) {
            h.append("<tr>");
            for (String c : row) {
                h.append("<td class='").append(c.matches("PASSED|FAILED|SKIPPED") ? c : "").append("'>")
                        .append(esc(c)).append("</td>");
            }
            h.append("</tr>");
            csv.append(csvLine(row));
        }
        h.append("</table>");

        try {
            Path dir = Paths.get("test-reports", folder);
            Files.createDirectories(dir);
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            Files.write(dir.resolve("latest-report.html"), h.toString().getBytes(StandardCharsets.UTF_8));
            Files.write(dir.resolve("report_" + stamp + ".html"), h.toString().getBytes(StandardCharsets.UTF_8));
            Files.write(dir.resolve("report_" + stamp + ".csv"), csv.toString().getBytes(StandardCharsets.UTF_8));
            System.out.println(">>> Report: " + dir.resolve("latest-report.html").toAbsolutePath());
        } catch (IOException e) {
            throw new IllegalStateException("Could not write the report", e);
        }
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "&#39;");
    }

    private static String csvLine(String[] cells) {
        StringBuilder b = new StringBuilder();
        for (String c : cells) {
            b.append(b.length() == 0 ? "" : ",").append('"').append(c.replace("\"", "\"\"")).append('"');
        }
        return b.append("\r\n").toString();
    }
}
