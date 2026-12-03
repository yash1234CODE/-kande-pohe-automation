package com.kandepohe.listeners;

/** Remembers during the run whether the search page failed, so the dashboard checks know if they must run. */
public final class RunState {

    private static volatile boolean searchFailed;
    private static volatile String reason = "";

    private RunState() { }

    public static synchronized void markSearchFailed(String why) {
        if (!searchFailed) {
            searchFailed = true;
            reason = why == null ? "" : why;
        }
    }

    public static boolean isSearchFailed() {
        return searchFailed;
    }

    public static String reason() {
        return reason;
    }
}
