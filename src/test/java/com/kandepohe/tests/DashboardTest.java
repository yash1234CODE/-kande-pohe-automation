package com.kandepohe.tests;

import com.kandepohe.config.ConfigReader;
import com.kandepohe.listeners.RunReport;
import com.kandepohe.listeners.RunState;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * FALLBACK CHECKS for the dashboard page (src/pages/Dashboard.tsx).
 *
 * Runs only when the search page failed (SearchTest / SearchValueTests), so you still learn whether the
 * rest of the logged-in site works. It opens a new logged-in browser and checks the dashboard.
 * To run it every time, add  dashboard.always=true  to config.properties.
 * If your dashboard has another address, add  dashboardPath=/your-path  to config.properties.
 *
 * Safe by design: it never sends/accepts/rejects an interest, never uploads or deletes a photo
 * (the crop and delete pop-ups are only opened and then cancelled).
 */
public class DashboardTest extends LoggedInBaseTest {

    private static final String[] ERROR_PHRASES = {
        "Failed to fetch", "Network error", "Something went wrong",
        "Page not found", "Internal Server Error", "Cannot GET"
    };

    // ------------------------------------------------------------------
    // Run only when the search page failed
    // ------------------------------------------------------------------

    @Override
    protected boolean shouldRun() {
        return ConfigReader.getBool("dashboard.always") || RunState.isSearchFailed();
    }

    @Override
    protected String skipReason() {
        return "Search page passed, so the dashboard fallback checks are not needed "
            + "(add dashboard.always=true to config.properties to run them anyway)";
    }

    @BeforeClass(alwaysRun = true)
    public void announce() {
        if (RunState.isSearchFailed()) {
            RunReport.log(">>> Search page failed (" + RunState.reason() + "). Moving to the dashboard page to check it.");
        } else {
            RunReport.log(">>> dashboard.always=true: checking the dashboard page.");
        }
    }

    @BeforeMethod(alwaysRun = true)
    public void openDashboard() {
        openDashboardPage();
    }

    // ------------------------------------------------------------------
    // Data providers
    // ------------------------------------------------------------------

    /** link text in the left sidebar, part of the address it must open */
    @DataProvider(name = "sidebarLinks")
    public Object[][] sidebarLinks() {
        return new Object[][] {
            {"Edit Profile", "/profile/me"},
            {"Manage Photos", "/manage-photos"},
            {"Edit Preference", "/profile/me"},
            {"Shortlisted Profile", "/shortlisted-profiles"},
            {"Subscription History", "/subscription-history"},
            {"Inbox", "/inbox"}
        };
    }

    /** activity card label, address it must open */
    @DataProvider(name = "activityCards")
    public Object[][] activityCards() {
        return new Object[][] {
            {"Pending Interests", "/inbox"},
            {"Accepted Interests", "/inbox"}
        };
    }

    /** section heading, message shown when it is empty, address of its "View All" link */
    @DataProvider(name = "sections")
    public Object[][] sections() {
        return new Object[][] {
            {"Your Profile Viewed By", "No Records are available.", "/my-visitors"},
            {"Recently Joined Members", "No recent members found.", "/search"},
            {"Members Who Shortlisted You", "No members have shortlisted you yet.", "/who-shortlisted-me"}
        };
    }

    // ------------------------------------------------------------------
    // Tests: page
    // ------------------------------------------------------------------

    @Test(priority = 1, description = "TC_DASH_001 - the dashboard opens after login and does not send the user back to login")
    public void dashboard_opensAfterLogin() {
        String url = driver().getCurrentUrl();
        RunReport.log(">>> Dashboard URL: " + url);
        Assert.assertFalse(isLoginRedirect(url), "Dashboard sent the user back to login. Now at: " + url);
        Assert.assertTrue(url.contains(dashboardPath()),
            "Dashboard did not open. Now at: " + url
            + " (if the site uses another address, set dashboardPath in config.properties)");
    }

