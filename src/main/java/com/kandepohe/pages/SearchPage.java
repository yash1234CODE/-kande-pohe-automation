package com.kandepohe.pages;

import com.kandepohe.config.ConfigReader;
import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

/** The /search page: text search + left filter panel. Filters auto-apply after a short debounce. */
public class SearchPage extends BasePage {

    // Matches src/pages/Search.tsx exactly
    private static final String BOX_XPATH =
            "//input[@placeholder='Search by name or district or city or state...']";

    private final By searchBox = By.xpath(BOX_XPATH);
    private final By searchButton = By.xpath(BOX_XPATH + "/following-sibling::button[normalize-space()='Search']");
    private final By loading = By.xpath("//div[normalize-space()='Loading members...']");
    private final By memberCards = By.xpath("//button[normalize-space()='View Profile']");
    private final By firstViewProfile = By.xpath("(//button[normalize-space()='View Profile'])[1]");
    private final By emptyMessage = By.xpath(
            "//div[starts-with(normalize-space(),'No members found') and not(.//div)]");
    private final By fetchError = By.xpath(
            "//div[contains(@class,'text-red-500') and contains(@class,'py-10')]");
    private final By membersFoundText = By.xpath("//p[contains(normalize-space(),'Members Found')]");
    private final By ageMin = By.xpath("(//aside//input[@type='number'])[1]");
    private final By ageMax = By.xpath("(//aside//input[@type='number'])[2]");
    private final By resetButton = By.xpath("//aside//button[normalize-space()='Reset']");

    public SearchPage(WebDriver driver) {
        super(driver);
    }

    /** Opens /search using the existing login session (token in localStorage), no password needed. */
    public SearchPage open() {
        driver.get(baseUrl() + ConfigReader.get("searchPath"));
        try {
            visible(searchBox);
        } catch (TimeoutException e) {
            System.out.println(">>> SEARCH BOX NOT FOUND. Page URL: " + driver.getCurrentUrl()
                    + " | Page title: " + driver.getTitle());
            throw e;
        }
        waitForResults();
        return this;
    }

    public boolean isOnSearchPage() {
        return currentUrl().contains("/search");
    }

    // ---- text search ----

    public SearchPage searchFor(String term) {
        type(searchBox, term);
        click(searchButton);
        waitForResults();
        return this;
    }

    public SearchPage searchWithEnter(String term) {
        type(searchBox, term);
        visible(searchBox).sendKeys(Keys.ENTER);
        waitForResults();
        return this;
    }

    public String getSearchText() {
        return visible(searchBox).getDomProperty("value");
    }

    // ---- filters ----

    public SearchPage setAgeRange(int min, int max) {
        setNumber(ageMin, min);
        setNumber(ageMax, max);
        waitForResults();
        return this;
    }

    public SearchPage selectMaritalStatus(String label) {
        click(By.xpath("//aside//label[normalize-space()='" + label + "']//input[@type='checkbox']"));
        waitForResults();
        return this;
    }

    public SearchPage resetFilters() {
        click(resetButton);
        waitForResults();
        return this;
    }

    public String getAgeMinValue() {
        return visible(ageMin).getDomProperty("value");
    }

    public String getAgeMaxValue() {
        return visible(ageMax).getDomProperty("value");
    }

    // ---- results ----

    public int memberCount() {
        return driver.findElements(memberCards).size();
    }

    public boolean hasEmptyMessage() {
        return isDisplayed(emptyMessage);
    }

    public String getEmptyMessage() {
        return text(emptyMessage);
    }

    public boolean hasError() {
        return isDisplayed(fetchError);
    }

    public boolean hasMembersFoundText() {
        return isDisplayed(membersFoundText);
    }

    public void openFirstProfile() {
        click(firstViewProfile);
    }

    // ---- helpers ----

    /**
     * Waits for the "Loading members..." state to appear (filters have a 500 ms debounce) and then
     * disappear, and for either member cards, the empty message or an error to be on screen.
     */
    private void waitForResults() {
        try {
            new WebDriverWait(driver, Duration.ofSeconds(2))
                    .until(ExpectedConditions.visibilityOfElementLocated(loading));
        } catch (TimeoutException ignored) {
            // loading finished too quickly to be seen
        }
        try {
            wait.until(ExpectedConditions.invisibilityOfElementLocated(loading));
            wait.until(d -> memberCount() > 0 || isDisplayed(emptyMessage) || isDisplayed(fetchError));
        } catch (TimeoutException e) {
            // Don't crash here: let the test's own assertion report what is (not) on the page.
            System.out.println(">>> Results area not recognised yet at " + driver.getCurrentUrl());
        }
    }

    /** Controlled number inputs: select all, type the value, then Tab to trigger the blur clamp. */
    private void setNumber(By by, int value) {
        WebElement el = visible(by);
        el.click();
        el.sendKeys(Keys.chord(Keys.CONTROL, "a"), String.valueOf(value));
        el.sendKeys(Keys.TAB);
    }
}
