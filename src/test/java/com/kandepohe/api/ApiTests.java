package com.kandepohe.api;

import com.kandepohe.config.ConfigReader;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.AfterClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * API tests built from the Kande-Pohe Postman collection. Only reads data; the only POSTs are login and search.
 * Login uses ONLY your own test account (login.user), never the numbers in load-users.csv.
 */
public class ApiTests {

    private final List<String[]> rows = new ArrayList<>();
    private final ApiClient client = new ApiClient();
    private static final long MAX_MS = 5000;

    private interface Check {
        ApiClient.Result run();
    }

    /** Runs one test case and records it for the report. */
    private void record(String id, String description, Check check) {
        ApiClient.Result[] last = new ApiClient.Result[1];
        try {
            last[0] = check.run();
            add(id, description, "PASSED", last[0], "");
        } catch (SkipException e) {
            add(id, description, "SKIPPED", null, e.getMessage());
            throw e;
        } catch (Failed e) {
            add(id, description, "FAILED", e.result, e.getMessage());
            Assert.fail(e.getMessage());
        }
    }

    private static final class Failed extends RuntimeException {
        final ApiClient.Result result;

        Failed(String message, ApiClient.Result result) {
            super(message);
            this.result = result;
        }
    }

    private static void expect(boolean condition, String message, ApiClient.Result r) {
        if (!condition) {
            // status 0 = never reached the server; the body then holds the reason
            throw new Failed(r.status == 0 ? "No response. " + r.body : message + " (HTTP " + r.status + ")", r);
        }
    }

    private static ApiClient.Result healthy(ApiClient.Result r) {
        expect(r.ok(), "Expected a 2xx status", r);
        expect(r.millis <= MAX_MS, "Slower than " + MAX_MS + " ms", r);
        return r;
    }

    private void add(String id, String description, String status, ApiClient.Result r, String note) {
        if (!id.startsWith("TC_")) {
            id = String.format("TC_API_%s_%03d", id, rows.size() + 1);
        }
        rows.add(new String[] {id, description, status,
                r == null ? "-" : String.valueOf(r.status), r == null ? "-" : String.valueOf(r.millis), note});
    }

    private static String account() {
        String user = ConfigReader.get("login.user");
        if (!user.matches("\\d{10}") || ConfigReader.get("api.otp").isEmpty()) {
            throw new SkipException("Set a 10-digit login.user and api.otp in config.properties");
        }
        return user;
    }

    @Test(priority = 1)
    public void homePage() {
        record("TC_API_001", "Home page responds", () -> healthy(client.home()));
    }

    @Test(priority = 2)
    public void searchReturnsData() {
        record("TC_API_002", "Search returns JSON", () -> {
            ApiClient.Result r = healthy(client.search(1, 20));
            expect(r.body.trim().startsWith("{") || r.body.trim().startsWith("["), "Body is not JSON", r);
            return r;
        });
    }

    @Test(priority = 3)
    public void searchPaging() {
        record("TC_API_003", "Search page 2 differs from page 1", () -> {
            String first = healthy(client.search(1, 5)).body;
            ApiClient.Result second = healthy(client.search(2, 5));
            expect(!first.equals(second.body), "Page 2 is identical to page 1", second);
            return second;
        });
    }

    @Test(priority = 4)
    public void searchInvalidPaging() {
        record("TC_API_004", "Search with page -1 does not crash the server", () -> {
            ApiClient.Result r = client.search(-1, 20);
            expect(r.status > 0 && r.status < 500, "Server error or no response", r);
            return r;
        });
    }

    @Test(priority = 5)
    public void searchHasMaritalStatus() {
        record("TC_API_005", "Search results include a marital status field", () -> {
            ApiClient.Result r = healthy(client.search(1, 20));
            expect(r.body.toLowerCase().matches("(?s).*\"[a-z_]*marital[a-z_]*\"\\s*:.*"),
                    "No marital status field in the public search response", r);
            return r;
        });
    }

    @Test(priority = 6)
    public void searchHidesSecrets() {
        record("TC_API_006", "Public search does not expose passwords, OTPs, mobiles or emails", () -> {
            ApiClient.Result r = healthy(client.search(1, 20));
            expect(!r.body.toLowerCase().matches(
                    "(?s).*\"(password|passwordhash|otp|mobile|mobileno|phone|email)\"\\s*:\\s*\"[^\"]+\".*"),
                    "A private field has a value in a public response", r);
            return r;
        });
    }

