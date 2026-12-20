# LearnOBot Phase 2B | Chat session ownership and access control

**Local review candidate · 20 December 2026**

The browser that created a chat can continue it after refresh. A second browser with the same course, session and learner IDs receives 403. The offline two-browser check passed. **MySQL integration remains pending** until the separate schema and dedicated account are confirmed. Browser possession establishes access to a synthetic conversation only. FR-44 remains partially implemented.

## Review boundary

- Verified `C:\Users\Mudassir\LearnOBot-Development\LearnOBot-Phase2B`, branch `fix/phase-2b-session-ownership` and exact HEAD `8b6adba18f36a7b0ad7aecdbb9627b7631dd58dd` before edits. Git porcelain including untracked files was empty. Used a command-scoped safe directory for this linked worktree under the sandbox account.
- Implementation and tests are in `a6b19e4496a7dfc75c381bb293139639c50a8ae1`. The documentation commit contains this report and the README changes. The commands below include both commits in the review diff.
- No push, PR, changes to main, live AI requests, connections to MySQL, prior schema changes or Phase 2C work. The admin interceptor, Phase 2A regression tests, ranking, persistence transaction boundaries and dependency files are unchanged.
- The supplied Phase 2A verification (67 backend passes, one live skip, 21 frontend passes and isolated MySQL course checks) is historical. The Phase 2B totals below exclude database checks.

```powershell
Set-Location 'C:\Users\Mudassir\LearnOBot-Development\LearnOBot-Phase2B'
$base = '8b6adba18f36a7b0ad7aecdbb9627b7631dd58dd'
git status --short --branch
git log --oneline "$base..HEAD"
git diff --check $base HEAD
git diff --name-status $base HEAD
git diff $base HEAD
New-Item -ItemType Directory -Force -Path backend/target | Out-Null
git diff --binary --output=backend/target/LearnOBot_Phase_2B.diff $base HEAD
```

The exported diff is a local review artifact under the ignored build directory. Regenerate it after a clean build if necessary.

## Baseline inspection and API changes

At the approved commit, `ChatController` passed JSON and ID parameters directly to `ChatService`. A course match and a session ID sufficed for an anonymous continuation. `checkOwner` compared only a non-null stored learner ID. A caller could supply an ID, but no learner authentication occurred. Listing used the learner ID alone. Message reads excluded anonymous sessions but relied on a matching learner ID for linked chats. `ChatSession` had no credential metadata.

`ChatView.tsx` sent `learnerId: null` and reused locally stored session IDs. `api.ts` had no cross-origin credential option. `storage.ts` kept up to 50 conversations and the admin key stayed in memory. The UI reads its own cache and does not call either server history endpoint.

| Request | Phase 2A | Phase 2B |
| --- | --- | --- |
| POST `/api/chat`, null session ID | Created a session after generation | Validates course and optional learner. A successful new session uses an active browser credential or sets a fresh cookie. Invalid or expired values cannot choose the new credential. |
| POST `/api/chat`, existing ID | Course mismatch 400, unknown session 404, optional learner check | Requires active browser proof plus the stored course and exact learner association, including null. Missing, unknown, expired, legacy, foreign or mismatched access gets the same 403. No replacement cookie or automatic new session. |
| GET `/api/chat/sessions?learnerId=…` | All sessions for the supplied learner | Requires a valid cookie. The query filters by learner, hash and future expiry, newest ID first. Missing learner gives 400. A valid browser with no matching rows gets an empty list. |
| GET `/api/chat/sessions/{id}/messages?learnerId=…` | Linked session plus matching learner ID | Requires an active matching browser and a matching, non-null learner. Anonymous, unknown and inaccessible rows give 403. |

`ChatRequest` retains `courseId`, `message`, `sessionId` and `learnerId`. `ChatResponse` retains `sessionId`, `answer`, `grounded` and `sources`. `SessionSummary` and `MessageView` are unchanged. No credential or digest enters these DTOs. Existing clients must preserve a cookie jar, use JSON, send an accepted POST Origin and retain the original associations. Successful chat responses use `Cache-Control: no-store`. Unsupported content types give 415. Spring may reject cross-origin requests before the controller with its own generic response.

