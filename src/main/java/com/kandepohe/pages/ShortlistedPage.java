package com.kandepohe.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;

import java.util.List;

/** The /shortlisted-profiles page (src/pages/ShortlistedProfiles.tsx). Read-only helpers: nothing here removes a shortlist or sends an interest. */
public class ShortlistedPage extends BasePage {

    /**
     * One whole shortlisted card (photo + details + grey action bar).
     * Do NOT use rounded-sm / mb-4 alone: the photo, the "Total" header and the action bar share them.
     */
    private static final String CARD_XPATH =
            "//main//div[contains(@class,'shadow-sm') and contains(@class,'overflow-hidden')"
          + " and .//span[normalize-space()='Personal Details']]";

    private final By totalValue = By.xpath("//main//span[normalize-space()='Total :']/following-sibling::span");
    private final By loading = By.xpath("//div[normalize-space()='Loading shortlisted profiles...']");
    private final By emptyMessage = By.xpath("//div[normalize-space()='No shortlisted profiles found.']");
    private final By viewProfileButtons = By.xpath("//main//button[normalize-space()='View Profile']");
    private final By names = By.xpath("//main//h2//span[contains(@class,'text-[#337ab7]')]");
    private final By cards = By.xpath(CARD_XPATH);

    public ShortlistedPage(WebDriver driver) {
        super(driver);
    }

    public boolean isOnPage() {
        return currentUrl().contains("/shortlisted-profiles");
    }

    /** Waits for the "Total :" bar and for the list to finish loading. */
    public ShortlistedPage waitUntilLoaded() {
        visible(totalValue);
        try {
            wait.until(d -> d.findElements(loading).stream().noneMatch(e -> {
                try { return e.isDisplayed(); } catch (Exception x) { return false; }
            }));
        } catch (Exception ignored) {
            // still loading: tests report what they see
        }
        return this;
    }

    public int total() {
        String t = text(totalValue);
        return t.matches("\\d+") ? Integer.parseInt(t) : -1;
    }

    public int cardCount() {
        return driver.findElements(viewProfileButtons).size();
    }

    public boolean hasEmptyMessage() {
        return isDisplayed(emptyMessage);
    }

    public List<WebElement> nameElements() {
        return driver.findElements(names);
    }

    public String firstName() {
        return nameElements().get(0).getText().trim();
    }

    public void clickFirstViewProfile() {
        click(By.xpath("(//main//button[normalize-space()='View Profile'])[1]"));
    }

    /** Detail rows (Personal Details, Marital Status, ...) shown on the first card. */
    public boolean firstCardHasLabel(String label) {
        return isDisplayed(By.xpath("(" + CARD_XPATH + ")[1]//span[normalize-space()='" + label + "']"));
    }

    /** Value shown next to a label on the first card, e.g. "Never Married". Empty string if not found. */
    public String firstCardValue(String label) {
        return cardValue(0, label);
    }

    /** Value next to a label on the card at the given 0-based position. Empty string if not found. */
    public String cardValue(int index, String label) {
        List<WebElement> all = driver.findElements(cards);
        if (index >= all.size()) return "";
        List<WebElement> found = all.get(index).findElements(By.xpath(
                ".//span[normalize-space()='" + label + "']/following-sibling::span[1]"));
        return found.isEmpty() ? "" : found.get(0).getText().trim();
    }

    /** Number of cards that are missing the given label row. */
    public int cardsMissingLabel(String label) {
        int missing = 0;
        for (WebElement card : driver.findElements(cards)) {
            if (card.findElements(By.xpath(".//span[normalize-space()='" + label + "']")).isEmpty()) missing++;
        }
        return missing;
    }

    /** Every card should have one of: Send Interest, Cancel Interest, or the Connected text. Returns how many cards lack all three. */
    public int cardsWithoutInterestControl() {
        int missing = 0;
        for (WebElement card : driver.findElements(cards)) {
            boolean ok = !card.findElements(By.xpath(
                    ".//button[starts-with(normalize-space(),'Send Interest') or starts-with(normalize-space(),'Cancel Interest')"
                    + " or starts-with(normalize-space(),'Sending') or starts-with(normalize-space(),'Canceling')]"
                    + " | .//span[starts-with(normalize-space(),'Connected')]")).isEmpty();
            if (!ok) missing++;
        }
        return missing;
    }
}
