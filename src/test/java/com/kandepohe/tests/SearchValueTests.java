package com.kandepohe.tests;

import com.kandepohe.config.ConfigReader;
import com.kandepohe.listeners.RunReport;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Value-based search tests: search/filter by REAL values, then check that every
 * result card actually matches the value used.
 *
 * Extends LoggedInBaseTest, so it reuses the already logged-in browser via driver().
 *
 * Things you may need to change:
 *  - the DataProviders : values to test (ages, marital status, cities)
 * The site address and search path come from config.properties (baseUrl, searchPath).
 */
public class SearchValueTests extends LoggedInBaseTest {

    private static final By SEARCH_BOX = By.cssSelector("input[placeholder^='Search by name']");

    /** Reads every result card in ONE call (fast) and returns its visible fields. */
    private static final String READ_CARDS_JS = """
        return Array.from(document.querySelectorAll('button'))
          .filter(b => b.textContent.trim() === 'View Profile')
          .map(b => {
            const card = b.closest('div.shadow-sm.mb-4');
            const out = {name:'', personal:'', marital:'', religion:'', education:'', profession:'', location:''};
            if (!card) return out;
            const h = card.querySelector('h2 span');
            out.name = h ? h.textContent.trim() : '';
            card.querySelectorAll('div.flex').forEach(r => {
              const c = r.children;
              if (c.length === 2 && c[0].tagName === 'SPAN' && c[1].tagName === 'SPAN') {
                const k = c[0].textContent.trim();
                const v = c[1].textContent.trim();
                if (k === 'Personal Details') out.personal = v;
                else if (k === 'Marital Status') out.marital = v;
                else if (k === 'Religion Community') out.religion = v;
                else if (k === 'Education') out.education = v;
                else if (k === 'Profession') out.profession = v;
                else if (k === 'Current Location') out.location = v;
              }
            });
            return out;
          });
        """;

    private static final String COUNT_CARDS_JS = """
        return Array.from(document.querySelectorAll('button'))
          .filter(b => b.textContent.trim() === 'View Profile').length;
        """;

    // ------------------------------------------------------------------
    // Data providers  (edit these values freely)
    // ------------------------------------------------------------------

    /** min age, max age, mustHaveData (true = an empty result is a FAIL) */
    @DataProvider(name = "ageRanges")
    public Object[][] ageRanges() {
        return new Object[][] {
            {25, 30, true},
            {30, 40, true},
            {18, 22, false},
            {40, 50, false},
            {50, 65, false}
        };
    }

    /** marital status label, mustHaveData */
    @DataProvider(name = "maritalStatuses")
    public Object[][] maritalStatuses() {
        return new Object[][] {
            {"Never Married", true},
            {"Divorced", false},
            {"Widowed", false},
            {"Awaiting Divorce", false},
            {"Annulled", false}
        };
    }

    /** Position of the community in the dropdown list (real values are read from the page). */
    @DataProvider(name = "communityIndexes")
    public Object[][] communityIndexes() {
        return new Object[][] {{0}, {1}, {2}};
    }

    @DataProvider(name = "cities")
    public Object[][] cities() {
        return new Object[][] {{"Pune"}, {"Mumbai"}, {"Nashik"}};
    }

    @DataProvider(name = "oddInputs")
    public Object[][] oddInputs() {
        return new Object[][] {
            {"'"},
            {"%"},
            {"<script>alert(1)</script>"},
            {"   "},
            {"a".repeat(300)}
        };
    }

    // ------------------------------------------------------------------
    // Tests: text search
    // ------------------------------------------------------------------

    @Test(priority = 1, description = "TC_VAL_001 - search page lists members with no filter and the \"Members Found\" count is not smaller than the cards shown")
    public void unfiltered_showsMembers() {
        openSearchPage();
        int cards = cardCount();
        int total = totalMembers();
        RunReport.log(">>> Unfiltered: " + cards + " cards on page, '" + total + " Members Found'");
        Assert.assertTrue(cards > 0, "Search page shows no members without any filter");
        Assert.assertTrue(total >= cards, "'Members Found' (" + total + ") is smaller than the cards shown (" + cards + ")");
    }

