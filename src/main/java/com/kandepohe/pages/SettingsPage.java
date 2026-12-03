package com.kandepohe.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;

import java.util.List;

/**
 * The /settings page (src/pages/Settings.tsx), Privacy Settings. Premium members see 3 tabs of radio options;
 * free members see a "Premium Required" pop-up. These helpers never press SAVE.
 */
public class SettingsPage extends BasePage {

    public static final String PHONE = "Phone Number Privacy";
    public static final String PHOTO = "Photo Privacy";
    public static final String VISITOR = "Visitor Settings";

    private final By premiumPopup = By.xpath("//h3[normalize-space()='Premium Required']");
    private final By heading = By.xpath("//h2[normalize-space()='Privacy Settings']");
    private final By options = By.xpath("//div[contains(@class,'min-h-[300px]')]//label");
    private final By saveButton = By.xpath("//div[contains(@class,'min-h-[300px]')]//button[normalize-space()='SAVE']");

    public SettingsPage(WebDriver driver) {
        super(driver);
    }

    public boolean isOnPage() {
        return currentUrl().contains("/settings");
    }

    public boolean isPremiumPopupShown() {
        return isDisplayed(premiumPopup);
    }

    public boolean waitForPremiumPopup() {
        try {
            visible(premiumPopup);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public void clickUpgradeNow() {
        click(By.xpath("//button[normalize-space()='Upgrade Now']"));
    }

    public void clickGoBack() {
        click(By.xpath("//button[normalize-space()='Go Back']"));
    }

    public boolean isHeadingShown() {
        return isDisplayed(heading);
    }

    // ---- tabs ----

    private By tab(String label) {
        return By.xpath("//button[normalize-space()='" + label + "' and contains(@class,'font-bold')]");
    }

    public SettingsPage selectTab(String label) {
        click(tab(label));
        return this;
    }

    public boolean isTabActive(String label) {
        String cls = visible(tab(label)).getDomAttribute("class");
        return cls != null && cls.contains("bg-[#ff516a]");
    }

    // ---- radio options (labels; the real radio input is hidden) ----

    public int optionCount() {
        return driver.findElements(options).size();
    }

    public boolean isOptionSelected(int index) {
        List<WebElement> labels = driver.findElements(options);
        WebElement radio = labels.get(index).findElement(By.xpath(".//input[@type='radio']"));
        Object checked = ((JavascriptExecutor) driver).executeScript("return arguments[0].checked;", radio);
        return Boolean.TRUE.equals(checked);
    }

    /** Selects an option on the page only. It is saved only when SAVE is pressed, which these tests never do. */
    public void selectOption(int index) {
        driver.findElements(options).get(index).click();
    }

    public boolean hasSaveButton() {
        return isDisplayed(saveButton);
    }
}