## How ownership works

1. `ChatOwnership` generates 32 bytes with Java `SecureRandom` and encodes them as 64 lowercase hex characters. Only the browser receives the opaque value, in a host-only cookie named `learnobots_chat` with HttpOnly, SameSite Strict, path `/api/chat` and Max-Age 2,592,000 seconds. The controller releases a newly prepared cookie only on success. There is no credential in application URLs, request JSON, reply JSON, browser script storage or application logging.
2. The server computes SHA-256 over the ASCII token. A candidate must have the expected syntax and an existing, unexpired digest in persistence. Duplicate credential cookies are refused. The earliest active deadline is reused across new chats without extending access. New credentials have a fixed 30-day server deadline. The server enforces expiry even when a client retains an old cookie.
3. Continuation checks active proof and the target row's non-null metadata, expiry, digest with `MessageDigest.isEqual`, learner with null-safe equality and course. All precede private message reads, retrieval, Groq and writes. Failed generation still creates no empty session. History uses the same access checks and additionally excludes anonymous rows. The permission check occurs when the request is processed.
4. HTTPS sets Secure. HTTP is disabled by default. The opt-in `chat.allow-loopback-http=true` requires server name `localhost` and both socket addresses on loopback. The test server binds only to loopback. Use `http://localhost:5173` and `http://localhost:8080` in the browser. Never enable this exception on a public endpoint or proxy.
5. Only the chat controller opts into credentialed CORS for `http://localhost:5173`. POST requires one matching Origin or the exact same HTTPS origin, with `application/json`. Browser fetch uses `credentials: 'include'` for chat. Admin credentials and all other CORS mappings are unchanged.
6. A continuation 403 keeps the local session ID and transcript, marks the copy read-only, explains the loss of access and offers **Start a new chat**. The UI sends no automatic retry. Starting over creates a separate conversation.

## Data and SRS traceability

The JPA mapping adds nullable `owner_token_hash` (32 binary bytes), nullable `owner_expires_at` (Java `Instant`) and the non-unique `idx_chat_owner_expiry` index over both columns on `chat_session`. Both fields are excluded from JSON and from JPA updates. No ownership table, raw token column, backfill, data deletion or reassignment was introduced. Existing rows with missing proof stay intact and inaccessible. The existing Hibernate `ddl-auto=update` setting applies only when a database context is started. Physical MySQL DDL and timestamp round trips await isolated verification.

| Requirement from the supplied scope | Implementation and limit |
| --- | --- |
| FR-5 | Existing request and response fields, JSON-only POST, explicit credential transport and safe access denials. |
| FR-21–23 | New browser-bound sessions, saved exchanges after successful generation and same-browser follow-ups with the last six messages. Real MySQL verification remains pending. |
| FR-42 | Learner filtering plus ownership and expiry at listing, matching browser and non-null learner for message access. |
| FR-43 | Learner IDs are caller-supplied associations. Neither a learner ID nor possession of a browser proves student identity. |
| FR-44 | Course and optional learner are stored and checked on continuation. The UI still supplies null, so mandatory learner association for every chat remains unmet. |

## Changed-file inventory

Java paths below are relative to `backend/src/main/java/com/learnobots/backend/` or its `src/test/java` counterpart. Frontend paths are relative to `frontend/src/`.

| Area | Files | Purpose |
| --- | --- | --- |
| Main | `controller/ChatController.java`, `security/ChatOwnership.java` | Chat transport, Origin and cookie policy, issuance and validation |
| Main | `entity/ChatSession.java`, `repository/ChatSessionRepository.java` | Nullable metadata, composite index, active expiry and history queries |
| Main | `service/ChatService.java` | Association checks, history restrictions and owner persistence |
| Tests | `service/ChatServiceTest.java`, `ChatOwnershipTest.java` | Service regressions and MVC access tests |
| Tests | `OfflineChatServer.java`, `ChatSessionRepositoryTests.java` | Isolated synthetic MVC fixture and opt-in MySQL round trip |
| Frontend | `api.ts`, `components/ChatView.tsx`, `types.ts` | Credentialed chat, read-only local state and explicit recovery |
| Frontend | `api.test.ts`, `storage.test.ts` | Request isolation, denial and cached transcript tests |
| Root | `README.md`, `LearnOBot_Phase_2B_Final_Report.md` | Compatibility, verification, scope and risks |