    @Test(priority = 2, description = "TC_VAL_002 - searching the full name of a real member (read from the page) returns that member")
    public void search_byRealFullName_findsThatMember() {
        openSearchPage();
        String fullName = firstMemberName();
        searchText(fullName);

        List<Map<String, Object>> cards = readCards();
        RunReport.log(">>> Search '" + fullName + "' -> " + cards.size() + " result(s)");
        Assert.assertFalse(cards.isEmpty(), "Searching the real name '" + fullName + "' returned nothing");

        boolean found = false;
        for (Map<String, Object> c : cards) {
            if (norm(s(c, "name")).equalsIgnoreCase(norm(fullName))) {
                found = true;
                break;
            }
        }
        Assert.assertTrue(found, "Member '" + fullName + "' is not in the results of its own name search");
    }

    @Test(priority = 3, description = "TC_VAL_003 - searching a real first name returns only members whose name contains it")
    public void search_byRealFirstName_returnsOnlyMatchingNames() {
        openSearchPage();
        String term = firstWord(firstMemberName());
        searchText(term);

        List<Map<String, Object>> cards = readCards();
        RunReport.log(">>> Search '" + term + "' -> " + cards.size() + " result(s)");
        Assert.assertFalse(cards.isEmpty(), "Searching the real first name '" + term + "' returned nothing");

        SoftAssert sa = new SoftAssert();
        for (Map<String, Object> c : cards) {
            String name = s(c, "name");
            sa.assertTrue(name.toLowerCase(Locale.ROOT).contains(term.toLowerCase(Locale.ROOT)),
                "Result '" + name + "' does not contain searched name '" + term + "'");
        }
        sa.assertAll();
    }

    @Test(priority = 4, description = "TC_VAL_004 - lower-case and upper-case search of the same name give identical results")
    public void search_isCaseInsensitive() {
        openSearchPage();
        String term = firstWord(firstMemberName());

        searchText(term.toLowerCase(Locale.ROOT));
        int lowerTotal = totalMembers();
        int lowerCards = cardCount();

        searchText(term.toUpperCase(Locale.ROOT));
        int upperTotal = totalMembers();
        int upperCards = cardCount();

        RunReport.log(">>> Case test '" + term + "': lower=" + lowerCards + "/" + lowerTotal
            + " upper=" + upperCards + "/" + upperTotal);
        Assert.assertTrue(lowerCards > 0, "No results for lowercase '" + term + "'");
        Assert.assertEquals(upperCards, lowerCards, "Upper and lower case searches return different cards");
        Assert.assertEquals(upperTotal, lowerTotal, "Upper and lower case searches return different totals");
    }

    @Test(priority = 5, description = "TC_VAL_005 - a value that matches nobody shows no cards and the \"No members found\" message")
    public void search_nonExistingValue_showsNoMembersMessage() {
        openSearchPage();
        String term = "zzqxjw99";
        searchText(term);

        Assert.assertEquals(cardCount(), 0, "Cards shown for a value that should not exist");
        Assert.assertTrue(bodyText().contains("No members found matching \"" + term + "\""),
            "Empty-state message for '" + term + "' is missing");
    }

    @Test(priority = 6, dataProvider = "cities", description = "TC_VAL_006 - searching a real city name returns members")
    public void search_byCity_returnsResults(String city) {
        openSearchPage();
        searchText(city);

        List<Map<String, Object>> cards = readCards();
        RunReport.log(">>> City '" + city + "' -> " + cards.size() + " result(s)");
        Assert.assertFalse(cards.isEmpty(), "City search '" + city + "' returned nothing");

        // The card hides the location for free users, so only report (no fail) when it is readable.
        int matching = 0;
        int readable = 0;
        for (Map<String, Object> c : cards) {
            String loc = s(c, "location");
            if (!loc.isEmpty() && !loc.toLowerCase(Locale.ROOT).contains("blurred")) {
                readable++;
                if (loc.toLowerCase(Locale.ROOT).contains(city.toLowerCase(Locale.ROOT))) {
                    matching++;
                }
            }
        }
        if (readable == 0) {
            RunReport.log(">>> Location is blurred for this account, per-card city check skipped");
        } else {
            RunReport.log(">>> " + matching + " of " + readable + " readable cards show '" + city
                + "' (search also covers district/state, so fewer is not always a bug)");
        }
    }