    @Test(priority = 2, description = "TC_DASH_002 - the dashboard shows content and no error message")
    public void dashboard_hasContentAndNoErrors() {
        String body = bodyText();
        Assert.assertTrue(body.trim().length() > 20, "Dashboard page is empty");
        SoftAssert sa = new SoftAssert();
        for (String phrase : ERROR_PHRASES) {
            sa.assertFalse(body.contains(phrase), "Dashboard shows the error text: \"" + phrase + "\"");
        }
        sa.assertAll();
    }

    @Test(priority = 3, description = "TC_DASH_003 - the dashboard loads in under 15 seconds")
    public void dashboard_loadsInReasonableTime() {
        long start = System.nanoTime();
        driver().get(base() + dashboardPath());
        waitReady();
        long ms = (System.nanoTime() - start) / 1_000_000;
        RunReport.log(">>> Dashboard load time: " + ms + " ms");
        Assert.assertTrue(ms < 15000, "Dashboard took " + ms + " ms to load (limit 15000 ms)");
    }

    @Test(priority = 4, description = "TC_DASH_004 - reloading the dashboard keeps the user logged in")
    public void dashboard_reloadKeepsSession() {
        driver().navigate().refresh();
        waitReady();
        String url = driver().getCurrentUrl();
        Assert.assertFalse(isLoginRedirect(url), "Reload logged the user out. Now at: " + url);
        Assert.assertTrue(url.contains(dashboardPath()), "Reload left the dashboard. Now at: " + url);
        Object token = js().executeScript("return localStorage.getItem('token');");
        Assert.assertTrue(token != null && !token.toString().isEmpty(), "Login token is missing after reload");
    }

    @Test(priority = 5, description = "TC_DASH_005 - no image on the dashboard is broken")
    public void dashboard_hasNoBrokenImages() {
        @SuppressWarnings("unchecked")
        List<Object> broken = (List<Object>) js().executeScript(
            "return Array.from(document.images)"
            + ".filter(i => i.src && i.complete && i.naturalWidth === 0 && i.offsetParent !== null)"
            + ".map(i => i.src);");
        SoftAssert sa = new SoftAssert();
        if (broken != null) {
            for (Object src : broken) {
                sa.fail("Broken image: " + src);
            }
        }
        sa.assertAll();
    }

    // ------------------------------------------------------------------
    // Tests: profile header, completion, photo
    // ------------------------------------------------------------------

    @Test(priority = 10, description = "TC_DASH_010 - the header shows the member's name (not 'Loading...') and 'My Dashboard' is in the sidebar")
    public void header_showsNameAndDashboardTitle() {
        WebElement h1 = need(By.xpath("//main//h1"), "Member name heading");
        waitUntilText(h1, t -> !t.isEmpty() && !t.equals("Loading..."), 15);
        String name = h1.getText().trim();
        RunReport.log(">>> Dashboard name: " + name);
        Assert.assertFalse(name.isEmpty() || name.equals("Loading..."), "Member name did not load (shows '" + name + "')");
        need(By.xpath("//aside//h3[normalize-space()='My Dashboard']"), "'My Dashboard' title in the sidebar");
    }

    @Test(priority = 11, description = "TC_DASH_011 - the profile picture in the sidebar is shown (or the default picture)")
    public void profilePicture_isShown() {
        WebElement img = need(By.xpath("//aside//img[@alt='Profile']"), "Profile picture");
        Object ok = js().executeScript("return arguments[0].complete && arguments[0].naturalWidth > 0;", img);
        Assert.assertEquals(String.valueOf(ok), "true", "Profile picture is broken (src: " + img.getAttribute("src") + ")");
    }