    @Test(priority = 7)
    public void wrongOtpRejected() {
        record("TC_API_007", "Wrong OTP is rejected", () -> {
            String user = account();
            healthy(client.sendOtp(user));
            String wrong = "0000".equals(ConfigReader.get("api.otp")) ? "1111" : "0000";
            ApiClient.Result r = new ApiClient().verifyOtp(user, wrong);
            expect(r.status >= 400 && r.status < 500 || r.ok() && !r.hasToken(), "Wrong OTP was not rejected", r);
            return r;
        });
    }

    @Test(priority = 8)
    public void otpLogin() {
        record("TC_API_008", "OTP login returns a token", () -> {
            String user = account();
            healthy(client.sendOtp(user));
            ApiClient.Result r = healthy(client.verifyOtp(user, ConfigReader.get("api.otp")));
            expect(r.hasToken(), "No token in the response", r);
            return r;
        });
    }

    // ---------- Public lists (dropdowns, content) ----------

    @DataProvider
    public Object[][] publicGets() {
        List<String> paths = new ArrayList<>();
        for (String name : ("education-level education-field working-with master-working-as annual-income "
                + "master-heights blood-group skin-tone body-type master-diet master-fm-status "
                + "family-affluence-level family-wealth-details property-details master-gotra raashi nakshtra gan "
                + "charan nadi hobbies interests favourite-reads favourite-cousines sports-fitn-activities "
                + "preferred-dress-style preferred-movies master-district religion profile-created-for "
                + "master-community master-community-sub mother-tongue countries marital-status "
                + "favourite-music tags").split(" ")) {
            paths.add("/api/v1/public/master/" + name);
        }
        paths.add("/api/v1/home/featured-members");
        paths.add("/api/v1/cms/TERMS_OF_USE_OR_SERVICE_AGREEMENT");
        paths.add("/api/v1/meta/sign-up");
        return rows(paths);
    }

    @Test(priority = 10, dataProvider = "publicGets")
    public void publicList(String path) {
        record("PUBLIC", "GET " + path, () -> healthy(client.get(path)));
    }

    // ---------- Logged-in member pages ----------

    private static final String[] MEMBER = {
        "/api/v1/profile/profile", "/api/v1/profile/upload-photos", "/api/v1/partner-preferences",
        "/api/v1/shortlist", "/api/v1/interests/received", "/api/v1/interests/sent",
        "/api/v1/interests/accepted", "/api/v1/notifications", "/api/v1/notifications/unread-count",
        "/api/v1/user/badge-counts", "/api/v1/chat/conversations?page=1&limit=20",
        "/api/v1/recommendations/daily", "/api/v1/recommendations/discover", "/api/v1/matches/perfect",
        "/api/v1/profile/visitors", "/api/v1/subscriptions/plans", "/api/v1/subscriptions/plans/my",
        "/api/v1/subscriptions/plans/history"};

    private static final String[] ADMIN = {
        "/api/v1/admin/dashboard", "/api/v1/admin/admins", "/api/v1/admin/users/all",
        "/api/v1/admin/subscriptions/users", "/api/v1/admin/profile-photos/pending",
        "/api/v1/admin/about-yourself/pending", "/api/v1/admin/master/tags",
        "/api/v1/admin/site-messages", "/api/v1/admin/sms-formats", "/api/v1/admin/email-formats"};

    private ApiClient member;

    /** Logs in once with your own account (password, so no SMS is sent). */
    private ApiClient member() {
        if (member == null) {
            String user = ConfigReader.get("login.user");
            String pass = ConfigReader.get("login.password");
            if (!user.matches("\\d{10}") || pass.isEmpty()) {
                throw new SkipException("Set login.user and login.password in config.properties");
            }
            member = new ApiClient();
            member.passwordLogin(user, pass);
        }
        if (!member.loggedIn()) {
            throw new SkipException("Password login failed, see the password login test case");
        }
        return member;
    }