    @Test(priority = 7, dataProvider = "oddInputs", description = "TC_VAL_007 - special characters, blanks and 300-character input do not break the search page")
    public void search_oddInput_doesNotBreakThePage(String input) {
        openSearchPage();
        searchText(input);

        String body = bodyText();
        Assert.assertFalse(body.contains("Failed to fetch search members"), "Server error for input: [" + input + "]");
        Assert.assertFalse(body.contains("Network error occurred"), "Network error for input: [" + input + "]");
        Assert.assertFalse(driver().findElements(SEARCH_BOX).isEmpty(), "Search box disappeared for input: [" + input + "]");
    }

    // ------------------------------------------------------------------
    // Tests: filters
    // ------------------------------------------------------------------

    @Test(priority = 10, dataProvider = "ageRanges", description = "TC_VAL_010 - age filter: every result card shows an age inside the selected range (pages 1-2)")
    public void ageFilter_allResultsInsideRange(int min, int max, boolean mustHaveData) {
        openSearchPage();
        setAgeRange(min, max);
        waitForResults(0);

        SoftAssert sa = new SoftAssert();
        int checked = 0;
        for (int page = 1; page <= 2; page++) {          // page 1 and (if present) page 2
            List<Map<String, Object>> cards = readCards();
            if (page == 1 && !hasData("age " + min + "-" + max, cards, mustHaveData)) {
                return;
            }
            for (Map<String, Object> c : cards) {
                Integer age = parseAge(s(c, "personal"));
                sa.assertNotNull(age, "No age on card '" + s(c, "name") + "' (text: " + s(c, "personal") + ")");
                if (age != null) {
                    sa.assertTrue(age >= min && age <= max,
                        "Age " + age + " of '" + s(c, "name") + "' is outside " + min + "-" + max + " (page " + page + ")");
                }
                checked++;
            }
            if (!goToNextPage()) {
                break;
            }
        }
        RunReport.log(">>> Age " + min + "-" + max + ": checked " + checked + " cards");
        sa.assertAll();
    }

    @Test(priority = 11, dataProvider = "maritalStatuses", description = "TC_VAL_011 - marital status filter: every result card shows the selected status")
    public void maritalStatusFilter_allResultsMatch(String status, boolean mustHaveData) {
        openSearchPage();
        selectMaritalStatus(status);
        waitForResults(0);

        List<Map<String, Object>> cards = readCards();
        if (!hasData("marital status " + status, cards, mustHaveData)) {
            return;
        }
        SoftAssert sa = new SoftAssert();
        for (Map<String, Object> c : cards) {
            sa.assertTrue(s(c, "marital").equalsIgnoreCase(status),
                "'" + s(c, "name") + "' shows marital status '" + s(c, "marital") + "', expected '" + status + "'");
        }
        RunReport.log(">>> Marital '" + status + "': checked " + cards.size() + " cards");
        sa.assertAll();
    }

    @Test(priority = 12, dataProvider = "communityIndexes", description = "TC_VAL_012 - community filter: every result card shows the selected community (value read from the dropdown)")
    public void communityFilter_allResultsShowThatCommunity(int index) {
        openSearchPage();
        List<WebElement> options = openDropdownAndGetOptions("Community");
        if (index >= options.size()) {
            throw new SkipException("Community dropdown has only " + options.size() + " options");
        }
        String community = options.get(index).getAttribute("textContent").trim();
        clickElement(options.get(index));
        clickElement(driver().findElement(SEARCH_BOX));  // click outside to close the dropdown
        waitForResults(0);

        List<Map<String, Object>> cards = readCards();
        RunReport.log(">>> Community '" + community + "' -> " + cards.size() + " result(s)");
        if (!hasData("community " + community, cards, false)) {
            return;
        }
        SoftAssert sa = new SoftAssert();
        for (Map<String, Object> c : cards) {
            sa.assertTrue(s(c, "religion").toLowerCase(Locale.ROOT).contains(community.toLowerCase(Locale.ROOT)),
                "'" + s(c, "name") + "' shows '" + s(c, "religion") + "', expected community '" + community + "'");
        }
        sa.assertAll();
    }