    @Test(priority = 12, description = "TC_DASH_012 - profile completion shows a percentage above 0 and up to 100 with the label 'Complete'")
    public void profileCompletion_showsPercentage() {
        sleep(2500);   // the ring animates for 1.5 seconds
        WebElement pct = need(By.xpath("//main//span[contains(@class,'text-[32px]')]"), "Profile completion percentage");
        Matcher m = Pattern.compile("(\\d+)%").matcher(pct.getText());
        Assert.assertTrue(m.find(), "Completion text is not a percentage: '" + pct.getText() + "'");
        int value = Integer.parseInt(m.group(1));
        RunReport.log(">>> Profile completion: " + value + "%");
        Assert.assertTrue(value > 0 && value <= 100,
            "Profile completion is " + value + "% (expected 1-100 for a completed profile)");
        need(By.xpath("//main//span[normalize-space()='Complete']"), "'Complete' label under the percentage");
    }

    @Test(priority = 13, description = "TC_DASH_013 - 'Complete your Profile Now!' opens the profile page")
    public void completeProfileLink_opensProfile() {
        click(need(By.xpath("//main//a[normalize-space()='Complete your Profile Now!']"), "'Complete your Profile Now!' link"));
        Assert.assertTrue(waitUrl("/profile/me"), "Link did not open /profile/me. Now at: " + driver().getCurrentUrl());
    }

    @Test(priority = 14, description = "TC_DASH_014 - the photo edit button opens a menu with 'Upload Photo' and a click outside closes it")
    public void photoMenu_opensAndCloses() {
        openPhotoMenu();
        Assert.assertFalse(driver().findElements(By.xpath("//button[normalize-space()='Upload Photo']")).isEmpty(),
            "'Upload Photo' is missing from the photo menu");
        js().executeScript("arguments[0].click();", need(By.xpath("//aside//div[contains(@class,'fixed') and contains(@class,'inset-0')]"), "Menu overlay"));
        sleep(500);
        Assert.assertTrue(driver().findElements(By.xpath("//button[normalize-space()='Upload Photo']")).isEmpty(),
            "Photo menu did not close after clicking outside it");
    }

    @Test(priority = 15, description = "TC_DASH_015 - choosing a picture opens the crop window and Cancel closes it (nothing is uploaded)")
    public void photoUpload_opensCropWindowAndCancels() throws Exception {
        File png = File.createTempFile("dashboard-test", ".png");
        png.deleteOnExit();
        BufferedImage img = new BufferedImage(200, 200, BufferedImage.TYPE_INT_RGB);
        ImageIO.write(img, "png", png);

        driver().findElement(By.xpath("//aside//input[@type='file']")).sendKeys(png.getAbsolutePath());
        need(By.xpath("//h3[normalize-space()='Crop Profile Photo']"), "Crop window after choosing a picture");
        click(need(By.xpath("//button[normalize-space()='Cancel']"), "Cancel button of the crop window"));
        sleep(500);
        Assert.assertTrue(driver().findElements(By.xpath("//h3[normalize-space()='Crop Profile Photo']")).isEmpty(),
            "Crop window did not close after Cancel");
    }

    @Test(priority = 16, description = "TC_DASH_016 - 'Delete Photo' asks for confirmation and Cancel keeps the photo (nothing is deleted)")
    public void photoDelete_askConfirmationAndCancel() {
        openPhotoMenu();
        List<WebElement> del = driver().findElements(By.xpath("//button[normalize-space()='Delete Photo']"));
        if (del.isEmpty()) {
            throw new SkipException("This account has no profile photo, so 'Delete Photo' is not offered");
        }
        click(del.get(0));
        need(By.xpath("//p[contains(normalize-space(),'delete your profile picture')]"), "Delete confirmation text");
        click(need(By.xpath("//button[normalize-space()='Cancel']"), "Cancel button of the delete window"));
        sleep(500);
        Assert.assertTrue(driver().findElements(By.xpath("//p[contains(normalize-space(),'delete your profile picture')]")).isEmpty(),
            "Delete window did not close after Cancel");
    }

    // ------------------------------------------------------------------
    // Tests: left sidebar
    // ------------------------------------------------------------------

