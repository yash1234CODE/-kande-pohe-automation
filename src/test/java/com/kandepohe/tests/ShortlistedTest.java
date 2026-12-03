package com.kandepohe.tests;

import com.kandepohe.listeners.RunReport;
import com.kandepohe.pages.HeaderPage;
import com.kandepohe.pages.SearchPage;
import com.kandepohe.pages.ShortlistedPage;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

import java.time.Duration;

/**
 * Module: header "Shortlisted" link -> /shortlisted-profiles.
 * Every test starts from /search and uses the header, like a user would.
 * Safe by design: it never removes a shortlist, never sends or cancels an interest. It only reads and opens a profile.
 */
public class ShortlistedTest extends LoggedInBaseTest {

    private HeaderPage header;
    private ShortlistedPage page;

    @BeforeMethod(alwaysRun = true)
    public void goToShortlisted() {
        new SearchPage(driver()).open();
        header = new HeaderPage(driver()).waitForHeader();
        header.clickShortlisted();
        new WebDriverWait(driver(), Duration.ofSeconds(15)).until(ExpectedConditions.urlContains("/shortlisted-profiles"));
        page = new ShortlistedPage(driver()).waitUntilLoaded();
    }

    @Test(priority = 1, description = "TC_SHORT_001 - the header Shortlisted link opens the Shortlisted page")
    public void shortlisted_opensFromHeader() {
        Assert.assertTrue(page.isOnPage(), "Did not open /shortlisted-profiles. Now at: " + driver().getCurrentUrl());
        String url = driver().getCurrentUrl();
        Assert.assertFalse(url.contains("login=true") || url.contains("/login"), "Shortlisted sent the user to login");
    }

    @Test(priority = 2, description = "TC_SHORT_002 - the page shows a Total number and either profile cards or 'No shortlisted profiles found.'")
    public void shortlisted_totalAndListAgree() {
        int total = page.total();
        int cards = page.cardCount();
        RunReport.log(">>> Shortlisted: total=" + total + ", cards on this page=" + cards);
        Assert.assertTrue(total >= 0, "The Total value is not a number");
        if (total == 0) {
            Assert.assertTrue(page.hasEmptyMessage(), "Total is 0 but 'No shortlisted profiles found.' is not shown");
            Assert.assertEquals(cards, 0, "Total is 0 but cards are shown");
        } else {
            Assert.assertTrue(cards > 0, "Total is " + total + " but no cards are shown");
            Assert.assertTrue(cards <= total, "More cards (" + cards + ") than the Total (" + total + ")");
        }
    }

    @Test(priority = 3, description = "TC_SHORT_003 - the number on the header Shortlisted link matches the Total")
    public void shortlisted_headerBadgeMatchesTotal() {
        int total = page.total();
        if (total <= 0) {
            throw new SkipException("Nothing is shortlisted on this account, so the header shows no number");
        }
        Assert.assertEquals(header.shortlistedBadge(), total, "Header badge and page Total differ");
    }

    @Test(priority = 4, description = "TC_SHORT_004 - the first card shows name, details and an interest control")
    public void shortlisted_cardHasDetails() {
        if (page.cardCount() == 0) {
            throw new SkipException("No shortlisted profiles on this account");
        }
        Assert.assertFalse(page.firstName().isEmpty(), "First card has no name");
        SoftAssert sa = new SoftAssert();
        for (String label : new String[] {"Personal Details", "Marital Status", "Religion Community",
                "Education", "Profession", "Current Location"}) {
            sa.assertTrue(page.firstCardHasLabel(label), "First card has no '" + label + "' row");
        }
        sa.assertEquals(page.cardsWithoutInterestControl(), 0,
            "Some cards have no Send Interest / Cancel Interest / Connected control");
        sa.assertAll();
    }

    @Test(priority = 5, description = "TC_SHORT_005 - View Profile on the first card opens that member's profile")
    public void shortlisted_viewProfileOpensProfile() {
        if (page.cardCount() == 0) {
            throw new SkipException("No shortlisted profiles on this account");
        }
        page.clickFirstViewProfile();
        new WebDriverWait(driver(), Duration.ofSeconds(15)).until(d -> d.getCurrentUrl().matches(".*/profile/\\d+.*"));
        Assert.assertTrue(driver().getCurrentUrl().matches(".*/profile/\\d+.*"),
            "View Profile did not open a member profile. Now at: " + driver().getCurrentUrl());
    }

    @Test(priority = 6, description = "TC_SHORT_006 - reloading the Shortlisted page keeps the user logged in")
    public void shortlisted_reloadKeepsSession() {
        driver().navigate().refresh();
        ShortlistedPage again = new ShortlistedPage(driver()).waitUntilLoaded();
        Assert.assertTrue(again.isOnPage(), "Reload left the page. Now at: " + driver().getCurrentUrl());
    }
}
