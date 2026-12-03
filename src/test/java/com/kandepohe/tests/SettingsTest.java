package com.kandepohe.tests;

import com.kandepohe.config.ConfigReader;
import com.kandepohe.listeners.RunReport;
import com.kandepohe.pages.HeaderPage;
import com.kandepohe.pages.SearchPage;
import com.kandepohe.pages.SettingsPage;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.time.Duration;

/**
 * Module: profile menu -> Setting (Privacy Settings, /settings).
 * Free accounts get a "Premium Required" pop-up; premium accounts get the real page. Tests for the other kind skip themselves.
 * Safe by design: SAVE is NEVER pressed, so no privacy setting is changed (options are only clicked on screen).
 */
public class SettingsTest extends LoggedInBaseTest {

    private HeaderPage header;
    private SettingsPage settings;

    @BeforeMethod(alwaysRun = true)
    public void startFromSearchPage() {
        new SearchPage(driver()).open();
        header = new HeaderPage(driver()).waitForHeader();
        settings = new SettingsPage(driver());
    }

    /** profile menu -> Setting. Returns true when the Settings page opened, false when the upgrade pop-up appeared. */
    private boolean openSettingFromMenu() {
        header.openProfileMenu();
        header.clickSetting();
        try {
            new WebDriverWait(driver(), Duration.ofSeconds(8)).until(d -> settings.isOnPage() || settings.isPremiumPopupShown());
        } catch (Exception ignored) {
            // reported by the caller's assertion
        }
        return settings.isOnPage();
    }

    private void requirePremium() {
        if (!openSettingFromMenu()) {
            throw new SkipException("This account is free (Setting shows the upgrade pop-up), so the Privacy Settings page is not available");
        }
        Assert.assertTrue(settings.isHeadingShown(), "Privacy Settings heading is missing");
    }

    @Test(priority = 1, description = "TC_SET_001 - Setting in the profile menu opens Privacy Settings (premium) or the upgrade pop-up (free)")
    public void setting_behavesByPlan() {
        boolean page = openSettingFromMenu();
        boolean popup = settings.isPremiumPopupShown();
        RunReport.log(">>> Setting -> " + (page ? "Settings page (premium)" : popup ? "upgrade pop-up (free)" : "nothing"));
        Assert.assertTrue(page || popup, "Setting neither opened /settings nor showed the 'Premium Required' pop-up");
        if (!page) {
            settings.clickGoBack();
            Assert.assertFalse(settings.isPremiumPopupShown(), "Pop-up did not close after 'Go Back'");
        }
    }

    @Test(priority = 2, description = "TC_SET_002 - 'Upgrade Now' in the Setting pop-up opens the subscription plans (free accounts only)")
    public void setting_upgradeNowOpensPlans() {
        if (openSettingFromMenu()) {
            throw new SkipException("This account is premium, so there is no upgrade pop-up");
        }
        settings.clickUpgradeNow();
        new WebDriverWait(driver(), Duration.ofSeconds(15)).until(ExpectedConditions.urlContains("/subscription-plans"));
        Assert.assertTrue(driver().getCurrentUrl().contains("/subscription-plans"),
            "Upgrade Now did not open /subscription-plans. Now at: " + driver().getCurrentUrl());
    }

    @Test(priority = 3, description = "TC_SET_003 - opening /settings directly as a free account shows the 'Premium Required' pop-up")
    public void settings_directOpenBlockedForFree() {
        driver().get(ConfigReader.get("baseUrl").replaceAll("/$", "") + "/settings");
        if (!settings.isOnPage()) {
            throw new SkipException("/settings did not stay open: " + driver().getCurrentUrl());
        }
        if (!settings.waitForPremiumPopup()) {
            // premium account: the page itself must be there
            Assert.assertTrue(settings.isHeadingShown(), "/settings shows neither the pop-up nor the Privacy Settings heading");
            throw new SkipException("This account is premium, so /settings is not blocked");
        }
        Assert.assertTrue(settings.isPremiumPopupShown());
    }

    @Test(priority = 10, description = "TC_SET_010 - the three Privacy Settings tabs switch (premium accounts only)")
    public void settings_tabsSwitch() {
        requirePremium();
        for (String tab : new String[] {SettingsPage.PHOTO, SettingsPage.VISITOR, SettingsPage.PHONE}) {
            settings.selectTab(tab);
            Assert.assertTrue(settings.isTabActive(tab), "Tab '" + tab + "' did not become active");
        }
    }

    @Test(priority = 11, description = "TC_SET_011 - each tab has its radio options and a SAVE button (premium accounts only)")
    public void settings_optionsAndSaveShown() {
        requirePremium();
        Object[][] expected = {
            {SettingsPage.PHONE, 3}, {SettingsPage.PHOTO, 2}, {SettingsPage.VISITOR, 2}
        };
        for (Object[] row : expected) {
            settings.selectTab((String) row[0]);
            Assert.assertEquals(settings.optionCount(), row[1], "Wrong number of options on '" + row[0] + "'");
            Assert.assertTrue(settings.hasSaveButton(), "No SAVE button on '" + row[0] + "'");
        }
    }

    @Test(priority = 12, description = "TC_SET_012 - clicking another option selects it on screen, without saving (premium accounts only)")
    public void settings_optionCanBeSelected() {
        requirePremium();
        for (String tab : new String[] {SettingsPage.PHONE, SettingsPage.PHOTO, SettingsPage.VISITOR}) {
            settings.selectTab(tab);
            int before = settings.isOptionSelected(0) ? 0 : 1;
            int other = before == 0 ? 1 : 0;
            settings.selectOption(other);
            Assert.assertTrue(settings.isOptionSelected(other), "Option " + (other + 1) + " was not selected on '" + tab + "'");
            Assert.assertFalse(settings.isOptionSelected(before), "Previous option stayed selected on '" + tab + "'");
        }
        // SAVE is deliberately not pressed; a reload brings back the stored values
        driver().navigate().refresh();
    }
}