    @Test(priority = 20, dataProvider = "sidebarLinks", description = "TC_DASH_020 - every sidebar link opens its page")
    public void sidebarLink_opensItsPage(String label, String expectedPath) {
        click(need(By.xpath("//aside//a[starts-with(normalize-space(.),'" + label + "')]"), "Sidebar link '" + label + "'"));
        Assert.assertTrue(waitUrl(expectedPath),
            "'" + label + "' did not open " + expectedPath + ". Now at: " + driver().getCurrentUrl());
        waitReady();
        Assert.assertFalse(isLoginRedirect(driver().getCurrentUrl()), "'" + label + "' sent the user to login");
        for (String phrase : ERROR_PHRASES) {
            Assert.assertFalse(bodyText().contains(phrase), "'" + label + "' page shows the error text: \"" + phrase + "\"");
        }
    }

    @Test(priority = 21, description = "TC_DASH_021 - the shortlisted count next to 'Shortlisted Profile(s)' is a number")
    public void shortlistedCount_isNumber() {
        WebElement link = need(By.xpath("//aside//a[starts-with(normalize-space(.),'Shortlisted Profile')]"), "Shortlisted Profile(s) link");
        List<WebElement> badge = link.findElements(By.xpath(".//span"));
        if (badge.isEmpty()) {
            throw new SkipException("No shortlisted count badge is shown (the count did not load)");
        }
        String n = badge.get(0).getText().trim();
        RunReport.log(">>> Shortlisted count badge: " + n);
        Assert.assertTrue(n.matches("\\d+"), "Shortlisted count is not a number: '" + n + "'");
    }

    @Test(priority = 22, description = "TC_DASH_022 - Privacy Options asks free users to upgrade (or opens Settings for premium users)")
    public void privacyOptions_behavesByPlan() {
        click(need(By.xpath("//aside//button[normalize-space()='Privacy Options']"), "Privacy Options button"));
        sleep(1000);
        boolean modal = !driver().findElements(By.xpath("//h3[normalize-space()='Premium Required']")).isEmpty();
        boolean settings = driver().getCurrentUrl().contains("/settings");
        RunReport.log(">>> Privacy Options -> " + (modal ? "upgrade pop-up (free plan)" : settings ? "Settings page (premium)" : "nothing"));
        Assert.assertTrue(modal || settings, "Privacy Options neither showed the upgrade pop-up nor opened /settings");
        if (modal) {
            click(need(By.xpath("//button[normalize-space()='Go Back']"), "'Go Back' button"));
            sleep(500);
            Assert.assertTrue(driver().findElements(By.xpath("//h3[normalize-space()='Premium Required']")).isEmpty(),
                "Upgrade pop-up did not close after 'Go Back'");
        }
    }

    @Test(priority = 23, description = "TC_DASH_023 - 'Upgrade Now' in the Privacy pop-up opens the subscription plans (free users only)")
    public void privacyUpgradeButton_opensPlans() {
        click(need(By.xpath("//aside//button[normalize-space()='Privacy Options']"), "Privacy Options button"));
        sleep(1000);
        if (driver().findElements(By.xpath("//h3[normalize-space()='Premium Required']")).isEmpty()) {
            throw new SkipException("This account is premium, so there is no upgrade pop-up");
        }
        click(need(By.xpath("//button[normalize-space()='Upgrade Now']"), "'Upgrade Now' button"));
        Assert.assertTrue(waitUrl("/subscription-plans"),
            "'Upgrade Now' did not open /subscription-plans. Now at: " + driver().getCurrentUrl());
    }

