package com.kandepohe.tests;

import com.kandepohe.listeners.RunReport;
import com.kandepohe.pages.HeaderPage;
import com.kandepohe.pages.InboxPage;
import com.kandepohe.pages.SearchPage;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

import java.time.Duration;

/**
 * NEXT MODULE after Home + Search:  header "profile" button -> My Profile -> Inbox.
 *
 * Same style as SearchTest: extends LoggedInBaseTest (one browser, login once for this class), and every test
 * starts from the /search page, exactly like a user continuing from search.
 *
 * Safe by design: it never sends/accepts/declines an interest, never sends a chat message and never clicks Logout.
 * Locators come from AuthNavbar.tsx, ProfileDetails.tsx and Inbox.tsx of the UI zip.
 */
public class ProfileInboxTest extends LoggedInBaseTest {

    private static final String[] ERROR_PHRASES = {
        "Failed to fetch", "Network error", "Something went wrong",
        "Page not found", "Internal Server Error", "Cannot GET"
    };

    private HeaderPage header;

    @BeforeMethod(alwaysRun = true)
    public void startFromSearchPage() {
        new SearchPage(driver()).open();
        header = new HeaderPage(driver()).waitForHeader();
    }

    @DataProvider(name = "tabs")
    public Object[][] tabs() {
        return new Object[][] { {"All"}, {"Accepted"}, {"Not Interested"} };
    }

    @DataProvider(name = "sidebars")
    public Object[][] sidebars() {
        return new Object[][] { {InboxPage.RECEIVED}, {InboxPage.SENT} };
    }

    // ------------------------------------------------------------------
    // Header profile button -> My Profile
    // ------------------------------------------------------------------

    @Test(priority = 1, description = "TC_INBOX_001 - clicking the profile button in the header opens the menu")
    public void profileButton_opensMenu() {
        header.openProfileMenu();
        Assert.assertTrue(header.isProfileMenuOpen(), "Profile menu did not open");
        SoftAssert sa = new SoftAssert();
        for (String item : new String[] {"My Profile", "Dashboard", "Logout", "Setting", "Help"}) {
            sa.assertTrue(header.menuHasItem(item), "Profile menu has no '" + item + "' entry");
        }
        sa.assertAll();
    }

    @Test(priority = 2, description = "TC_INBOX_002 - 'My Profile' in the menu opens /profile/me and shows the member's name")
    public void myProfile_opensProfilePage() {
        openMyProfile();
        Assert.assertTrue(driver().getCurrentUrl().contains("/profile/me"),
            "My Profile did not open /profile/me. Now at: " + driver().getCurrentUrl());
        Assert.assertFalse(isLoginRedirect(), "My Profile sent the user to login");

        WebElement h1 = new WebDriverWait(driver(), Duration.ofSeconds(20))
            .until(ExpectedConditions.visibilityOfElementLocated(By.xpath("//h1")));
        waitForText(h1);
        String name = h1.getText().trim();
        RunReport.log(">>> My Profile name: " + name);
        Assert.assertFalse(name.isEmpty(), "My Profile page did not show the member's name");
        assertNoErrorText("My Profile");
    }

    // ------------------------------------------------------------------
    // My Profile -> Inbox (header link)
    // ------------------------------------------------------------------

    @Test(priority = 3, description = "TC_INBOX_003 - from My Profile, the header Inbox link opens the Inbox page")
    public void inbox_opensFromHeaderAfterMyProfile() {
        InboxPage inbox = goToInboxViaMyProfile();
        Assert.assertTrue(inbox.isOnInboxPage(), "Did not land on /inbox. Now at: " + driver().getCurrentUrl());
        Assert.assertFalse(isLoginRedirect(), "Inbox sent the user to login");
        assertNoErrorText("Inbox");
    }

    @Test(priority = 4, dataProvider = "sidebars", description = "TC_INBOX_004 - Received Interests / Sent Interests buttons switch the list")
    public void inbox_sidebarSwitches(String label) {
        InboxPage inbox = goToInboxViaMyProfile();
        inbox.selectSidebar(label);
        Assert.assertTrue(inbox.isSidebarActive(label), "'" + label + "' did not become the active sidebar button");
        assertNoErrorText("Inbox (" + label + ")");
    }