    @Test(priority = 13, description = "TC_VAL_013 - age 25-32 and Never Married together: every card satisfies both filters")
    public void combinedFilters_ageAndMaritalStatus_bothApply() {
        int min = 25;
        int max = 32;
        String status = "Never Married";

        openSearchPage();
        setAgeRange(min, max);
        selectMaritalStatus(status);
        waitForResults(0);

        List<Map<String, Object>> cards = readCards();
        hasData("age " + min + "-" + max + " + " + status, cards, true);

        SoftAssert sa = new SoftAssert();
        for (Map<String, Object> c : cards) {
            Integer age = parseAge(s(c, "personal"));
            sa.assertTrue(age != null && age >= min && age <= max,
                "Age of '" + s(c, "name") + "' is " + age + ", expected " + min + "-" + max);
            sa.assertTrue(s(c, "marital").equalsIgnoreCase(status),
                "'" + s(c, "name") + "' shows '" + s(c, "marital") + "', expected '" + status + "'");
        }
        RunReport.log(">>> Combined filters: checked " + cards.size() + " cards");
        sa.assertAll();
    }

    @Test(priority = 14, description = "TC_VAL_014 - Reset after filtering restores the unfiltered total, age 18-65 and an empty search box")
    public void reset_restoresUnfilteredResults() {
        openSearchPage();
        int baseline = totalMembers();

        setAgeRange(25, 30);
        selectMaritalStatus("Never Married");
        waitForResults(0);
        int filtered = totalMembers();
        RunReport.log(">>> Reset test: baseline=" + baseline + ", filtered=" + filtered);

        clickElement(visibleResetButton());
        waitForResults(1500);   // reset fires one request, then the 500 ms filter debounce fires another

        Assert.assertEquals(totalMembers(), baseline, "Members Found after Reset differs from the unfiltered total");
        List<WebElement> ageInputs = ageInputs();
        Assert.assertEquals(ageInputs.get(0).getAttribute("value"), "18", "Min age not reset");
        Assert.assertEquals(ageInputs.get(1).getAttribute("value"), "65", "Max age not reset");
        Assert.assertEquals(driver().findElement(SEARCH_BOX).getAttribute("value"), "", "Search box not cleared");
    }

    // ------------------------------------------------------------------
    // Page helpers
    // ------------------------------------------------------------------

    /** Opens a fresh search page. Clears the app's "remember last page" so every test starts on page 1. */
    private void openSearchPage() {
        WebDriver d = driver();
        String origin = ConfigReader.get("baseUrl");
        d.get(origin + "/");
        try {
            js().executeScript("sessionStorage.removeItem('last_search_page');");
        } catch (Exception ignored) {
            // storage not available - not fatal
        }
        d.get(origin + ConfigReader.get("searchPath"));
        waitForResults(0);
    }

    /** Waits for the debounce, then for the loading text to go and a result/empty/error state to appear. */
    private void waitForResults(int extraMillis) {
        sleep(900 + extraMillis);
        new WebDriverWait(driver(), Duration.ofSeconds(30)).until(drv -> {
            String t = bodyText();
            if (t.contains("Loading members...")) {
                return false;
            }
            return cardCount() > 0
                || t.contains("No members found")
                || t.contains("Failed to fetch")
                || t.contains("Network error");
        });
    }

    private void searchText(String term) {
        WebElement box = driver().findElement(SEARCH_BOX);
        box.click();
        box.sendKeys(Keys.chord(Keys.CONTROL, "a"), term);
        box.sendKeys(Keys.ENTER);
        waitForResults(0);
    }

    private List<WebElement> ageInputs() {
        List<WebElement> all = driver().findElements(By.xpath(
            "//aside//input[@type='number']"));
        // The panel also has height and weight min/max boxes. The age boxes are the first two in document order.
        Assert.assertTrue(all.size() >= 2, "Age min/max inputs not found");
        return all.subList(0, 2);
    }

    private void setAgeRange(int min, int max) {
        List<WebElement> in = ageInputs();
        Assert.assertEquals(in.size(), 2, "Age min/max inputs not found");
        typeNumber(in.get(0), min);
        typeNumber(in.get(1), max);
    }

    private void typeNumber(WebElement el, int value) {
        scrollIntoView(el);
        el.click();
        el.sendKeys(Keys.chord(Keys.CONTROL, "a"), String.valueOf(value));
        el.sendKeys(Keys.TAB);   // blur, so the app clamps/accepts the value
    }