    @Test(priority = 20)
    public void passwordLogin() {
        record("LOGIN", "Password login returns a token", () -> {
            String user = ConfigReader.get("login.user");
            if (!user.matches("\\d{10}")) {
                throw new SkipException("Set login.user in config.properties");
            }
            ApiClient c = new ApiClient();
            ApiClient.Result r = c.passwordLogin(user, ConfigReader.get("login.password"));
            expect(r.ok() && c.loggedIn(), "No token returned", r);
            member = c;
            return r;
        });
    }

    @DataProvider
    public Object[][] memberGets() {
        return rows(Arrays.asList(MEMBER));
    }

    @Test(priority = 21, dataProvider = "memberGets")
    public void memberPage(String path) {
        record("MEMBER", "GET " + path, () -> healthy(member().get(path)));
    }

    // ---------- Security: who is refused ----------

    @DataProvider
    public Object[][] protectedGets() {
        List<String> all = new ArrayList<>(Arrays.asList(MEMBER));
        all.addAll(Arrays.asList(ADMIN));
        return rows(all);
    }

    @Test(priority = 30, dataProvider = "protectedGets")
    public void refusedWithoutLogin(String path) {
        record("SEC-NOLOGIN", "Refused without login: GET " + path, () -> refused(new ApiClient().get(path)));
    }

    @DataProvider
    public Object[][] adminGets() {
        return rows(Arrays.asList(ADMIN));
    }

    @Test(priority = 31, dataProvider = "adminGets")
    public void adminRefusedForMember(String path) {
        record("SEC-MEMBER", "Normal member refused: GET " + path, () -> refused(member().get(path)));
    }

    private static ApiClient.Result refused(ApiClient.Result r) {
        // 404 is not accepted: it can mean a wrong path, which proves nothing about access control
        expect(r.status == 401 || r.status == 403, "Expected 401 or 403", r);
        return r;
    }

    // ---------- Search filters ----------

    @Test(priority = 40)
    public void maritalStatusFilter() {
        record("SEARCH", "Marital status filter returns only the chosen status", () -> {
            ApiClient.Result master = healthy(client.get("/api/v1/public/master/marital-status"));
            List<String> wrong = new ArrayList<>();
            int checked = 0;
            ApiClient.Result last = master;
            Matcher object = Pattern.compile("\\{[^{}]*\\}").matcher(master.body);
            while (object.find()) {
                Matcher id = Pattern.compile("\"[A-Za-z_]*(?:id|ID|Id)\"\\s*:\\s*\"?(\\d+)").matcher(object.group());
                Matcher name = Pattern.compile("\"(?:vName|name|Name)\"\\s*:\\s*\"([^\"]+)\"").matcher(object.group());
                if (!id.find() || !name.find()) {
                    continue;
                }
                last = healthy(client.search("{\"marital_status_id\":" + id.group(1) + ",\"page\":1,\"limit\":20}"));
                // Compares text values only; a numeric marital field cannot be matched to a name here
                Matcher value = Pattern.compile("(?i)\"[a-z_]*marital[a-z_]*\"\\s*:\\s*\"([^\"]+)\"").matcher(last.body);
                while (value.find()) {
                    checked++;
                    if (!value.group(1).equalsIgnoreCase(name.group(1))) {
                        wrong.add(name.group(1) + " search returned " + value.group(1));
                        break;
                    }
                }
            }
            expect(wrong.isEmpty(), String.join("; ", wrong), last);
            if (checked == 0) {
                throw new SkipException("Could not verify: no marital status names in the responses");
            }
            return last;
        });
    }

    @Test(priority = 41)
    public void filteredSearch() {
        record("SEARCH", "Search with looking_for and age range (from the collection)", () ->
                healthy(client.search("{\"looking_for\":\"Female\",\"age_from\":22,\"age_to\":58}")));
    }

    private static Object[][] rows(List<String> values) {
        return values.stream().map(v -> new Object[] {v}).toArray(Object[][]::new);
    }

    @AfterClass(alwaysRun = true)
    public void report() {
        List<String[]> info = new ArrayList<>();
        for (String s : new String[] {"PASSED", "FAILED", "SKIPPED"}) {
            info.add(new String[] {s, String.valueOf(rows.stream().filter(r -> r[2].equals(s)).count())});
        }
        HtmlReport.write("api", "Kande Pohe - API Test Report", info,
                new String[] {"ID", "Test case", "Result", "HTTP", "Time (ms)", "Note"}, rows);
    }
}
