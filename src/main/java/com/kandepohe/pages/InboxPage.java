package com.kandepohe.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** The /inbox page (src/pages/Inbox.tsx): Received/Sent sidebar, All/Accepted/Not Interested tabs, Messages panel. */
public class InboxPage extends BasePage {

    public static final String RECEIVED = "Received Interests";
    public static final String SENT = "Sent Interests";

    private final By loading = By.xpath("//div[normalize-space()='Loading...']");
    private final By interestCards = By.xpath("//main//h3[contains(@class,'text-[#337ab7]')]");
    private final By emptyMessage = By.xpath("//main//p[starts-with(normalize-space(),'There are no') and contains(.,'interests found')]");
    private final By messagesHeading = By.xpath("//aside//h2[normalize-space()='Messages']");
    private final By chatSearch = By.xpath("//aside//input[@placeholder='Search...']");

    public InboxPage(WebDriver driver) {
        super(driver);
    }

    public boolean isOnInboxPage() {
        return currentUrl().contains("/inbox");
    }

    /** Waits until the page is drawn (both sidebar buttons visible) and the interest list finished loading. */
    public InboxPage waitUntilLoaded() {
        visible(sidebar(RECEIVED));
        visible(sidebar(SENT));
        waitForListToFinish();
        return this;
    }

    private void waitForListToFinish() {
        try {
            wait.until(d -> d.findElements(loading).stream().noneMatch(e -> {
                try { return e.isDisplayed(); } catch (Exception x) { return false; }
            }));
        } catch (Exception ignored) {
            // list still loading: tests will report what they see
        }
    }

    // ---- sidebar: Received / Sent ----

    private By sidebar(String label) {
        return By.xpath("//aside//button[normalize-space()='" + label + "']");
    }

    public InboxPage selectSidebar(String label) {
        click(sidebar(label));
        waitForListToFinish();
        return this;
    }

    public boolean isSidebarActive(String label) {
        String cls = visible(sidebar(label)).getDomAttribute("class");
        return cls != null && cls.contains("bg-[#EA0B44]");
    }

    // ---- tabs: All / Accepted / Not Interested ----

    private By tab(String label) {
        return By.xpath("//main//div[contains(@class,'overflow-x-auto')]//button[normalize-space()='" + label + "']");
    }

    public InboxPage selectTab(String label) {
        click(tab(label));
        waitForListToFinish();
        return this;
    }

    public boolean isTabActive(String label) {
        String cls = visible(tab(label)).getDomAttribute("class");
        return cls != null && cls.contains("border-t-[#FF5A60]");
    }

    // ---- list ----

    public int interestCount() {
        return driver.findElements(interestCards).size();
    }

    public boolean hasEmptyMessage() {
        return isDisplayed(emptyMessage);
    }

    public String emptyMessageText() {
        return text(emptyMessage);
    }

    // ---- Messages panel (right side, only at 1024 px width or more) ----

    public boolean isMessagesPanelShown() {
        return isDisplayed(messagesHeading);
    }

    public boolean isChatSearchShown() {
        return isDisplayed(chatSearch);
    }

    public InboxPage selectChatFilter(String label) {
        click(By.xpath("//aside[.//h2[normalize-space()='Messages']]//button[normalize-space()='" + label + "']"));
        return this;
    }

    public boolean isChatFilterActive(String label) {
        String cls = visible(By.xpath("//aside[.//h2[normalize-space()='Messages']]//button[normalize-space()='"
                + label + "']")).getDomAttribute("class");
        return cls != null && cls.contains("text-brand-primary") && cls.contains("border-brand-primary");
    }
}