## Verification on Windows

Java 25.0.1, cached Maven 3.10.0, Node 26.13.0 and npm 11.20.0 were used. `GROQ_API_KEY` was absent. The offline server explicitly registers MVC controllers and service beans under `@TestConfiguration` with mocked Groq, retrieval and repositories. It has no Boot database auto-configuration. The repository simulation and the separate MySQL test cover different layers.

| Final check | Result | Exit |
| --- | --- | --- |
| Offline Maven compile, forced rebuild | Passed, 56 main sources | 0 |
| `ChatServiceTest` and `ChatOwnershipTest` | 26 passed, 0 failed, 0 skipped | 0 |
| Deterministic Maven selection, forced rebuild | 86 passed, 0 failed, 0 errors, 0 skipped. Includes those 26, all 9 Phase 2A course tests and 51 retrieval tests | 0 |
| Approved `npm.cmd ci` | 273 packages installed, existing lockfile unchanged | 0 |
| `npm.cmd run build` with localhost API | TypeScript and production Vite build passed | 0 |
| `npm.cmd test` | 25 passed across three files, including all 21 baseline tests | 0 |
| `OfflineChatServer` explicit launches | Timed fixtures completed at 75, 140 and 60 seconds. Separate from the 86 tests | 0 each |
| Two PowerShell HTTP clients | Passed missing and foreign credential denials, continuation, null association enforcement, learner listing and message isolation, missing Origin | 0 |
| Two isolated headless Chrome contexts with built UI | Passed refresh, search, dashboard, foreign replay, cookie clearing and explicit new chat. Repeated after final fixture change | 0 |
| `GroqServiceLiveTest` | Skipped by selection, no live AI request | No run |
| `BackendApplicationTests` and `ChatSessionRepositoryTests` | Blocked pending confirmation of the authorized fresh isolated MySQL environment | No run |

**Coverage.** MockMvc exercised host-only scope, path, HttpOnly, Strict, Max-Age, Secure over HTTPS, loopback restrictions, SHA-256 storage, cookie reuse, unknown credential replacement on a new chat only, JSON shape, history field counts, CORS preflight, missing and untrusted Origins, wrong content type and unsuccessful initial requests. Service and route tests covered missing, invalid, duplicate, expired, foreign and legacy credentials, mismatched courses and learner changes in both directions. Rejections were checked for zero private message, retrieval, Groq and source interactions and no session save. Existing grounding, citations, general fallback and failure behavior passed with mocked Groq.

**Failures resolved during verification.** The wrapper compile exited 1 during PowerShell startup. Initial direct compile, service test compilation and a forked test compilation exited 1 with Windows access errors on cached JARs. Direct cached Maven with permitted access and a forced rebuild succeeded. The first combined focused run exited 1 because the mock HTTPS request lacked an explicit port 443. Correcting the fixture yielded the passing result above. Initial frontend build and test attempts each exited 1 before the approved dependency installation. The sandbox blocked the first localhost replay (exit 1). Two subsequent replay attempts exited 1 because PowerShell retained Origin in the session. Explicitly removing the header for the missing-Origin case preserved the 403 assertion. Two Chrome attempts exited 1 with the inherited API override pointing to a different loopback address. Rebuilding with the explicit localhost URL resolved them. No failing assertions remain in the executed checks.

## PowerShell reproduction without MySQL

Use a fresh PowerShell window. The following assumes the same pre-existing Maven distribution and artifact cache. If missing, obtain approval before downloading dependencies. This worktree already has the copied Maven cache and installed frontend dependencies.

