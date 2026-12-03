package com.kandepohe.tests;

import com.kandepohe.base.DriverFactory;
import com.kandepohe.config.ConfigReader;
import com.kandepohe.pages.LoginPage;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Login tests. Each test gets a fresh browser so sessions don't leak between tests. */
public class LoginTest {

    private LoginPage login;

    @BeforeMethod(alwaysRun = true)
    public void openLoginPage() {
        login = new LoginPage(DriverFactory.init()).open();
    }

    @AfterMethod(alwaysRun = true)
    public void closeBrowser() {
        DriverFactory.quit();
    }

    private String user() {
        String u = ConfigReader.get("login.user");
        if (u.isEmpty()) throw new SkipException("Set login.user in config.properties");
        return u;
    }

    private String password() {
        String p = ConfigReader.get("login.password");
        if (p.isEmpty()) throw new SkipException("Set login.password in config.properties");
        return p;
    }

    @Test(groups = {"smoke"}, description = "TC_LOGIN_001 - login page shows mobile, password and Login button")
    public void loginPageLoads() {
        Assert.assertTrue(login.isLoginFormShown(), "Login form is not fully visible");
    }

    @Test(groups = {"smoke"}, description = "TC_LOGIN_002 - valid login opens the site")
    public void validLogin() {
        login.login(user(), password());
        Assert.assertTrue(login.waitForLoggedIn(), "Not redirected after login. URL: " + login.currentUrl());
    }

    @Test(groups = {"smoke"}, description = "TC_LOGIN_003 - valid login saves a token in localStorage")
    public void loginStoresToken() {
        login.login(user(), password());
        Assert.assertTrue(login.waitForLoggedIn(), "Not redirected after login. URL: " + login.currentUrl());
        Assert.assertTrue(login.hasTokenInLocalStorage(), "No token found in localStorage");
    }

    @Test(groups = {"regression"}, description = "TC_LOGIN_004 - empty mobile and password are rejected")
    public void emptyFieldsRejected() {
        login.clickLogin();
        Assert.assertTrue(login.staysOnLoginPage(), "Logged in with empty fields!");
    }

    @Test(groups = {"regression"}, description = "TC_LOGIN_005 - empty password is rejected")
    public void emptyPasswordRejected() {
        login.enterUser(user()).clickLogin();
        Assert.assertTrue(login.staysOnLoginPage(), "Logged in with empty password!");
    }

    @Test(groups = {"regression"}, description = "TC_LOGIN_006 - empty mobile is rejected")
    public void emptyMobileRejected() {
        login.enterPassword(password()).clickLogin();
        Assert.assertTrue(login.staysOnLoginPage(), "Logged in with empty mobile!");
    }

    @Test(groups = {"regression"}, description = "TC_LOGIN_007 - wrong password is rejected")
    public void wrongPasswordRejected() {
        login.login(user(), "WrongPass@999");
        Assert.assertTrue(login.staysOnLoginPage(), "Logged in with a wrong password!");
    }

    @Test(groups = {"regression"}, description = "TC_LOGIN_008 - unregistered mobile is rejected")
    public void unregisteredUserRejected() {
        login.login(ConfigReader.get("unregistered.user"), "Test@12345");
        Assert.assertTrue(login.staysOnLoginPage(), "Logged in with an unregistered number!");
    }
}