    @Test(priority = 24, description = "TC_DASH_024 - the three trust badges (Facebook, Mobile, Email) are shown with a verified / not verified status")
    public void trustBadges_areShown() {
        @SuppressWarnings("unchecked")
        List<Object> titles = (List<Object>) js().executeScript(
            "return Array.from(document.querySelectorAll('aside svg title')).map(t => t.textContent.trim());");
        RunReport.log(">>> Trust badges: " + titles);
        SoftAssert sa = new SoftAssert();
        for (String kind : new String[] {"Facebook", "Mobile", "Email"}) {
            boolean found = false;
            if (titles != null) {
                for (Object t : titles) {
                    String s = String.valueOf(t);
                    if (s.contains(kind) && s.contains("Verified")) {
                        found = true;
                    }
                }
            }
            sa.assertTrue(found, kind + " trust badge is missing or has no verified / not verified status");
        }
        sa.assertAll();
    }

    @Test(priority = 25, description = "TC_DASH_025 - the My Preferences accordion: Location is open first, opening another section closes it, clicking again closes all")
    public void preferencesAccordion_opensAndCloses() {
        Assert.assertTrue(isAccordionOpen("Location"), "Location should be open when the dashboard opens");
        Assert.assertFalse(isAccordionOpen("Profession"), "Profession should be closed when the dashboard opens");

        click(accordionHeader("Profession"));
        Assert.assertTrue(isAccordionOpen("Profession"), "Profession did not open when clicked");
        Assert.assertFalse(isAccordionOpen("Location"), "Location stayed open after Profession was opened");

        click(accordionHeader("Education"));
        Assert.assertTrue(isAccordionOpen("Education"), "Education did not open when clicked");
        Assert.assertFalse(isAccordionOpen("Profession"), "Profession stayed open after Education was opened");

        click(accordionHeader("Education"));
        Assert.assertFalse(isAccordionOpen("Education"), "Education did not close when clicked again");
    }

    @Test(priority = 26, description = "TC_DASH_026 - each My Preferences section shows a number, and its matches or the 'No matches found.' message")
    public void preferencesAccordion_showsCountAndMatches() {
        SoftAssert sa = new SoftAssert();
        for (String name : new String[] {"Location", "Profession", "Education"}) {
            WebElement header = accordionHeader(name);
            String count = header.findElement(By.xpath(".//span/span")).getText().trim();
            sa.assertTrue(count.matches("\\d+"), name + " count is not a number: '" + count + "'");
            if (!isAccordionOpen(name)) {
                click(header);
            }
            WebElement panel = accordionHeader(name).findElement(By.xpath("./following-sibling::div[contains(@class,'max-h-[350px]')]"));
            int matches = panel.findElements(By.xpath(".//a[starts-with(@href,'/profile/')]")).size();
            boolean emptyMsg = panel.getText().contains("No matches found.");
            sa.assertTrue(matches > 0 || emptyMsg, name + " shows neither matches nor 'No matches found.'");
        }
        sa.assertAll();
    }

    // ------------------------------------------------------------------
    // Tests: activity summary
    // ------------------------------------------------------------------

    @Test(priority = 30, description = "TC_DASH_030 - Your Activity Summary shows Pending, Accepted and Recent Visitors as numbers")
    public void activitySummary_showsThreeNumbers() {
        need(By.xpath("//h3[normalize-space()='Your Activity Summary']"), "'Your Activity Summary' heading");
        String pending = activityValue("Pending Interests");
        String accepted = activityValue("Accepted Interests");
        String visitors = activityValue("Recent Visitors");
        RunReport.log(">>> Activity: pending=" + pending + ", accepted=" + accepted + ", visitors=" + visitors);
        SoftAssert sa = new SoftAssert();
        sa.assertTrue(pending.matches("\\d+"), "Pending Interests is not a number: '" + pending + "'");
        sa.assertTrue(accepted.matches("\\d+"), "Accepted Interests is not a number: '" + accepted + "'");
        sa.assertTrue(visitors.matches("\\d+"), "Recent Visitors is not a number: '" + visitors + "'");
        sa.assertAll();
        if (pending.equals("5") && accepted.equals("12") && visitors.equals("34")) {
            RunReport.log(">>> WARNING: the numbers are exactly 5 / 12 / 34, which are the placeholder values in the page code. "
                + "The profile API may not be returning the real counts.");
        }
    }

