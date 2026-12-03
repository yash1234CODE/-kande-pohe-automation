package com.kandepohe.pages;

import com.kandepohe.config.ConfigReader;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

/**
 * Login popup. On this site the login is a popup on the home page: /login redirects to /?login=true.
 * Locators match the site source (src/pages/Login.tsx): floating inputs with labels
 * "Email or Phone No" and "Password", and a submit button "LOGIN".
 * After a good login the site goes to /search (profile complete) or /profile-setup.
 */
public class LoginPage extends BasePage {

    // The login form = the form that contains the password box
    private static final String FORM = "//form[.//input[@type='password']]";

    private final By userBox = By.xpath(FORM + "//label[normalize-space()='Email or Phone No']/preceding-sibling::input");
    private final By passwordBox = By.xpath(FORM + "//label[normalize-space()='Password']/preceding-sibling::input");
    private final By loginButton = By.xpath(FORM + "//button[@type='submit']");
    private final By errorText = By.xpath("//*[contains(@class,'text-[#cc0000]')]//span");

    public LoginPage(WebDriver driver) {
        super(driver);
    }

    public LoginPage open() {
        driver.get(baseUrl() + ConfigReader.get("loginPath"));
        visible(passwordBox);
        return this;
    }

    public LoginPage enterUser(String user) {
        type(userBox, user);
        return this;
    }

    public LoginPage enterPassword(String password) {
        type(passwordBox, password);
        return this;
    }

    public void clickLogin() {
        click(loginButton);
    }

    public void login(String user, String password) {
        enterUser(user);
        enterPassword(password);
        clickLogin();
    }

    public boolean isLoginFormShown() {
        return isDisplayed(userBox) && isDisplayed(passwordBox) && isDisplayed(loginButton);
    }

    /** Error text shown in the popup ("Please enter your password", "Invalid ..."), or "" if none. */
    public String getErrorText() {
        return isDisplayed(errorText) ? driver.findElement(errorText).getText().trim() : "";
    }

    private static boolean isInsideSite(WebDriver d) {
        String url = d.getCurrentUrl();
        return url.contains("/search") || url.contains("/profile-setup") || url.contains("/dashboard")
                || url.contains("/partner-preferences") || url.contains("/subscription-plans");
    }

    /** Waits for the redirect after a successful login (login + onboarding check can take a few seconds). */
    public boolean waitForLoggedIn() {
        try {
            return new WebDriverWait(driver, Duration.ofSeconds(ConfigReader.getInt("explicitWait") + 15))
                    .until(LoginPage::isInsideSite);
        } catch (TimeoutException e) {
            return false;
        }
    }

    /** For negative tests: gives the app 5 seconds, then checks we were NOT sent into the site. */
    public boolean staysOnLoginPage() {
        try {
            new WebDriverWait(driver, Duration.ofSeconds(5)).until(LoginPage::isInsideSite);
            return false;
        } catch (TimeoutException e) {
            return true;
        }
    }

    /** True if the site saved its login token (localStorage key "token"). */
    public boolean hasTokenInLocalStorage() {
        Object result = ((JavascriptExecutor) driver).executeScript("return localStorage.getItem('token');");
        return result != null && !result.toString().isEmpty();
    }
}
