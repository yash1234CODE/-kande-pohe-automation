package com.kandepohe.pages;

import com.kandepohe.config.ConfigReader;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Keys;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.List;

/** Shared helpers for all page objects. */
public abstract class BasePage {

    protected final WebDriver driver;
    protected final WebDriverWait wait;

    protected BasePage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(ConfigReader.getInt("explicitWait")));
    }

    protected String baseUrl() {
        String url = ConfigReader.get("baseUrl");
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    protected WebElement visible(By by) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(by));
    }

    protected void click(By by) {
        WebElement el = wait.until(ExpectedConditions.elementToBeClickable(by));
        try {
            el.click();
        } catch (Exception e) {
            // element covered by something (toast, sticky header): fall back to a JS click
            ((JavascriptExecutor) driver).executeScript("arguments[0].click();", el);
        }
    }

    /** Clears the field (works with React inputs) and types the text. */
    protected void type(By by, String text) {
        WebElement el = visible(by);
        el.click();
        el.sendKeys(Keys.chord(Keys.CONTROL, "a"), Keys.DELETE);
        if (text != null && !text.isEmpty()) {
            el.sendKeys(text);
        }
    }

    protected String text(By by) {
        return visible(by).getText().trim();
    }

    protected boolean isDisplayed(By by) {
        List<WebElement> els = driver.findElements(by);
        for (WebElement el : els) {
            try {
                if (el.isDisplayed()) return true;
            } catch (Exception ignored) {
                // element went stale while checking
            }
        }
        return false;
    }

    public String currentUrl() {
        return driver.getCurrentUrl();
    }

    public boolean waitForUrlContains(String part) {
        try {
            return wait.until(ExpectedConditions.urlContains(part));
        } catch (TimeoutException e) {
            return false;
        }
    }
}