    @Test(priority = 31, dataProvider = "activityCards", description = "TC_DASH_031 - clicking an activity card opens the inbox")
    public void activityCard_opensInbox(String label, String expectedPath) {
        click(need(By.xpath("//div[normalize-space()='" + label + "']/parent::div"), "Activity card '" + label + "'"));
        Assert.assertTrue(waitUrl(expectedPath),
            "'" + label + "' card did not open " + expectedPath + ". Now at: " + driver().getCurrentUrl());
    }

    // ------------------------------------------------------------------
    // Tests: member sections
    // ------------------------------------------------------------------

    @Test(priority = 40, dataProvider = "sections", description = "TC_DASH_040 - each member section shows up to 4 member cards, or its own empty message")
    public void section_showsCardsOrEmptyMessage(String title, String emptyMessage, String viewAllPath) {
        WebElement section = section(title);
        int cards = section.findElements(By.xpath(".//a[starts-with(@href,'/profile/')]")).size();
        RunReport.log(">>> '" + title + "': " + cards + " card(s)");
        if (cards == 0) {
            Assert.assertTrue(section.getText().contains(emptyMessage),
                "'" + title + "' has no cards and does not show \"" + emptyMessage + "\"");
        } else {
            Assert.assertTrue(cards <= 4, "'" + title + "' shows " + cards + " cards, the dashboard should show at most 4");
        }
    }

    @Test(priority = 41, dataProvider = "sections", description = "TC_DASH_041 - the 'View All' link of each member section opens the right page")
    public void section_viewAllLinkWorks(String title, String emptyMessage, String viewAllPath) {
        WebElement link = section(title).findElement(By.xpath(".//a[starts-with(normalize-space(.),'View All')]"));
        click(link);
        Assert.assertTrue(waitUrl(viewAllPath),
            "'View All' of '" + title + "' did not open " + viewAllPath + ". Now at: " + driver().getCurrentUrl());
        waitReady();
        Assert.assertFalse(isLoginRedirect(driver().getCurrentUrl()), "'View All' of '" + title + "' sent the user to login");
    }

    @Test(priority = 42, dataProvider = "sections", description = "TC_DASH_042 - every member card has a name, a picture and an interest button")
    public void section_cardsHaveNamePictureAndInterestButton(String title, String emptyMessage, String viewAllPath) {
        WebElement section = section(title);
        List<WebElement> links = section.findElements(By.xpath(".//a[starts-with(@href,'/profile/')]"));
        if (links.isEmpty()) {
            throw new SkipException("'" + title + "' has no member cards on this account");
        }
        SoftAssert sa = new SoftAssert();
        for (WebElement link : links) {
            String name = link.getText().trim();
            WebElement card = link.findElement(By.xpath("./ancestor::div[contains(@class,'text-center')][1]"));
            sa.assertFalse(name.isEmpty(), "A card in '" + title + "' has no name");
            sa.assertFalse(card.findElements(By.xpath(".//img | .//span[contains(@class,'text-4xl')]")).isEmpty(),
                "Card '" + name + "' in '" + title + "' has no picture");
            sa.assertFalse(card.findElements(By.xpath(".//button")).isEmpty(),
                "Card '" + name + "' in '" + title + "' has no interest button (Send Interest / Sent / Connected / Accept)");
        }
        sa.assertAll();
    }

    @Test(priority = 43, description = "TC_DASH_043 - clicking a member's name in Recently Joined Members opens that member's profile")
    public void recentMember_opensProfile() {
        List<WebElement> links = section("Recently Joined Members").findElements(By.xpath(".//a[starts-with(@href,'/profile/')]"));
        if (links.isEmpty()) {
            throw new SkipException("No recently joined members on this account");
        }
        String name = links.get(0).getText().trim();
        click(links.get(0));
        Assert.assertTrue(waitUrl("/profile/"), "Member '" + name + "' did not open a profile page. Now at: " + driver().getCurrentUrl());
        waitReady();
        Assert.assertFalse(isLoginRedirect(driver().getCurrentUrl()), "Opening member '" + name + "' sent the user to login");
        for (String phrase : ERROR_PHRASES) {
            Assert.assertFalse(bodyText().contains(phrase), "Profile of '" + name + "' shows the error text: \"" + phrase + "\"");
        }
    }