    @Test(priority = 5, dataProvider = "tabs", description = "TC_INBOX_005 - the All / Accepted / Not Interested tabs switch and become active")
    public void inbox_tabsSwitch(String tab) {
        InboxPage inbox = goToInboxViaMyProfile();
        inbox.selectTab(tab);
        Assert.assertTrue(inbox.isTabActive(tab), "Tab '" + tab + "' did not become active");
    }

    @Test(priority = 6, description = "TC_INBOX_006 - every sidebar + tab combination shows interest cards or its 'no interests' message")
    public void inbox_listShowsCardsOrEmptyMessage() {
        InboxPage inbox = goToInboxViaMyProfile();
        SoftAssert sa = new SoftAssert();
        for (String side : new String[] {InboxPage.RECEIVED, InboxPage.SENT}) {
            inbox.selectSidebar(side);
            for (String tab : new String[] {"All", "Accepted", "Not Interested"}) {
                inbox.selectTab(tab);
                int cards = inbox.interestCount();
                boolean empty = inbox.hasEmptyMessage();
                RunReport.log(">>> Inbox [" + side + " / " + tab + "]: " + cards + " card(s), empty message: " + empty);
                sa.assertTrue(cards > 0 || empty,
                    side + " / " + tab + " shows neither interest cards nor the 'There are no ... interests found.' message");
            }
        }
        sa.assertAll();
    }

    @Test(priority = 7, description = "TC_INBOX_007 - the Messages panel shows a search box and the All / Unread filter")
    public void inbox_messagesPanel() {
        InboxPage inbox = goToInboxViaMyProfile();
        if (!inbox.isMessagesPanelShown()) {
            throw new SkipException("The Messages panel is only shown at 1024 px width or more");
        }
        Assert.assertTrue(inbox.isChatSearchShown(), "Messages search box is missing");
        inbox.selectChatFilter("Unread");
        Assert.assertTrue(inbox.isChatFilterActive("Unread"), "'Unread' filter did not become active");
        inbox.selectChatFilter("All");
        Assert.assertTrue(inbox.isChatFilterActive("All"), "'All' filter did not become active");
    }

    @Test(priority = 8, description = "TC_INBOX_008 - reloading the Inbox keeps the user logged in")
    public void inbox_reloadKeepsSession() {
        goToInboxViaMyProfile();
        driver().navigate().refresh();
        InboxPage inbox = new InboxPage(driver()).waitUntilLoaded();
        Assert.assertTrue(inbox.isOnInboxPage(), "Reload left the inbox. Now at: " + driver().getCurrentUrl());
        Assert.assertFalse(isLoginRedirect(), "Reload logged the user out");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /** header profile button -> My Profile, waits for the URL. */
    private void openMyProfile() {
        header.openProfileMenu();
        header.clickMyProfile();
        new WebDriverWait(driver(), Duration.ofSeconds(15)).until(ExpectedConditions.urlContains("/profile/me"));
    }

    /** The full flow asked for: header profile button -> My Profile -> header Inbox link. */
    private InboxPage goToInboxViaMyProfile() {
        openMyProfile();
        new HeaderPage(driver()).waitForHeader().clickInbox();
        new WebDriverWait(driver(), Duration.ofSeconds(15)).until(ExpectedConditions.urlContains("/inbox"));
        return new InboxPage(driver()).waitUntilLoaded();
    }

    private boolean isLoginRedirect() {
        String url = driver().getCurrentUrl();
        return url.contains("login=true") || url.contains("/login");
    }

    private void waitForText(WebElement el) {
        long end = System.currentTimeMillis() + 15000;
        while (System.currentTimeMillis() < end) {
            try {
                if (!el.getText().trim().isEmpty()) return;
            } catch (Exception ignored) {
                // element re-drawn: try again
            }
            try { Thread.sleep(300); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
        }
    }

    private void assertNoErrorText(String page) {
        Object t = ((JavascriptExecutor) driver()).executeScript("return document.body ? document.body.innerText : '';");
        String body = t == null ? "" : t.toString();
        SoftAssert sa = new SoftAssert();
        for (String phrase : ERROR_PHRASES) {
            sa.assertFalse(body.contains(phrase), page + " shows the error text: \"" + phrase + "\"");
        }
        sa.assertAll();
    }
}
