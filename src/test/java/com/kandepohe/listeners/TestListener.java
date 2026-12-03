package com.kandepohe.listeners;

import com.aventstack.extentreports.ExtentTest;
import com.kandepohe.base.DriverFactory;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.testng.IConfigurationListener;
import org.testng.ITestContext;
import org.testng.ITestListener;
import org.testng.ITestResult;

/**
 * Extent report + screenshot on failure + clear console lines.
 * Every method is wrapped in try/catch so the report can NEVER crash the test run.
 */
public class TestListener implements ITestListener, IConfigurationListener {

    @Override
    public void onStart(ITestContext context) {
        RunReport.begin(context.getSuite().getName());
    }

    @Override
    public void onTestStart(ITestResult result) {
        System.out.println(">>> START: " + result.getMethod().getMethodName());
        RunReport.captureEnvironment(DriverFactory.get());   // browser name/version, only read once
        try {
            ExtentManager.set(ExtentManager.instance().createTest(name(result)));
        } catch (Exception e) {
            System.out.println("(report) " + e);
        }
    }

    @Override
    public void onTestSuccess(ITestResult result) {
        System.out.println(">>> PASSED: " + result.getMethod().getMethodName());
        try {
            ExtentTest test = ExtentManager.get();
            if (test != null) test.pass("Passed");
        } catch (Exception e) {
            System.out.println("(report) " + e);
        }
        RunReport.add(result, "PASSED", null, null);
    }

    @Override
    public void onTestFailure(ITestResult result) {
        String method = result.getMethod().getMethodName();
        Throwable error = result.getThrowable();
        System.out.println(">>> FAILED: " + method + " -> " + (error != null ? error.getMessage() : "no message"));
        markSearchFailure(result, method, error);

        String b64 = null;
        String pageUrl = null;
        try {
            WebDriver driver = DriverFactory.get();
            if (driver != null) {
                pageUrl = driver.getCurrentUrl();
                if (driver instanceof TakesScreenshot) {
                    b64 = ((TakesScreenshot) driver).getScreenshotAs(OutputType.BASE64);
                }
            }
        } catch (Exception e) {
            System.out.println("(report) could not take screenshot for " + method + " (browser may be closed)");
        }
        try {
            ExtentTest test = ExtentManager.get();
            if (test != null && error != null) test.fail(error);
            if (test != null && b64 != null) {
                test.addScreenCaptureFromBase64String(b64, "Failure screenshot");
            }
        } catch (Exception e) {
            System.out.println("(report) could not attach screenshot for " + method);
        }
        RunReport.add(result, "FAILED", b64, pageUrl);
    }

    @Override
    public void onTestSkipped(ITestResult result) {
        Throwable t = result.getThrowable();
        String reason = (t != null && t.getMessage() != null) ? t.getMessage() : "Skipped";
        System.out.println(">>> SKIPPED: " + result.getMethod().getMethodName() + " -> " + reason);
        try {
            ExtentTest test = ExtentManager.get();
            if (test == null) {
                test = ExtentManager.instance().createTest(name(result));
            }
            test.skip(reason);
        } catch (Exception e) {
            System.out.println("(report) " + e);
        }
        RunReport.add(result, "SKIPPED", null, null);
    }

    /** A search page set-up step (for example opening /search) failed, so its tests were skipped. */
    @Override
    public void onConfigurationFailure(ITestResult result) {
        String method = result.getMethod().getMethodName();
        if (!"loginOnce".equals(method)) {   // a login problem is not a search page problem
            markSearchFailure(result, method, result.getThrowable());
        }
    }

    /** Any failure inside a Search* test class means "the search page failed" -> dashboard checks will run. */
    private static void markSearchFailure(ITestResult result, String method, Throwable error) {
        String cls = result.getTestClass().getRealClass().getSimpleName();
        if (cls.startsWith("Search")) {
            RunState.markSearchFailed(cls + "." + method + (error != null ? " -> " + error.getMessage() : ""));
            System.out.println(">>> Search page problem noted. The dashboard checks will run after the search tests.");
        }
    }

    @Override
    public void onFinish(ITestContext context) {
        try {
            ExtentManager.instance().flush();
        } catch (Exception e) {
            System.out.println("(report) could not write extent-report.html: " + e);
        }
        RunReport.write();   // test-reports/Test-Report_<date>.html + .csv + latest-report.html
    }

    private static String name(ITestResult result) {
        String desc = result.getMethod().getDescription();
        return (desc != null && !desc.isEmpty()) ? desc : result.getMethod().getMethodName();
    }
}
