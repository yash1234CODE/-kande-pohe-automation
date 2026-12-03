KANDE POHE UI AUTOMATION - SETUP
================================

1. EXTRACT
   Right-click the ZIP > Extract All, for example to C:\Users\HP\Downloads\
   You get a folder  kande-pohe-automation  that has pom.xml directly inside it.

2. IMPORT INTO ECLIPSE  (File > Import, NOT "Open Projects from File System")
   File > Import... > Maven > Existing Maven Projects > Next
   Root Directory: Browse... and pick the  kande-pohe-automation  folder (the one with pom.xml)
   Make sure /pom.xml is ticked in the list, then click Finish.
   (If Finish stays grey, you picked the wrong folder: pick the one that has pom.xml in it.)
   Wait for Eclipse to finish downloading the libraries (bottom-right progress bar).

3. FILL IN YOUR DETAILS
   Open src/main/resources/config.properties and set:
     baseUrl=        your Kande Pohe site address
     login.user=     your mobile number
     login.password= your password

4. RUN
   Right-click the project > Run As > Maven build...
   Goals: clean test  > Run
   Expected: Tests run: 17 (8 login + 9 search)
   Reports (after every run, old ones are kept):
     test-reports\latest-report.html          <- open this in any browser (newest run)
     test-reports\Test-Report_<date-time>.html  <- one file per run
     test-reports\Test-Report_<date-time>.csv   <- same results for Excel
     target\extent-report.html                  <- older Extent report (deleted by Maven clean)

If a test fails, paste the console from the first FAILED: line to the end.

NEW MODULE: PROFILE -> INBOX  (ProfileInboxTest, 8 tests / 12 runs with data providers)
   Flow: /search -> header profile button -> My Profile (/profile/me) -> header Inbox link (/inbox)
   Run with the main testng.xml (it runs after SearchValueTests) or run the class alone from Eclipse.
   Page objects: HeaderPage (top menu) and InboxPage (Received/Sent, tabs, Messages panel).

MORE MODULES (all start from /search and use the header, run after ProfileInboxTest in testng.xml):
   ShortlistedTest  - header Shortlisted link: Total, cards or empty message, header badge, View Profile
   SettingsTest     - profile menu > Setting: free account = upgrade pop-up, premium = Privacy Settings tabs/options (SAVE never pressed)
   MyProfileTest    - /profile/me: 3 tabs, every section heading, Edit opens form and Cancel closes it (Save never pressed)

API TESTS AND LOAD TEST
  API tests : Right-click project > Run As > Maven build...  Goals: clean test -Dsuite=testng-api.xml
  Load test : set load.confirmed=true in config.properties, then  Goals: clean test -Dsuite=testng-load.xml
  UI tests  : unchanged (Goals: clean test)
  Reports   : test-reports\api\latest-report.html  and  test-reports\load\latest-report.html
  API tests come from the Postman collection: public lists, member pages, access-control checks, search filters.
  They only read data (POST is used just for login and search).
  API tests log in only with login.user. The load test uses the 20 numbers in src\test\resources\load-users.csv
  (at most 20 users). Those are real mobile numbers: do not share this project or commit that file.
