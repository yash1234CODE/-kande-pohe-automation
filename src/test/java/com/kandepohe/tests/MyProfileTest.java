package com.kandepohe.tests;

import com.kandepohe.listeners.RunReport;
import com.kandepohe.pages.HeaderPage;
import com.kandepohe.pages.MyProfilePage;
import com.kandepohe.pages.SearchPage;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

import java.time.Duration;

/**
 * Module: the sections of My Profile (/profile/me): Personal Information, Partner Preferences, Contact Details.
 * Each test starts from /search and reaches the page with header profile button -> My Profile.
 * Safe by design: edit forms are only opened and then closed with Cancel. Save is never pressed, and the
 * Email / Phone "Edit" buttons (which start an OTP change) are never clicked.
 */
public class MyProfileTest extends LoggedInBaseTest {

    private MyProfilePage profile;

    @BeforeMethod(alwaysRun = true)
    public void openMyProfileFromHeader() {
        new SearchPage(driver()).open();
        HeaderPage header = new HeaderPage(driver()).waitForHeader();
        header.openProfileMenu();
        header.clickMyProfile();
        new WebDriverWait(driver(), Duration.ofSeconds(15)).until(ExpectedConditions.urlContains("/profile/me"));
        profile = new MyProfilePage(driver()).waitUntilLoaded();
    }

    @DataProvider(name = "tabs")
    public Object[][] tabs() {
        return new Object[][] { {MyProfilePage.PERSONAL}, {MyProfilePage.PARTNER}, {MyProfilePage.CONTACT} };
    }

    /** tab, section heading (as on the page), and whether it has an Edit button that is safe to open */
    @DataProvider(name = "sections")
    public Object[][] sections() {
        return new Object[][] {
            {MyProfilePage.PERSONAL, "About Me", true},
            {MyProfilePage.PERSONAL, "Basic information", true},
            {MyProfilePage.PERSONAL, "Educational & Occupational", true},
            {MyProfilePage.PERSONAL, "Lifestyle & Appearance", true},
            {MyProfilePage.PERSONAL, "Family", true},
            {MyProfilePage.PERSONAL, "Horoscope Details", true},
            {MyProfilePage.PERSONAL, "Hobby/Interest", true},
            {MyProfilePage.PARTNER, "My Preferences", true},
            {MyProfilePage.PARTNER, "Profession Preferences", true},
            {MyProfilePage.PARTNER, "Location Preferences", true},
            {MyProfilePage.PARTNER, "Family Preferences", true},
            {MyProfilePage.PARTNER, "Hobby/Interest Preferences", true},
            {MyProfilePage.PARTNER, "What I am looking for", true},
            {MyProfilePage.CONTACT, "Contact Detail", false},
            {MyProfilePage.CONTACT, "Permanent Address", true},
            {MyProfilePage.CONTACT, "Current Address", true}
        };
    }

    @Test(priority = 1, description = "TC_PROF_001 - My Profile opens from the header menu and shows the member's name")
    public void myProfile_opensAndShowsName() {
        Assert.assertTrue(profile.isOnPage(), "Not on /profile/me. Now at: " + driver().getCurrentUrl());
        RunReport.log(">>> My Profile name: " + profile.memberName());
        Assert.assertFalse(profile.memberName().isEmpty(), "Member name is empty");
    }

    @Test(priority = 2, description = "TC_PROF_002 - Personal Information is the tab open first")
    public void myProfile_personalTabIsDefault() {
        Assert.assertTrue(profile.isTabActive(MyProfilePage.PERSONAL), "Personal Information is not the active tab on opening");
    }

    @Test(priority = 3, dataProvider = "tabs", description = "TC_PROF_003 - the three profile tabs switch and become active")
    public void myProfile_tabsSwitch(String tab) {
        profile.selectTab(tab);
        Assert.assertTrue(profile.isTabActive(tab), "Tab '" + tab + "' did not become active");
    }

    @Test(priority = 4, dataProvider = "sections", description = "TC_PROF_004 - every section heading is shown in its tab")
    public void myProfile_sectionIsShown(String tab, String section, boolean editable) {
        profile.selectTab(tab);
        Assert.assertTrue(profile.hasSection(section), "Section '" + section + "' is missing in the '" + tab + "' tab");
    }

    @Test(priority = 5, description = "TC_PROF_005 - Basic information shows the member's name and date of birth")
    public void myProfile_basicInformationHasValues() {
        profile.selectTab(MyProfilePage.PERSONAL);
        SoftAssert sa = new SoftAssert();
        for (String label : new String[] {"Name", "Date Of Birth"}) {
            String v = profile.valueOf(label);
            sa.assertFalse(v.isEmpty() || v.equals("N/A"), "Basic information '" + label + "' is empty ('" + v + "')");
        }
        sa.assertAll();
    }

    @Test(priority = 6, dataProvider = "sections", description = "TC_PROF_006 - Edit opens the section's form with Save and Cancel, and Cancel closes it without saving")
    public void myProfile_editOpensAndCancels(String tab, String section, boolean editable) {
        if (!editable) {
            throw new org.testng.SkipException("'" + section + "' has no safe Edit form (its Edit buttons start an email/phone OTP change)");
        }
        profile.selectTab(tab);
        Assert.assertTrue(profile.hasEditButton(section), "No Edit button for '" + section + "'");
        profile.clickEdit(section);
        Assert.assertTrue(profile.isEditFormOpen(section), "Edit form for '" + section + "' did not open");
        Assert.assertTrue(profile.hasSaveAndCancel(), "Save/Cancel buttons are missing in the '" + section + "' form");
        profile.clickCancel();
        Assert.assertTrue(profile.hasSection(section), "'" + section + "' did not return to view mode after Cancel");
    }
}