    private void selectMaritalStatus(String status) {
        WebElement box = driver().findElement(By.xpath("//aside//label[normalize-space()='" + status + "']//input[@type='checkbox']"));
        scrollIntoView(box);
        js().executeScript("arguments[0].click();", box);
    }

    private List<WebElement> openDropdownAndGetOptions(String label) {
        WebElement trigger = driver().findElement(By.xpath("//label[normalize-space()='" + label + "']/following-sibling::div[1]/div[1]"));
        scrollIntoView(trigger);
        trigger.click();
        By optionsBy = By.xpath("//label[normalize-space()='" + label + "']/following-sibling::div[1]//span[contains(@class,'truncate')]");
        new WebDriverWait(driver(), Duration.ofSeconds(20)).until(drv -> !drv.findElements(optionsBy).isEmpty());
        return driver().findElements(optionsBy);
    }

    private WebElement visibleResetButton() {
        for (WebElement b : driver().findElements(By.xpath("//aside//button[normalize-space()='Reset']"))) {
            if (b.isDisplayed()) {
                return b;
            }
        }
        throw new AssertionError("No visible Reset button found");
    }

    /** Clicks "Next" if it exists and is enabled. */
    private boolean goToNextPage() {
        List<WebElement> next = driver().findElements(By.xpath("//button[normalize-space()='Next']"));
        if (next.isEmpty() || !next.get(0).isEnabled()) {
            return false;
        }
        scrollIntoView(next.get(0));
        next.get(0).click();
        waitForResults(0);
        return true;
    }

    // ------------------------------------------------------------------
    // Reading the page
    // ------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> readCards() {
        Object r = js().executeScript(READ_CARDS_JS);
        return r == null ? new ArrayList<>() : (List<Map<String, Object>>) r;
    }

    private int cardCount() {
        Object r = js().executeScript(COUNT_CARDS_JS);
        return r == null ? 0 : ((Number) r).intValue();
    }

    /** Number from "N Members Found", or -1 when the line is not shown (no results). */
    private int totalMembers() {
        Matcher m = Pattern.compile("([\\d,]+)\\s+Members Found").matcher(bodyText());
        return m.find() ? Integer.parseInt(m.group(1).replace(",", "")) : -1;
    }

    private String firstMemberName() {
        List<Map<String, Object>> cards = readCards();
        Assert.assertFalse(cards.isEmpty(), "No members on the unfiltered page, cannot pick a real name to search");
        String name = norm(s(cards.get(0), "name"));
        Assert.assertFalse(name.isEmpty(), "First card has no name");
        return name;
    }

    /** True when there are cards. For an empty result: fail if data was required, else check the empty message. */
    private boolean hasData(String what, List<Map<String, Object>> cards, boolean mustHaveData) {
        if (!cards.isEmpty()) {
            return true;
        }
        if (mustHaveData) {
            Assert.fail("Expected results for " + what + " but the page shows none");
        }
        Assert.assertTrue(bodyText().contains("No members found"),
            "Empty result for " + what + " but no 'No members found' message is shown");
        RunReport.log(">>> NO DATA for " + what + " (empty state shown correctly)");
        return false;
    }

    private Integer parseAge(String personalDetails) {
        Matcher m = Pattern.compile("^(\\d+)\\s*yrs").matcher(personalDetails.trim());
        return m.find() ? Integer.valueOf(m.group(1)) : null;
    }

    // ------------------------------------------------------------------
    // Small utilities
    // ------------------------------------------------------------------

    private JavascriptExecutor js() {
        return (JavascriptExecutor) driver();
    }

    private String bodyText() {
        Object t = js().executeScript("return document.body ? document.body.innerText : '';");
        return t == null ? "" : t.toString();
    }

    private void scrollIntoView(WebElement el) {
        js().executeScript("arguments[0].scrollIntoView({block:'center'});", el);
    }

    private void clickElement(WebElement el) {
        scrollIntoView(el);
        try {
            el.click();
        } catch (Exception e) {
            js().executeScript("arguments[0].click();", el);
        }
    }

    private static String s(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v == null ? "" : v.toString();
    }

    private static String norm(String t) {
        return t == null ? "" : t.trim().replaceAll("\\s+", " ");
    }

    private static String firstWord(String t) {
        return norm(t).split(" ")[0];
    }

    private static void sleep(int millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
