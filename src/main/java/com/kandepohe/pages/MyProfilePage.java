package com.kandepohe.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** The logged-in member's own profile, /profile/me (src/pages/ProfileDetails.tsx): 3 tabs, each with Edit sections. */
public class MyProfilePage extends BasePage {

    public static final String PERSONAL = "Personal Information";
    public static final String PARTNER = "Partner Preferences";
    public static final String CONTACT = "Contact Details";

    private final By nameHeading = By.xpath("//main//h1 | //h1");

    public MyProfilePage(WebDriver driver) {
        super(driver);
    }

    public MyProfilePage open() {
        driver.get(baseUrl() + "/profile/me");
        return waitUntilLoaded();
    }

    public boolean isOnPage() {
        return currentUrl().contains("/profile/me");
    }

    public MyProfilePage waitUntilLoaded() {
        visible(tab(PERSONAL));
        wait.until(d -> {
            try { return !d.findElement(nameHeading).getText().trim().isEmpty(); } catch (Exception e) { return false; }
        });
        return this;
    }

    public String memberName() {
        return text(nameHeading);
    }

    // ---- tabs ----

    private By tab(String label) {
        return By.xpath("//button[normalize-space()='" + label + "' and contains(@class,'font-bold')]");
    }

    public MyProfilePage selectTab(String label) {
        click(tab(label));
        return this;
    }

    public boolean isTabActive(String label) {
        String cls = visible(tab(label)).getDomAttribute("class");
        return cls != null && cls.contains("bg-[#ff4b82]");
    }

    // ---- sections ----

    private By sectionHeading(String name) {
        return By.xpath("//h4[normalize-space()='" + name + "']");
    }

    public boolean hasSection(String name) {
        try {
            visible(sectionHeading(name));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Value shown next to a label such as "Name" or "Date Of Birth" in the open tab. */
    public String valueOf(String label) {
        return text(By.xpath("//div[contains(@class,'w-[180px]') and normalize-space()='" + label + "']/following-sibling::div[1]"));
    }

    public boolean hasEditButton(String section) {
        return isDisplayed(editButton(section));
    }

    private By editButton(String section) {
        return By.xpath("//h4[normalize-space()='" + section + "']/ancestor::div[contains(@class,'justify-between')][1]"
                + "//button[normalize-space()='Edit']");
    }

    /** Opens the section's edit form. Nothing is saved. */
    public MyProfilePage clickEdit(String section) {
        click(editButton(section));
        return this;
    }

    /** The edit form shows the section name as a heading (h2 in Personal/Contact, h3 in Partner Preferences). */
    public boolean isEditFormOpen(String section) {
        try {
            wait.until(d -> isDisplayed(By.xpath("//*[(self::h2 or self::h3) and normalize-space()='" + section + "']")));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public boolean hasSaveAndCancel() {
        return isDisplayed(By.xpath("//button[normalize-space()='Save']"))
                && isDisplayed(By.xpath("//button[normalize-space()='Cancel']"));
    }

    /** Closes the edit form without saving. */
    public MyProfilePage clickCancel() {
        click(By.xpath("//button[normalize-space()='Cancel']"));
        return this;
    }
}
