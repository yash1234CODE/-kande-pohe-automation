package com.kandepohe.api;

import com.kandepohe.config.ConfigReader;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/**
 * Load test with at most 20 users from load-users.csv.
 * Each user logs in once by OTP, then repeats: home page -> wait -> search -> wait.
 * It changes no profile data. load.memberCalls=true adds logged-in reads. It does send one OTP request per user.
 */
public class LoadTest {

    private static final int MAX_USERS = 20;
    private static final String[] NAMES = {"Send OTP", "Verify OTP", "Home page", "Search",
        "My profile", "Shortlist", "Interests received", "Badge counts", "Unread count"};
    private static final String[][] MEMBER_CALLS = {
        {"My profile", "/api/v1/profile/profile"},
        {"Shortlist", "/api/v1/shortlist"},
        {"Interests received", "/api/v1/interests/received"},
        {"Badge counts", "/api/v1/user/badge-counts"},
        {"Unread count", "/api/v1/notifications/unread-count"}};

    private final Map<String, List<Long>> times = new ConcurrentHashMap<>();
    private final Map<String, List<String>> errors = new ConcurrentHashMap<>();

    @Test
    public void twentyUsers() throws Exception {
        if (!ConfigReader.getBool("load.confirmed")) {
            Assert.fail("Load test not started. load-users.csv holds real mobile numbers: this run sends each one "
                    + "an OTP request and logs in to that account. Set load.confirmed=true in config.properties "
                    + "only if you have permission for these accounts and this server.");
        }
        List<String> mobiles = readUsers();
        int users = Math.min(Math.min(number("load.users", MAX_USERS), MAX_USERS), mobiles.size());
        int ramp = number("load.rampSeconds", 60);
        int duration = number("load.durationSeconds", 300);
        int think = number("load.thinkMillis", 2000);
        String otp = ConfigReader.get("api.otp");
        Assert.assertTrue(users > 0 && !otp.isEmpty(), "Need users in load-users.csv and api.otp");
        for (String n : NAMES) {
            times.put(n, Collections.synchronizedList(new ArrayList<>()));
            errors.put(n, Collections.synchronizedList(new ArrayList<>()));
        }

        System.out.println(">>> Load: " + users + " users, ramp " + ramp + "s, duration " + duration + "s, "
                + ApiClient.baseUrl());
        long start = System.currentTimeMillis();
        long end = start + duration * 1000L;
        ExecutorService pool = Executors.newFixedThreadPool(users);
        for (int i = 0; i < users; i++) {
            String mobile = mobiles.get(i);
            long delay = ramp * 1000L * i / users;
            pool.submit(() -> user(mobile, otp, delay, end, think));
        }
        pool.shutdown();
        if (!pool.awaitTermination(duration + 120L, TimeUnit.SECONDS)) {
            pool.shutdownNow();
        }
        finish(users, ramp, duration, (System.currentTimeMillis() - start) / 1000.0);
    }

    private Void user(String mobile, String otp, long delay, long end, int think) throws InterruptedException {
        Thread.sleep(delay);
        if (System.currentTimeMillis() >= end) {
            return null;
        }
        ApiClient c = new ApiClient();
        // A failed login is counted; the user still loads the public pages.
        if (note("Send OTP", c.sendOtp(mobile), false)) {
            note("Verify OTP", c.verifyOtp(mobile, otp), true);
        }
        while (System.currentTimeMillis() < end) {
            note("Home page", c.home(), false);
            Thread.sleep(think);
            note("Search", c.search(ThreadLocalRandom.current().nextInt(1, 11), 20), false);
            Thread.sleep(think);
            if (ConfigReader.getBool("load.memberCalls") && c.loggedIn()) {
                for (String[] call : MEMBER_CALLS) {
                    note(call[0], c.get(call[1]), false);
                    Thread.sleep(think);
                }
            }
        }
        return null;
    }

