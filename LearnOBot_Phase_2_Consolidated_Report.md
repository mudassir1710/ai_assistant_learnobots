# LearnOBot consolidated Phase 2 report

20 December 2026 · `integration/five-hour-sprint` · Local commits only

**Phase 2 implementation, offline checks and isolated MySQL verification passed.** Both Groq timeouts comply with SRS v1.1. The 10-second performance target remains unmeasured, and nine moderate dependency findings remain open. Phase 3 awaits review. Mudassir must explicitly approve any GitHub publication, including the branch name and PR title.

## Checkpoints and traceability

The clean baseline was `7cfd82ac4996c02764df0b40b20efa5675cf8d7b`, including Phase 2B commit `a6b19e4496a7dfc75c381bb293139639c50a8ae1`.

| Phase and full SHA | Changes and requirements |
| --- | --- |
| 2C · `a1a3dce2f2df55ba4baeda4338a2f0b797aa348f` | FR-21–23, NFR-13. Validate course, learner and browser ownership before generation. After Groq and any fallback, recheck state and commit the session, both messages and citations together. Row locks coordinate concurrent writes and deletion. |
| 2D · `70e62591a87cdc62a47afc4186ba08b8f5a1c031` | FR-6–14, FR-26, NFR-3–7, NFR-12. Sanitize MVC and provider failures, preserve HTTP statuses and keep health and course reads independent of AI. CORS and chat POST checks share `FRONTEND_ORIGINS`, a comma-separated list of explicit origins defaulting to `http://localhost:5173`. Only chat permits credentialed CORS. |
| 2E · `82aff83132f144e4b3ce416bf7e2e874c131a3aa` | Scope loading to the selected course and dashboard visit, ignore stale results, capture timestamps outside React state updates and patch the lockfile. |
| 2F · `df267aa57e83aeab35bc248abb3cb44bee6ef217` | Final tested implementation. Added Spring transaction, admin preflight, state revalidation, PDF/TXT indexing and course-specific hybrid retrieval checks. |

## SRS v1.1 timeout and performance review

| Requirement | Evidence | Result |
| --- | --- | --- |
| Groq connection timeout of 5 seconds | `CONNECT_TIMEOUT = Duration.ofSeconds(5)` passed to `setConnectTimeout` | Compliant |
| Groq read timeout of 30 seconds | `READ_TIMEOUT = Duration.ofSeconds(30)` passed to `setReadTimeout` | Compliant |
| Normal response within 10 seconds | No live Groq response times were measured | **Unverified** |

