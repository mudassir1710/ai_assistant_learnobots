# LearnOBot demonstration and verification

Use only approved synthetic data. Planned verification and independent documentation review are complete. The [acceptance report](LearnOBot_Final_Acceptance_Report.md#release-review) records the limitations Mudassir accepted as development lead. The commands below are for an optional repeat from the repository root on Windows.

## Final verification results

| Check | Recorded result |
| --- | --- |
| Automated suites | **256 reported passes** across offline backend (183), frontend (61) and isolated MySQL (12). The MySQL batch had 0 failures, 0 errors and 0 skips. |
| Frontend quality | ESLint reported 0 errors and 0 warnings. The production build passed. |
| Live setup | Mudassir started both servers, accessed Admin, created a demo course, uploaded two synthetic TXT files, and created and selected a synthetic learner. |
| Live chat | Correct course-grounded Quasarbadge answers, a correct follow-up and a correct recursion answer labeled **General knowledge**. Conversations persisted after refresh. |
| Live dashboard | One completed material showed 50%. Following the **Lumen-Module.txt** recommendation and completing the second material brought progress to 100%. Progress remained saved after refresh. |
| NFR-2 | Browser Resource Timing for `/api/chat` recorded **1.038 s, 0.817 s and 0.950 s**. Mean 0.935 s, median 0.950 s, minimum 0.817 s, maximum 1.038 s. **3/3 (100%)** were within 10 seconds. |

These three browser request durations describe a small local demonstration. They do not isolate provider time or guarantee performance elsewhere. The optional Finch runner below uses different data and its own HTTP timer. Keep any future results separate.

**History observations.** Initial learner history requests returned HTTP 403. Existing chats loaded after refresh. The cause is unconfirmed. Reopened grounded answers kept their text and grounding labels but omitted the original citation references. For a demonstration, inspect citations on a new grounded answer before reopening it.

**Review scope.** The [matrix](LearnOBot_Requirements_Traceability_Matrix.md) records 63 verified, 3 partial, 0 pending and 0 failed requirements. FR-31, FR-44 and NFR-8 remain partial. Learner selection does not authenticate identity. Use approved synthetic materials because prompt injection remains possible.

## Offline rehearsal

Use the cached dependencies. No database or AI key is needed. Run this **before** an isolated database batch because Surefire replaces reports with the same names.

```powershell
Set-Location backend
$env:SPRING_DATASOURCE_URL = 'disabled'
$env:GROQ_API_KEY = $null
$env:DB_PASSWORD = $null
$env:ADMIN_API_KEY = $null
.\mvnw.cmd -o '-Dpdfbox.fontcache=target' test
.\mvnw.cmd -o '-Dtest=OfflineChatServer#measureRejections' test
Set-Location ..\frontend
$env:VITE_API_URL = 'http://localhost:8080'
npm.cmd test
npm.cmd run lint
npm.cmd run build
node tests/dashboard.browser.mjs
```

Stop on a failure. The timed test runs a synthetic loopback server with the real MVC validation path. The Chrome check uses simulated responses. Neither measures live AI performance.

## Consolidated MySQL batch

**Completed with 12 passes. Any repeat requires explicit authorization.** Use a fresh PowerShell window. Confirm the server is local and the account has access only to `learnobotsprinttest`. Use the existing dedicated account. Hibernate can add the nullable `materials.indexing_failed` column. Startup can backfill stale embeddings. Some tests exercise real commits and remove their own synthetic fixtures. This batch disables Groq. Copy the entire block together.

```powershell
$ErrorActionPreference = 'Stop'
$expected = [ordered]@{
    BackendApplicationTests = 1
    ChatSessionRepositoryTests = 1
    ChatTransactionTests = 2
    MaterialTransactionTests = 3
    LearnerTransactionTests = 3
    DashboardMysqlTests = 2
}

Push-Location 'C:\Users\Mudassir\LearnOBot-Development\LearnOBot-FinalSprint\backend'
try {
    $env:GROQ_API_KEY = $null
    $env:ADMIN_API_KEY = $null
    $env:SPRING_APPLICATION_JSON = $null
    $env:SPRING_DATASOURCE_URL = 'jdbc:mysql://localhost:3306/learnobotsprinttest'
    $env:SPRING_DATASOURCE_USERNAME = 'learnobots_sprint'
    $env:DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Sprint database password' -AsSecureString)).Password
    if (-not $env:DB_PASSWORD) { throw 'Sprint password is required.' }
    $env:SPRING_DATASOURCE_PASSWORD = $env:DB_PASSWORD
    $selection = $expected.Keys -join ','
    $start = [DateTime]::UtcNow
    .\mvnw.cmd -o "-Dtest=$selection" '-Dpdfbox.fontcache=target' test
    if ($LASTEXITCODE -ne 0) { throw 'Maven failed. Review the local output.' }

    foreach ($name in $expected.Keys) {
        $file = Get-Item -LiteralPath "target/surefire-reports/TEST-com.learnobots.backend.$name.xml"
        if ($file.LastWriteTimeUtc -lt $start) { throw "Stale report for $name" }
        $suite = ([xml](Get-Content -LiteralPath $file.FullName -Raw)).testsuite
        if ($suite.name -ne "com.learnobots.backend.$name" -or [int]$suite.tests -ne $expected[$name] -or
            $suite.failures -ne '0' -or $suite.errors -ne '0' -or $suite.skipped -ne '0') {
            throw "Unexpected test result for $name"
        }
        Write-Output "$name passed $($suite.tests) tests"
    }
    Write-Output 'Sprint MySQL verification passed all 12 tests in 6 suites.'
} finally {
    $env:SPRING_DATASOURCE_PASSWORD = $null
    $env:DB_PASSWORD = $null
    Pop-Location
}
```

Keep the terminal summary and the six local Surefire counts. Avoid sharing full XML, which can contain environment metadata. Do not treat a skipped class or a previous report as a pass.

## Authorized live demonstration

The following **optional Finch exercise** checks one file and scripted prompts. The final manual demonstration used two TXT files, Quasarbadge and recursion. Its results are recorded [above](#final-verification-results).

**Requires separate approval for both the isolated database and external Groq requests.** Confirm the synthetic text below is approved for transmission. Never use a real learner or private course. The service sends the question, recent turns and selected passages to the provider. Costs or rate limits may apply. The runner makes three chat requests, each of which can include a fallback provider call.

### Start the isolated server

In a fresh terminal, use the existing authorized provider key from the local environment or the private prompt. Stop if the selected port is already occupied. Keep this terminal private.

```powershell
Set-Location backend
$env:SPRING_APPLICATION_JSON = $null
$env:SPRING_DATASOURCE_URL = 'jdbc:mysql://localhost:3306/learnobotsprinttest'
$env:SPRING_DATASOURCE_USERNAME = 'learnobots_sprint'
$env:FRONTEND_ORIGINS = 'http://localhost:5173'
$env:MATERIALS_STORAGE_DIR = 'uploads/sprint-demo'
try {
    $env:DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Sprint database password' -AsSecureString)).Password
    $env:SPRING_DATASOURCE_PASSWORD = $env:DB_PASSWORD
    $env:ADMIN_API_KEY = [Net.NetworkCredential]::new('', (Read-Host 'Demo admin key' -AsSecureString)).Password
    if (-not $env:GROQ_API_KEY) {
        $env:GROQ_API_KEY = [Net.NetworkCredential]::new('', (Read-Host 'Authorized Groq key' -AsSecureString)).Password
    }
    if (-not $env:DB_PASSWORD -or -not $env:ADMIN_API_KEY -or -not $env:GROQ_API_KEY) { throw 'Missing runtime value.' }
    .\mvnw.cmd -o spring-boot:run '-Dspring-boot.run.arguments=--server.port=18080 --server.address=127.0.0.1 --chat.allow-loopback-http=true'
} finally {
    $env:DB_PASSWORD = $null
    $env:SPRING_DATASOURCE_PASSWORD = $null
    $env:ADMIN_API_KEY = $null
    $env:GROQ_API_KEY = $null
}
```

In a second window run the following. Open `http://localhost:5173` in a fresh browser profile.

```powershell
Set-Location frontend
$env:VITE_API_URL = 'http://localhost:18080'
npm.cmd run dev -- --host localhost --port 5173 --strictPort
```

### Demonstrate the system

1. Check **Server connected** and the course list. Show rejection of a wrong demo key, then unlock **Admin** privately. Create the synthetic learner **Demo Finch** with an unused address ending in `@example.test`. Create a new course named **Sprint Loop Lab**.
2. Save the following approved fixture as UTF-8 `finch.txt`. Upload only this file to that course with the title **Finch Notes**. Check that indexing succeeded. A failed index must display a warning. Do not proceed with that record.

```text
The Finch loop prints a star three times. Each iteration prints one star. The loop stops after the third iteration.
```

3. Lock Admin. Identify the three numeric IDs using the public lists at `/api/courses`, `/api/learners` and `/api/courses/{courseId}/materials` on `http://localhost:18080`. Verify the server is the newly started isolated instance. In a third terminal at the repository root run the following once.

```powershell
$course = Read-Host 'Sprint Loop Lab ID'
$learner = Read-Host 'Demo Finch ID'
$material = Read-Host 'Finch Notes material ID'
node scripts/Measure-LiveChat.mjs --approved-live $course $learner $material
if ($LASTEXITCODE) { throw 'Inspect the failed check or performance target before retrying.' }
```

4. The runner checks a three-iteration answer with the exact material ID, title and page 1, a follow-up in the same session, and a new general question about Japan with no citations. It rereads the session list and the four saved messages using its own in-memory cookie. A separate browser cannot open those sessions. The script checks specific terms and response fields. For a visible demonstration, repeat the prompts in Learn only if those extra requests are authorized.
5. In Learn select **Demo Finch** and the course. Use **New chat** to mark the material in progress, open Dashboard and return via a recommendation. Show the completion percentage after saving **Completed**. Recommendations depend on the entire catalog. An empty list is expected only when no unfinished material remains. Switch learners and show isolation, then select Anonymous.
6. Record date, OS, JDK, model, network conditions, sample count, each latency, median, range and percentage at or below 10,000 ms. The Node runner timer covers each local HTTP chat POST through body receipt, including provider work, without page rendering. Record failures separately. A missing sample, failed content check or slow answer prevents a full pass. Do not substitute simulated timings.

   For a separate browser measurement, open Developer Tools before sending authorized questions. In the Network panel, identify each `POST /api/chat`. Read its duration from browser Resource Timing, excluding preflight and history requests. Divide milliseconds by 1,000 for seconds. Record the mean as well as the median, minimum, maximum and number within ten seconds. Keep only timings and sanitized outcomes. Avoid exporting cookies, headers or response bodies.

7. Lock Admin, close the profile and stop both servers with Ctrl+C. Close the shells. Leave synthetic data for review unless removal is approved.

## Viva topics

- Explain why learner selection filters data but cannot authenticate a student. Contrast this with browser ownership and admin key enforcement.
- Trace PDF page numbers through chunking, hybrid ranking, evidence checks and citation persistence. Explain the two general-answer paths.
- Describe the transaction boundary around a chat turn, the order of locks and how file rollback differs from database rollback.
- Calculate recommendations for a tie, an empty course and a missing progress record. Explain the denominator for overall progress.
- Distinguish simulated tests, isolated MySQL, live browser request durations and the optional Node timer. Explain why a 30-second read timeout cannot prove the 10-second target.
