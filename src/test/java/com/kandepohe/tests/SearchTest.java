package com.kandepohe.tests;

import com.kandepohe.pages.SearchPage;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/**
 * ONE smooth flow in ONE browser:
 * login once (LoggedInBaseTest) -> search page -> every search test -> browser closes at the end.
 * The password is typed only once. Tests run in the order of their priority numbers.
 */
public class SearchTest extends LoggedInBaseTest {

    private SearchPage search;

    @BeforeMethod(alwaysRun = true)
    public void openSearchPage() {
        // Same browser, already logged in: just (re)load the search page.
        search = new SearchPage(driver()).open();
    }

    @Test(priority = 1, description = "TC_FLOW_001 - after login the search page opens")
    public void searchPageOpensAfterLogin() {
        Assert.assertTrue(search.isOnSearchPage(), "Actual URL: " + search.currentUrl());
        Assert.assertFalse(search.hasError(), "Search page should not show a fetch error");
    }

    @Test(priority = 2, description = "TC_FLOW_002 - default search lists members")
    public void defaultSearchShowsMembers() {
        Assert.assertTrue(search.memberCount() > 0, "Expected at least one member card by default");
        Assert.assertTrue(search.hasMembersFoundText(), "'Members Found' count should be shown");
    }

    @Test(priority = 3, description = "TC_FLOW_003 - search by city using the Search button")
    public void searchByCity() {
        search.searchFor("Pune");
        Assert.assertFalse(search.hasError(), "Search should not fail");
        Assert.assertTrue(search.memberCount() > 0 || search.hasEmptyMessage(),
                "Should show member cards or the 'No members found' message");
    }

    @Test(priority = 4, description = "TC_FLOW_004 - search by city using the Enter key")
    public void searchByCityWithEnterKey() {
        search.searchWithEnter("Nagpur");
        Assert.assertFalse(search.hasError(), "Search should not fail");
        Assert.assertTrue(search.memberCount() > 0 || search.hasEmptyMessage(),
                "Should show member cards or the 'No members found' message");
    }

    @Test(priority = 5, description = "TC_FLOW_005 - nonsense term shows 'No members found'")
    public void nonsenseTermShowsNoMembers() {
        String term = "zzzxqwy123";
        search.searchFor(term);
        Assert.assertEquals(search.memberCount(), 0, "No cards expected for a nonsense term");
        Assert.assertTrue(search.getEmptyMessage().contains(term), "Actual: " + search.getEmptyMessage());
    }

    @Test(priority = 6, description = "TC_FLOW_006 - age filter 25 to 30 applies without errors")
    public void ageFilterApplies() {
        search.setAgeRange(25, 30);
        Assert.assertEquals(search.getAgeMinValue(), "25");
        Assert.assertEquals(search.getAgeMaxValue(), "30");
        Assert.assertFalse(search.hasError(), "Filtering by age should not fail");
        Assert.assertTrue(search.memberCount() > 0 || search.hasEmptyMessage(),
                "Should show member cards or the 'No members found' message");
    }

    @Test(priority = 7, description = "TC_FLOW_007 - marital status filter applies without errors")
    public void maritalStatusFilterApplies() {
        search.selectMaritalStatus("Never Married");
        Assert.assertFalse(search.hasError(), "Filtering by marital status should not fail");
        Assert.assertTrue(search.memberCount() > 0 || search.hasEmptyMessage(),
                "Should show member cards or the 'No members found' message");
    }

    @Test(priority = 8, description = "TC_FLOW_008 - Reset clears text and age filters")
    public void resetClearsFilters() {
        search.searchFor("Pune");
        search.setAgeRange(25, 30);
        search.resetFilters();
        Assert.assertEquals(search.getSearchText(), "", "Search text should be cleared");
        Assert.assertEquals(search.getAgeMinValue(), "18");
        Assert.assertEquals(search.getAgeMaxValue(), "65");
    }

    @Test(priority = 9, description = "TC_FLOW_009 - View Profile opens the profile page")
    public void viewProfileOpensProfilePage() {
        if (search.memberCount() == 0) {
            throw new SkipException("No members on the search page to open");
        }
        search.openFirstProfile();
        Assert.assertTrue(search.waitForUrlContains("/profile/"), "Actual URL: " + search.currentUrl());
    }
}