    // ------------------------------------------------------------------
    // Tests: whole page
    // ------------------------------------------------------------------

    @Test(priority = 50, description = "TC_DASH_050 - the other internal links on the dashboard (menu, footer) open working pages (first 12 links)")
    public void dashboard_internalLinksWork() {
        List<String> links = internalLinks();
        RunReport.log(">>> Dashboard internal links to check: " + links.size());
        if (links.isEmpty()) {
            throw new SkipException("No internal links found on the dashboard");
        }
        SoftAssert sa = new SoftAssert();
        for (String link : links) {
            try {
                driver().get(link);
                waitReady();
                String url = driver().getCurrentUrl();
                String body = bodyText();
                sa.assertFalse(isLoginRedirect(url), "Link " + link + " sent the user to login");
                for (String phrase : ERROR_PHRASES) {
                    sa.assertFalse(body.contains(phrase), "Link " + link + " shows the error text: \"" + phrase + "\"");
                }
            } catch (Exception e) {
                sa.fail("Link " + link + " could not be opened: " + e.getMessage());
            }
        }
        sa.assertAll();
    }

    /** Last test: logging out ends the session. Skipped if no Logout control is visible. */
    @Test(priority = 99, description = "TC_DASH_099 - Logout ends the session and the dashboard is no longer open")
    public void dashboard_logoutEndsSession() {
        WebElement logout = null;
        for (WebElement el : driver().findElements(By.xpath(
                "//*[self::button or self::a][normalize-space()='Logout' or normalize-space()='Log out'"
                + " or normalize-space()='Log Out' or normalize-space()='Sign out']"))) {
            if (el.isDisplayed()) {
                logout = el;
                break;
            }
        }
        if (logout == null) {
            throw new SkipException("No visible Logout button on the dashboard (it may be inside the top menu)");
        }
        js().executeScript("arguments[0].click();", logout);
        sleep(2000);
        waitReady();

        driver().get(base() + dashboardPath());
        waitReady();
        String url = driver().getCurrentUrl();
        RunReport.log(">>> After logout, opening the dashboard leads to: " + url);
        Assert.assertFalse(url.contains(dashboardPath()) && !isLoginRedirect(url),
            "The dashboard is still open after Logout. Now at: " + url);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private String dashboardPath() {
        String p = ConfigReader.get("dashboardPath");
        return p.isEmpty() ? "/dashboard" : p;
    }

    private String base() {
        String url = ConfigReader.get("baseUrl");
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private void openDashboardPage() {
        driver().get(base() + dashboardPath());
        waitReady();
        waitForApiCalls();
    }

    private static boolean isLoginRedirect(String url) {
        return url.contains("login=true") || url.contains("/login");
    }

    /** Waits for the page to finish loading, then gives the single-page app a moment to draw its content. */
    private void waitReady() {
        new WebDriverWait(driver(), Duration.ofSeconds(30)).until(
            d -> "complete".equals(((JavascriptExecutor) d).executeScript("return document.readyState")));
        try {
            new WebDriverWait(driver(), Duration.ofSeconds(10)).until(d -> bodyText().trim().length() > 0);
        } catch (Exception ignored) {
            // empty page: the tests will report it
        }
        sleep(1000);
    }

    /** The dashboard loads its data with several API calls one after another: wait until no new call appears for 1.5 s. */
    private void waitForApiCalls() {
        long end = System.currentTimeMillis() + 20000;
        int last = -1;
        long stableSince = System.currentTimeMillis();
        while (System.currentTimeMillis() < end) {
            int n;
            try {
                Object o = js().executeScript(
                    "return performance.getEntriesByType('resource').filter(r => r.name.indexOf('/api/v1/') >= 0).length;");
                n = o == null ? 0 : ((Number) o).intValue();
            } catch (Exception e) {
                return;
            }
            long now = System.currentTimeMillis();
            if (n != last) {
                last = n;
                stableSince = now;
            } else if (n > 0 && now - stableSince >= 1500) {
                return;
            }
            sleep(300);
        }
    }

    private WebElement need(By by, String what) {
        try {
            return new WebDriverWait(driver(), Duration.ofSeconds(10)).until(ExpectedConditions.visibilityOfElementLocated(by));
        } catch (Exception e) {
            throw new AssertionError(what + " was not found on the page. Now at: " + driver().getCurrentUrl());
        }
    }

    private boolean waitUrl(String part) {
        try {
            return new WebDriverWait(driver(), Duration.ofSeconds(10)).until(d -> d.getCurrentUrl().contains(part));
        } catch (Exception e) {
            return false;
        }
    }

    private void waitUntilText(WebElement el, java.util.function.Predicate<String> ok, int seconds) {
        long end = System.currentTimeMillis() + seconds * 1000L;
        while (System.currentTimeMillis() < end) {
            try {
                if (ok.test(el.getText().trim())) {
                    return;
                }
            } catch (Exception ignored) {
                // element re-drawn: try again
            }
            sleep(300);
        }
    }

    private void click(WebElement el) {
        js().executeScript("arguments[0].scrollIntoView({block:'center'});", el);
        try {
            el.click();
        } catch (Exception e) {
            js().executeScript("arguments[0].click();", el);
        }
    }

    private void openPhotoMenu() {
        click(need(By.xpath("//aside//button[contains(@class,'absolute') and contains(@class,'rounded-full')]"), "Photo edit button"));
        need(By.xpath("//button[normalize-space()='Upload Photo']"), "'Upload Photo' in the photo menu");
    }

    private WebElement accordionHeader(String name) {
        return need(By.xpath("//aside//div[contains(@class,'cursor-pointer')][.//span[starts-with(normalize-space(.),'" + name + "')]]"),
            "My Preferences section '" + name + "'");
    }

    private boolean isAccordionOpen(String name) {
        return !accordionHeader(name)
            .findElements(By.xpath("./following-sibling::div[contains(@class,'max-h-[350px]')]")).isEmpty();
    }

    private WebElement section(String title) {
        return need(By.xpath("//h3[normalize-space()='" + title + "']/ancestor::div[contains(@class,'rounded-sm')][1]"),
            "Section '" + title + "'");
    }

    private String activityValue(String label) {
        return need(By.xpath("//div[normalize-space()='" + label + "']/preceding-sibling::div[1]"),
            "Number for '" + label + "'").getText().trim();
    }

    private List<String> internalLinks() {
        Object r = js().executeScript(
            "return Array.from(document.querySelectorAll('a[href]')).map(a => a.href)"
            + ".filter(h => h.startsWith(location.origin))"
            + ".map(h => h.split('#')[0])"
            + ".filter((h, i, arr) => arr.indexOf(h) === i);");
        List<String> result = new ArrayList<>();
        String current = driver().getCurrentUrl().split("#")[0];
        if (r instanceof List) {
            for (Object o : (List<?>) r) {
                String href = String.valueOf(o);
                String lower = href.toLowerCase();
                if (href.equals(current) || lower.contains("logout") || lower.contains("signout")
                        || lower.contains("/profile/")) {   // member profiles are covered by TC_DASH_043
                    continue;
                }
                result.add(href);
                if (result.size() >= 12) {
                    break;
                }
            }
        }
        return result;
    }

    private JavascriptExecutor js() {
        return (JavascriptExecutor) driver();
    }

    private String bodyText() {
        Object t = js().executeScript("return document.body ? document.body.innerText : '';");
        return t == null ? "" : t.toString();
    }

    private static void sleep(int millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
