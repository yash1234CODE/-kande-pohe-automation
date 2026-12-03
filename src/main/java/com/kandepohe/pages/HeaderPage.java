package com.kandepohe.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/**
 * The logged-in top header (src/components/AuthNavbar.tsx), desktop layout.
 * The header menu is hidden below 768 px width, so the browser must be maximized (DriverFactory does this).
 */
public class HeaderPage extends BasePage {

    // avatar + first name + chevron that opens the dropdown
    private final By profileTrigger = By.xpath(
            "//header//nav//div[contains(@class,'group') and contains(@class,'cursor-pointer')]");
    private final By myProfileLink = By.xpath("//header//nav//a[@href='/profile/me' and normalize-space()='My Profile']");
    private final By inboxLink = By.xpath("//header//nav//a[@href='/inbox']");
    private final By shortlistedLink = By.xpath("//header//nav//a[@href='/shortlisted-profiles']");
    private final By settingLink = By.xpath("//header//nav//a[normalize-space()='Setting']");

    public HeaderPage(WebDriver driver) {
        super(driver);
    }

    /** Waits for the logged-in header to be on the page. */
    public HeaderPage waitForHeader() {
        visible(profileTrigger);
        return this;
    }

    /** Clicks the profile button in the header and waits for the dropdown to show. */
    public HeaderPage openProfileMenu() {
        click(profileTrigger);
        visible(myProfileLink);
        return this;
    }

    public boolean isProfileMenuOpen() {
        return isDisplayed(myProfileLink);
    }

    /** True when the dropdown has an entry with this exact text (My Profile, Dashboard, Logout, Setting, Help). */
    public boolean menuHasItem(String text) {
        return isDisplayed(By.xpath("//header//nav//div[contains(@class,'shadow-xl')]//*[self::a or self::button]"
                + "[normalize-space()='" + text + "']"));
    }

    public void clickMyProfile() {
        click(myProfileLink);
    }

    public void clickInbox() {
        click(inboxLink);
    }

    /** "Shortlisted" link in the header nav. */
    public void clickShortlisted() {
        click(shortlistedLink);
    }

    /** The red number on the Shortlisted link, or -1 when there is no badge. */
    public int shortlistedBadge() {
        for (org.openqa.selenium.WebElement el : driver.findElements(
                By.xpath("//header//nav//a[@href='/shortlisted-profiles']//span"))) {
            String t = el.getText().trim();
            if (t.matches("\\d+")) return Integer.parseInt(t);
        }
        return -1;
    }

    /** "Setting" entry of the profile menu (free users get an upgrade pop-up instead of the page). */
    public void clickSetting() {
        click(settingLink);
    }
}
