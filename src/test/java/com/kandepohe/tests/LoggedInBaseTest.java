package com.kandepohe.tests;

import com.kandepohe.base.DriverFactory;
import com.kandepohe.config.ConfigReader;
import com.kandepohe.pages.LoginPage;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.testng.SkipException;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * Opens ONE browser and logs in ONCE for the whole class.
 * The site itself sends a completed profile to /search after login. Every test then reuses this browser.
 */
public abstract class LoggedInBaseTest {

    @BeforeClass(alwaysRun = true)
    public void loginOnce() {
        if (!shouldRun()) {
            throw new SkipException(skipReason());   // skips the whole class before any browser opens
        }
        String user = ConfigReader.get("login.user");
        String pass = ConfigReader.get("login.password");
        if (user.isEmpty() || pass.isEmpty()) {
            throw new IllegalStateException("Set login.user and login.password in config.properties");
        }

        WebDriver driver = DriverFactory.init();
        try {
            System.out.println(">>> Opening login popup");
            LoginPage login = new LoginPage(driver).open();

            System.out.println(">>> Entering mobile and password (once) and clicking LOGIN");
            login.login(user, pass);

            if (!login.waitForLoggedIn()) {
                String err = login.getErrorText();
                throw new IllegalStateException("Login did not complete"
                        + (err.isEmpty() ? "" : ". Site says: " + err));
            }
            System.out.println(">>> Logged in. Now at: " + driver.getCurrentUrl());

            if (driver.getCurrentUrl().contains("/profile-setup")) {
                throw new IllegalStateException(
                        "This account has not completed its profile, so the site does not allow /search");
            }
        } catch (RuntimeException e) {
            System.out.println(">>> LOGIN STEP FAILED at URL: " + safeUrl(driver));
            System.out.println(">>> Reason: " + e.getMessage());
            saveScreenshot(driver, "target/login-failure.png");
            throw e;
        }
    }

    /** A test class can return false to be skipped before any browser opens (used by the dashboard fallback). */
    protected boolean shouldRun() {
        return true;
    }

    protected String skipReason() {
        return "Skipped";
    }

    @AfterClass(alwaysRun = true)
    public void quitBrowser() {
        DriverFactory.quit();
    }

    /**
     * Returns the logged-in browser. If the window was closed or Chrome crashed,
     * it opens a new one and logs in again so the remaining tests can still run.
     */
    protected WebDriver driver() {
        WebDriver driver = DriverFactory.get();
        if (driver != null) {
            try {
                driver.getWindowHandle(); // throws if the browser is gone
                return driver;
            } catch (Exception gone) {
                System.out.println(">>> Browser was closed or crashed. Reopening and logging in again...");
                DriverFactory.quit();
            }
        }
        loginOnce();
        return DriverFactory.get();
    }

    private static String safeUrl(WebDriver driver) {
        try {
            return driver.getCurrentUrl();
        } catch (Exception e) {
            return "(browser closed)";
        }
    }

    private static void saveScreenshot(WebDriver driver, String path) {
        try {
            File src = ((TakesScreenshot) driver).getScreenshotAs(OutputType.FILE);
            File dest = new File(path);
            dest.getParentFile().mkdirs();
            Files.copy(src.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
            System.out.println(">>> Screenshot saved: " + dest.getAbsolutePath());
        } catch (Exception ignored) {
            // browser already gone
        }
    }
}