```powershell
$root = 'C:\Users\Mudassir\LearnOBot-Development\LearnOBot-Phase2B'
Set-Location "$root\backend"
$env:GROQ_API_KEY = $null
$env:SPRING_DATASOURCE_URL = $null
$env:SPRING_DATASOURCE_USERNAME = $null
$env:SPRING_DATASOURCE_PASSWORD = $null
$mvn = (Get-Item "$HOME/.m2/wrapper/dists/apache-maven-3.10.0/*/bin/mvn.cmd").FullName
$cache = "$PWD/target/phase2b-repository"
if (!(Test-Path -LiteralPath $cache)) {
    New-Item -ItemType Directory -Force -Path target | Out-Null
    Copy-Item -LiteralPath "$HOME/.m2/repository" -Destination $cache -Recurse
}
& $mvn -o "-Dmaven.repo.local=$cache" compile "-DlastModGranularityMs=-6000000"
Write-Output "Compile exit $LASTEXITCODE"
& $mvn -o "-Dmaven.repo.local=$cache" test "-Dtest=ChatServiceTest,ChatOwnershipTest" "-Dmaven.compiler.fork=true"
Write-Output "Focused exit $LASTEXITCODE"
& $mvn -o "-Dmaven.repo.local=$cache" test "-Dtest=*Test,!GroqServiceLiveTest,!BackendApplicationTests,!ChatSessionRepositoryTests" "-DlastModGranularityMs=-6000000" "-Dmaven.compiler.showDeprecation=true"
Write-Output "Deterministic exit $LASTEXITCODE"
Set-Location "$root\frontend"
$env:VITE_API_URL = 'http://localhost:8080'
# Only when the locked packages are absent and installation is approved
# npm.cmd ci --no-audit --no-fund --cache ../backend/target/phase2b-npm-cache
npm.cmd run build
Write-Output "Build exit $LASTEXITCODE"
npm.cmd test
Write-Output "Frontend tests exit $LASTEXITCODE"
```

## Offline browser replay

No external harness was tracked in this worktree. The test-only server exercises real chat routing and ownership with synthetic data. It supports course 1 and linked learner 9. Restarting clears its in-memory records. Do not run the normal database-backed backend for this replay.

In the shell used above, run the following. Wait for the synthetic server ready message. The example allows 15 minutes, and the verified runs used shorter timers.

```powershell
Set-Location "$root\backend"
& $mvn -o "-Dmaven.repo.local=$cache" test "-Dtest=OfflineChatServer" "-Dchat.offline.seconds=900"
Write-Output "Fixture exit $LASTEXITCODE"
```

In a second window, serve the built frontend on the trusted origin.

```powershell
Set-Location 'C:\Users\Mudassir\LearnOBot-Development\LearnOBot-Phase2B\frontend'
$env:GROQ_API_KEY = $null
$env:VITE_API_URL = 'http://localhost:8080'
npm.cmd run build
npm.cmd run preview -- --host localhost --port 5173 --strictPort
```

1. Use two fresh browser profiles A and B, or one normal and one private window. Two normal tabs share credentials. Open `http://localhost:5173` in each. Use synthetic text only.
2. In A, select **Offline course**, send a question and expect zero prior messages. Note only the numeric `sessionId` from the response body. Never copy headers, cookie values or full network traces.
3. Refresh A, reopen the thread under **Recent chats** and send a follow-up. The same ID and two prior messages confirm server continuity. Search for the follow-up and check the dashboard.
4. In B, before starting a chat, use the console on the frontend origin to run the snippet below with A's numeric ID. Expect 403. Create a separate chat in B through the UI and repeat the snippet. Expect 403 again. In A send another follow-up and expect four prior messages. Neither rejected attempt should change context.

```javascript
const probe = async sessionId => (await fetch('http://localhost:8080/api/chat', {
  method: 'POST',
  credentials: 'include',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ courseId: 1, learnerId: null, sessionId, message: 'Offline probe' })
})).status
await probe(Number(prompt('Synthetic session ID from A')))
```

