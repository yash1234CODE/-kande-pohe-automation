package com.kandepohe.listeners;

import com.aventstack.extentreports.ExtentReports;
import com.aventstack.extentreports.ExtentTest;
import com.aventstack.extentreports.reporter.ExtentSparkReporter;

/** One HTML report for the run: target/extent-report.html */
public final class ExtentManager {

    private static ExtentReports reports;
    private static final ThreadLocal<ExtentTest> CURRENT = new ThreadLocal<>();

    private ExtentManager() { }

    public static synchronized ExtentReports instance() {
        if (reports == null) {
            ExtentSparkReporter spark = new ExtentSparkReporter("target/extent-report.html");
            spark.config().setDocumentTitle("Kande Pohe Automation");
            spark.config().setReportName("Login and Search Tests");
            reports = new ExtentReports();
            reports.attachReporter(spark);
        }
        return reports;
    }

    public static void set(ExtentTest test) {
        CURRENT.set(test);
    }

    public static ExtentTest get() {
        return CURRENT.get();
    }
}