    private boolean note(String name, ApiClient.Result r, boolean needsToken) {
        times.get(name).add(r.millis);
        boolean ok = r.ok() && (!needsToken || r.hasToken());
        if (!ok) {
            // Only the status is stored: response bodies could contain member data.
            errors.get(name).add(r.status == 0 ? "no response" : r.ok() ? "no token" : "HTTP " + r.status);
        }
        return ok;
    }

    private void finish(int users, int ramp, int duration, double seconds) {
        int maxP95 = number("load.maxP95Millis", 5000);
        int maxErrorPct = number("load.maxErrorPercent", 5);
        List<String[]> rows = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        int total = 0;
        for (String n : NAMES) {
            List<Long> t = new ArrayList<>(times.get(n));
            Collections.sort(t);
            List<String> e = new ArrayList<>(errors.get(n));
            total += t.size();
            if (t.isEmpty() && !ConfigReader.getBool("load.memberCalls") && isMemberCall(n)) {
                continue;
            }
            if (t.isEmpty()) {
                rows.add(new String[] {n, "0", "0", "-", "-", "-", "-", "-", "-", "-", "SKIPPED", "Never called"});
                problems.add(n + " was never called");
                continue;
            }
            double errorPct = 100.0 * e.size() / t.size();
            long p95 = percentile(t, 95);
            boolean pass = errorPct <= maxErrorPct && p95 <= maxP95;
            if (!pass) {
                problems.add(n);
            }
            rows.add(new String[] {n, String.valueOf(t.size()), String.valueOf(e.size()),
                    String.format("%.1f", errorPct),
                    String.valueOf(Math.round(t.stream().mapToLong(Long::longValue).average().orElse(0))),
                    String.valueOf(t.get(0)), String.valueOf(percentile(t, 90)), String.valueOf(p95),
                    String.valueOf(t.get(t.size() - 1)), String.format("%.2f", t.size() / seconds),
                    pass ? "PASSED" : "FAILED",
                    e.stream().distinct().reduce((a, b) -> a + "; " + b).orElse("")});
        }
        List<String[]> info = new ArrayList<>();
        info.add(new String[] {"Overall", problems.isEmpty() ? "PASSED" : "FAILED: " + String.join(", ", problems)});
        info.add(new String[] {"Users / ramp / duration", users + " / " + ramp + "s / " + duration + "s"});
        info.add(new String[] {"Total requests", String.valueOf(total)});
        info.add(new String[] {"Actual run time", String.format("%.0f s", seconds)});
        info.add(new String[] {"Pass limits", "p95 <= " + maxP95 + " ms, errors <= " + maxErrorPct + "%"});
        HtmlReport.write("load", "Kande Pohe - Load Test Report", info,
                new String[] {"Request", "Samples", "Errors", "Error %", "Avg ms", "Min ms", "p90 ms", "p95 ms",
                        "Max ms", "Req/s", "Result", "Error types"}, rows);
        Assert.assertTrue(problems.isEmpty(), "Load limits not met: " + problems);
    }

    private static boolean isMemberCall(String name) {
        for (String[] call : MEMBER_CALLS) {
            if (call[0].equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static long percentile(List<Long> sorted, int p) {
        return sorted.get(Math.max(0, (int) Math.ceil(p / 100.0 * sorted.size()) - 1));
    }

    private static int number(String key, int fallback) {
        String v = ConfigReader.get(key);
        return v.isEmpty() ? fallback : Integer.parseInt(v);
    }

    private static List<String> readUsers() throws IOException {
        InputStream in = LoadTest.class.getClassLoader().getResourceAsStream("load-users.csv");
        Assert.assertNotNull(in, "src/test/resources/load-users.csv not found");
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            List<String> out = new ArrayList<>();
            r.lines().map(String::trim).filter(l -> l.matches("\\d{10}")).distinct().forEach(out::add);
            return out;
        }
    }
}