5. In A, clear only the localhost chat cookie in the disposable profile, keeping local storage. Try another follow-up. Expect an access error, a readable local copy and **Start a new chat** in place of the composer. Select it, send another question and verify zero prior messages and a new ID.
6. Stop preview with Ctrl+C and let the timed server finish. The local automated run used `node backend/target/phase2b-browser.mjs` with the Vite preview API and disposable Chrome contexts. This generated helper is in the ignored target directory. The manual steps above work independently.

### Separate PowerShell replay for linked history

Run while the synthetic server is ready. The clients hold their credentials only in memory. External replays must preserve separate jars, the exact Origin and JSON content type. Do not copy a cookie between clients or remove any denial check.

```powershell
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$url = 'http://localhost:8080/api/chat'
$origin = @{Origin = 'http://localhost:5173'}
$first = New-Object Microsoft.PowerShell.Commands.WebRequestSession
$second = New-Object Microsoft.PowerShell.Commands.WebRequestSession
function Invoke-OfflineChat($client, $id, $learner) {
    $body = @{courseId = 1; message = 'Hello'; sessionId = $id; learnerId = $learner} | ConvertTo-Json
    Invoke-RestMethod -Method Post -Uri $url -WebSession $client -Headers $origin -Body $body -ContentType 'application/json'
}
function Assert-ChatDenied([scriptblock]$action) {
    try { $null = & $action } catch {
        if ([int]$_.Exception.Response.StatusCode -eq 403) { return }
        throw
    }
    throw 'Expected 403'
}
$course = Invoke-RestMethod -Uri 'http://localhost:8080/api/courses'
if ($course[0].title -ne 'Offline course') { throw 'Wrong server' }
$a = Invoke-OfflineChat $first $null $null
if ($a.answer -ne 'Offline answer. Prior messages: 0') { throw 'Expected fresh answer' }
Assert-ChatDenied { Invoke-OfflineChat $second $a.sessionId $null }
$b = Invoke-OfflineChat $second $null 9
Assert-ChatDenied { Invoke-OfflineChat $second $a.sessionId $null }
Assert-ChatDenied { Invoke-OfflineChat $first $a.sessionId 9 }
$next = Invoke-OfflineChat $first $a.sessionId $null
if ($next.sessionId -ne $a.sessionId -or $next.answer -ne 'Offline answer. Prior messages: 2') { throw 'Bad continuation' }
$linked = Invoke-OfflineChat $first $null 9
$list = Invoke-RestMethod -Uri "$url/sessions?learnerId=9" -WebSession $first -Headers $origin
if ($list.Length -ne 1 -or $list[0].id -ne $linked.sessionId) { throw 'Leaked history' }
$read = "$url/sessions/$($linked.sessionId)/messages?learnerId=9"
$messages = Invoke-RestMethod -Uri $read -WebSession $first -Headers $origin
if ($messages.Length -ne 2) { throw 'Missing messages' }
Assert-ChatDenied { Invoke-RestMethod -Uri $read -WebSession $second -Headers $origin }
Assert-ChatDenied { Invoke-RestMethod -Uri "$url/sessions/$($a.sessionId)/messages?learnerId=9" -WebSession $first -Headers $origin }
$null = $first.Headers.Remove('Origin')
Assert-ChatDenied { Invoke-RestMethod -Uri $url -WebSession $first -Method Post -ContentType 'application/json' -Body '{"courseId":1,"message":"Hi"}' }
Write-Output 'Two independent HTTP clients passed'
```

## Fresh isolated MySQL setup, pending authorization

The requested separate environment is `learnobots_phase2b_test` with a dedicated localhost account. This is an operator procedure for a fresh schema only. Do not start the normal application, rely on its default datasource or reuse a prior database. In a private MySQL 8.0.18+ administrative session, run statements individually and stop on any conflict or error. Keep generated credentials private.