[GroqService.java](backend/src/main/java/com/learnobots/backend/service/GroqService.java#L51-L60) applies both settings to the request factory used by the production `RestClient`. No correction was needed. The [frontend](frontend/src/api.ts#L7-L9) allows 80 seconds for chat, including a possible fallback call, and 30 seconds for other requests. These deadlines do not establish normal response time.

## Verification

| Working directory and command | Result |
| --- | --- |
| `backend` · `.\mvnw.cmd -o "-Dpdfbox.fontcache=target" test` with `SPRING_DATASOURCE_URL=disabled` and `GROQ_API_KEY` cleared for that process | 115 reported, **111 passed**, 0 failures, 0 errors, 4 skipped. The skips were live Groq and three MySQL classes. Surefire counted the disabled parameterized rollback class once. |
| `backend` · Separate isolated MySQL batch below | **BUILD SUCCESS**. 4 tests run, **4 passed**, 0 failures, 0 errors, 0 skipped. |
| `backend` · `.\mvnw.cmd -o "-Dtest=OfflineChatServer" "-Dchat.offline.seconds=95" test` and repository root · `node backend/target/phase2-browser.mjs` | Separate timed fixture passed. Two isolated Chrome contexts verified reload, continuation, dashboard counts, mobile navigation and rejection of another browser. Simulated admin responses verified unlock, selection, delayed results and lock. The temporary helper is untracked in ignored build output. |
| `frontend` · `npm.cmd ci --no-audit --no-fund`, `npm.cmd run lint`, `npm.cmd test`, `npm.cmd run build` | Install passed. Five initial lint errors reduced to 0 errors and 0 warnings. **31 passed**, 0 failed, 0 skipped. TypeScript and Vite production build passed. |
| `frontend` · `npm.cmd ls cross-spawn minimatch`, `npm.cmd audit`, `npm.cmd audit --omit=dev` | Final full audit exited 1 with **9 moderate** findings. Production audit exited 0 with **0** findings. |

The offline suite covers public write rejection, admin authorization, cookie mismatch and expiry, chat history, citations, general fallback, invalid provider responses, 429/503 handling and Spring rollback calls. The separate MySQL run verified all three database classes skipped offline. Live Groq remains untested.

**Dependency review.** The first sandbox audit reported 14 findings with incomplete registry metadata. After restoring npm cache access, the pre-update audit reported 1 critical and 9 moderate findings. `npm.cmd update cross-spawn --no-fund --no-audit --ignore-scripts --prefer-online --fetch-retries=1` changed only the version, URL and integrity of `cross-spawn` from 7.0.6 to 7.1.2 within ESLint’s range. This covers the [Windows command injection fix](https://github.com/advisories/GHSA-w3gc-668g-rf8f). The remaining ESLint and TypeScript ESLint chain uses `minimatch` 10.2.6, affected by [resource exhaustion](https://github.com/advisories/GHSA-g3hv-75wg-m249) and [incorrect escaping](https://github.com/advisories/GHSA-c859-jr93-m5j4). The `npm.cmd audit fix --dry-run --ignore-scripts --no-fund --fetch-retries=1 --fetch-timeout=15000` plan proposed 11.0.19 and broader tooling changes. That major upgrade was left for approval.

## Isolated MySQL verification

Mudassir ran the batch against `learnobotsprinttest` using `learnobots_sprint`. The saved Maven Surefire reports confirm all four passes.

| Test class | Passed | Verified behavior |
| --- | --- | --- |
| `BackendApplicationTests` | 1 | The Spring application context loaded. |
| `ChatSessionRepositoryTests` | 1 | Browser ownership, expiry and learner history filters survived a MySQL round trip. |
| `ChatTransactionTests` | 2 | A missing second citation rolled back the new session, both messages and the first citation. In an existing session, only the failed turn rolled back. The earlier messages and citation remained intact. |

The following PowerShell commands reproduce the isolated run with a private password prompt.

```powershell
Set-Location 'C:\Users\Mudassir\LearnOBot-Development\LearnOBot-FinalSprint\backend'
$env:SPRING_DATASOURCE_URL = 'jdbc:mysql://localhost:3306/learnobotsprinttest'
$env:SPRING_DATASOURCE_USERNAME = 'learnobots_sprint'
$env:DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Sprint database password' -AsSecureString)).Password
try {
    if (-not $env:DB_PASSWORD) { throw 'Sprint password is required.' }
    .\mvnw.cmd -o '-Dtest=BackendApplicationTests,ChatSessionRepositoryTests,ChatTransactionTests' test
} finally {
    $env:DB_PASSWORD = $null
}
```

## Changed files and Git status

Java names below omit `.java` and the shared `com/learnobots/backend` package prefix.

- Main · `config/FrontendOrigins`, `security/ChatOwnership`, `repository/{ChatSession,Course,Material}Repository`, `controller/{AdminCourse,AdminMaterial,Chat,Course,CourseMaterial,Health,RagAdmin}Controller`, `controller/ApiExceptionHandler`, `service/{AiUnavailableException,ChatService,ChatTurnPersistence,CourseAdminService,EmbeddingBackfill,GroqService,MaterialService,RequestValidationException}` and `backend/src/main/resources/application.properties`.
- Tests · `ApiErrorTest`, `BackendApplicationTests`, `ChatOwnershipTest`, `ChatSessionRepositoryTests`, `ChatTransactionTests`, `CourseAuthorizationTest`, `OfflineChatServer`, `SprintMysqlTest` and `service/{ChatServiceTest,GroqServiceTest,MaterialRetrievalTest}`.
- Frontend · `package-lock.json`, `src/{App.tsx,api.ts,api.test.ts}` and `src/components/{AdminView,ChatView,DashboardView,EmptyState}.tsx`.

The final implementation SHA is `df267aa57e83aeab35bc248abb3cb44bee6ef217` (41 files changed). Commit `fafa826523c215fa6180dead07e7b60649b840c8` added this report. The follow-up records the MySQL results and SRS review only. Run `git log -1 --format=%H -- LearnOBot_Phase_2_Consolidated_Report.md` for the latest report SHA. Final working tree status is clean.
