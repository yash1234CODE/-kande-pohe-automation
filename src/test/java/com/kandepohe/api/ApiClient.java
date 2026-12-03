package com.kandepohe.api;

import com.kandepohe.config.ConfigReader;

import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One API "user": its own cookies and token. Uses only the JDK, so no extra libraries are needed. */
public class ApiClient {

    private static final Pattern TOKEN = Pattern.compile("\"(?:token|accessToken)\"\\s*:\\s*\"([^\"]+)\"");

    private final HttpClient http = HttpClient.newBuilder()
            .cookieHandler(new CookieManager())
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private String token;

    /** Result of one call. status 0 means no response (timeout, connection refused...). */
    public static final class Result {
        public final int status;
        public final String body;
        public final long millis;

        Result(int status, String body, long millis) {
            this.status = status;
            this.body = body;
            this.millis = millis;
        }

        public boolean ok() {
            return status >= 200 && status < 300;
        }

        public boolean hasToken() {
            return TOKEN.matcher(body).find();
        }
    }

    public static String baseUrl() {
        String url = ConfigReader.get("api.baseUrl");
        if (url.isEmpty()) {
            url = ConfigReader.get("baseUrl");
        }
        return url.replaceAll("/+$", "");
    }

    /** Website address (home page, Origin header). API calls use baseUrl(). */
    public static String webUrl() {
        String url = ConfigReader.get("baseUrl");
        return (url.isEmpty() ? baseUrl() : url).replaceAll("/+$", "");
    }

    public Result home() {
        // -Dapi.webUrl overrides, used to try the scripts against a stand-in server
        String web = ConfigReader.get("api.webUrl");
        return send("GET", (web.isEmpty() ? webUrl() : web) + "/", null);
    }

    public Result get(String path) {
        return call("GET", path, null);
    }

    /** Password login (no SMS). Keeps the token for later calls. */
    public Result passwordLogin(String user, String password) {
        String p = password.replace("\\", "\\\\").replace("\"", "\\\"");
        return keepToken(call("POST", "/api/v1/auth/login",
                "{\"login\":\"" + user + "\",\"password\":\"" + p + "\"}"));
    }

    public boolean loggedIn() {
        return token != null;
    }

    public Result search(String json) {
        return call("POST", "/api/v1/public/search", json);
    }

    public Result sendOtp(String mobile) {
        return call("POST", "/api/v1/auth/login-otp/send", "{\"mobile\":\"" + mobile + "\"}");
    }

    /** Keeps the token for later calls when the server returns one. */
    public Result verifyOtp(String mobile, String otp) {
        return keepToken(call("POST", "/api/v1/auth/login-otp/verify",
                "{\"mobile\":\"" + mobile + "\",\"otp\":\"" + otp + "\"}"));
    }

    private Result keepToken(Result r) {
        Matcher m = TOKEN.matcher(r.body);
        if (r.ok() && m.find()) {
            token = m.group(1);
        }
        return r;
    }

    public Result search(int page, int limit) {
        return call("POST", "/api/v1/public/search", "{\"page\":" + page + ",\"limit\":" + limit + "}");
    }

    private Result call(String method, String path, String json) {
        return send(method, baseUrl() + path, json);
    }

    private Result send(String method, String url, String json) {
        long start = System.nanoTime();
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .header("Accept", "text/html,application/json,*/*")
                    .header("User-Agent", "Mozilla/5.0 KandePohe-ApiTest")
                    .header("Origin", webUrl())
                    .header("Referer", webUrl() + "/");
            if (token != null && url.startsWith(baseUrl())) {
                b.header("Authorization", "Bearer " + token);
            }
            if (json != null) {
                b.header("Content-Type", "application/json");
                b.method(method, HttpRequest.BodyPublishers.ofString(json));
            } else {
                b.method(method, HttpRequest.BodyPublishers.noBody());
            }
            HttpResponse<String> res = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
            return new Result(res.statusCode(), res.body(), (System.nanoTime() - start) / 1_000_000);
        } catch (IOException e) {
            return new Result(0, e.getClass().getSimpleName() + ": " + e.getMessage(),
                    (System.nanoTime() - start) / 1_000_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Result(0, "Interrupted", (System.nanoTime() - start) / 1_000_000);
        }
    }
}