```sql
SELECT @@GLOBAL.partial_revokes;
CREATE DATABASE learnobots_phase2b_test CHARACTER SET utf8mb4;
CREATE USER 'learnobots_p2b'@'localhost' IDENTIFIED BY RANDOM PASSWORD;
```

When `partial_revokes` is off, escape wildcard underscores in database grants. When it is on, use literal underscores instead, replacing the escaped name in the one GRANT below. Check that there are no grants on other schemas or global privileges beyond USAGE.

```sql
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
ON `learnobots\_phase2b\_test`.* TO 'learnobots_p2b'@'localhost';
SHOW GRANTS FOR 'learnobots_p2b'@'localhost';
```

## Full database-dependent backend tests

Only after the environment is confirmed, use a fresh PowerShell session and the isolated account. The code below pins the test URL, prompts locally and clears the password on exit. The Maven cache is prepared by the offline instructions. No live AI test should run.

```powershell
Set-Location 'C:\Users\Mudassir\LearnOBot-Development\LearnOBot-Phase2B\backend'
$env:GROQ_API_KEY = $null
$env:SPRING_DATASOURCE_URL = 'jdbc:mysql://localhost:3306/learnobots_phase2b_test'
$env:SPRING_DATASOURCE_USERNAME = 'learnobots_p2b'
$mvn = (Get-Item "$HOME/.m2/wrapper/dists/apache-maven-3.10.0/*/bin/mvn.cmd").FullName
$cache = "$PWD/target/phase2b-repository"
$credential = Get-Credential -UserName 'learnobots_p2b' -Message 'Enter only the Phase 2B isolated MySQL password'
if (!$credential) { throw 'Dedicated credentials required' }
try {
    $env:SPRING_DATASOURCE_PASSWORD = $credential.GetNetworkCredential().Password
    & $mvn -o "-Dmaven.repo.local=$cache" test
    Write-Output "Full suite exit $LASTEXITCODE"
    if ($LASTEXITCODE -ne 0) { throw 'Inspect the failed tests' }
    Get-Content target/surefire-reports/com.learnobots.backend.BackendApplicationTests.txt
    Get-Content target/surefire-reports/com.learnobots.backend.ChatSessionRepositoryTests.txt
} finally {
    $env:SPRING_DATASOURCE_PASSWORD = $null
    $env:SPRING_DATASOURCE_USERNAME = $null
    $env:SPRING_DATASOURCE_URL = $null
    $credential = $null
}
```

Expect the full context and the gated MySQL repository test to run, and the live Groq test to skip by assumption. Check the individual reports for zero skips on both database tests. The repository test inserts temporary synthetic rows, flushes, clears the persistence context and checks byte and timestamp round trips, legacy nulls, strict expiry, newest-first ordering and isolation by browser and learner. Its test transaction rolls back. Hibernate's schema creation persists. To inspect only schema metadata in the isolated account, use the following.

```sql
SELECT DATABASE();
SHOW COLUMNS FROM learnobots_phase2b_test.chat_session LIKE 'owner%';
SHOW INDEX FROM learnobots_phase2b_test.chat_session WHERE Key_name = 'idx_chat_owner_expiry';
```

## Remaining limitations and review gate

- Use synthetic data only. Anyone sharing a browser profile can see the same cached text and use its active credential. A copied valid credential can be replayed. There is no device attestation, student login or account recovery. The supplied learner identifier remains unverified.
- Expiry or cookie removal blocks server access. The local copy can outlive access. Deleting a local chat does not delete server records. Clearing local storage removes the cached UI entry and anonymous sessions cannot be rediscovered through learner history.
- The fixed deadline can leave a new chat less than 30 days if it shares an existing credential. Concurrent first requests in separate tabs can race to set the first cookie. Use one initial conversation at a time for the prototype.
- Chrome verification used loopback HTTP and mocked services. Secure cookie emission was verified through MVC. No deployed TLS or proxy setup, real AI response or real database persistence was verified here. Existing multi-write transaction behavior remains unchanged.
- Await independent ChatGPT review before publishing or beginning Phase 2C.
