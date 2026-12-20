# LearnOBot Phase 5 final report

20 December 2026 · `integration/five-hour-sprint` · Local commits only

**Recommendations and the learner dashboard passed offline, simulated browser and isolated MySQL checks.** Phase 5 awaits independent review.

## Baseline and checkpoints

The approved Phase 4 implementation `65477d429ca5efef23ccd48edaaf55c9a2eae3a0` is an ancestor of the Phase 5 baseline. The [Phase 4 report](LearnOBot_Phase_4_Final_Report.md) already records nine isolated MySQL passes. Those results apply to Phase 4.

| Commit | Scope |
| --- | --- |
| `465e92ecbf126ad7f06eabab747b878eb90250c4` | Phase 4 acceptance and original Phase 5 baseline |
| `7b2b9a63b611adee17c954a6358a13687b2bc331` | Recommendation and dashboard backend, DTOs, CORS, unit and MVC checks |
| `5ffa89c216fb8c845cb4d83c2283ed934a4fd18b` | Two isolated MySQL tests. Resume point with uncommitted edits to `App.tsx`, `api.ts`, `types.ts` and `EmptyState.tsx` |
| `4d0490336a0dcd99891c8b531524ddf387b2eeba` | Completed frontend integration, including the four in-progress files |
| `4904264d36e0af9bbe1863a1690af36730e3b0fa` | Final tested code and automated checks for API behavior, rendering and browser navigation |
| `77374350dfe2401e822f32b978e189d527041ce6` | Initial Phase 5 report and API documentation before the isolated run |

## SRS v1.1 traceability

| Requirement | Behavior and evidence |
| --- | --- |
| FR-45 | `RecommendationService` validates the learner and compares absolute completed counts among courses with unfinished materials. Lowest course ID wins a tie. `RecommendationServiceTest` covers ties, unequal percentages, missing rows and learner isolation. |
| FR-46–47 | `CourseRepository.findStudyRows` orders current courses and materials by ID. The service returns the first three or fewer incomplete materials from one course. `LearnerApiTest` checks JSON, origins, status and cache policy. |
| FR-48 | Empty and finished courses remain visible but cannot win. No candidates returns an empty list. Rendering tests distinguish empty and finished catalogs. |
| FR-50 | `DashboardView` shows aggregate and per-course counts, bars and recommendations. It loads a fresh snapshot on entry, waits for pending saves in the active learner view and discards late responses after leaving. Browser tests exercise switching, retry and opening a recommendation in Learn. Both isolated MySQL tests passed for stored progress, dashboard calculations and learner separation. |
| FR-39–43, FR-49 | Existing learner management, progress and browser-owned history contracts remain unchanged. The offline regression suite covers the existing APIs. No new administration flow was added. |
| FR-44 | Partial by approved policy. Anonymous sessions retain a null learner and are never reassigned. Anonymous dashboard visitors see local chat activity and guidance to choose a demo learner. |

## Read API and calculations

Both GET routes validate the learner, return 404 for an unknown ID and use `Cache-Control: no-store` on success. Neither requires an admin key or chat cookie. Responses omit emails, administrator data and chat content.

- `GET /api/learners/{learnerId}/recommendations` returns an array of `{ materialId, materialTitle, courseId, courseTitle }`. Selecting an item opens the course, focuses the material and leaves its status unchanged. A missing target displays a message.
- `GET /api/learners/{learnerId}/dashboard` returns `{ learnerId, availableCourses, overall, courses, recommendations }`. Each course contains `{ courseId, courseTitle, progress }`. The dashboard uses the recommendations in the same response.
- `overall` and `progress` contain `totalMaterials`, `completed`, `inProgress`, `notStarted` and `completionPercent`. A missing row counts as `NOT_STARTED`. Both `NOT_STARTED` and `IN_PROGRESS` qualify. Percentages use `100 × completed / totalMaterials`, rounded to two decimal places. A zero denominator returns `null`. Overall counts include all current materials across courses.
- The read-only service uses one learner existence check and one ordered projection with left joins scoped by learner, course and material. Deleted materials fall out of the next read. No AI requests, schema changes, new dependencies or paid services are needed.

## Verification

| Working directory and command | Observed result |
| --- | --- |
| `backend` · `.\mvnw.cmd -o "-Dpdfbox.fontcache=target" test` with datasource URL set to `disabled` and Groq, database password and admin key cleared in the process | BUILD SUCCESS. 187 reported, **176 passed**, 0 failures, 0 errors, 11 skipped. Seven recommendation unit tests passed. |
| `frontend` · `npm.cmd test` | **56 passed** across five files, including eight new API and rendering cases. |
| `frontend` · `npm.cmd run lint` and `npm.cmd run build` | ESLint clean. TypeScript and Vite production build passed with `VITE_API_URL=http://localhost:8080`. |
| `frontend` · `node tests/dashboard.browser.mjs` | Headless Chrome passed retry, cross-course navigation, material focus, pending save, completion and switching with a delayed response. |
| Repository root · `node backend/target/phase5-browser.mjs` | Additional temporary Chrome fixture passed at 1280 × 820 and 375 × 740. Covered anonymous mode, empty courses, navigation from an open chat, deleted material feedback and mobile overflow. The helper and screenshots remain in ignored build output. |

Both browser checks served the production build on loopback, intercepted API calls with synthetic responses and blocked page network connections. The offline and browser checks made no MySQL or live Groq calls. Ten offline skips belong to six MySQL classes and one to live Groq. Surefire counts the disabled parameterized rollback test once.

## Isolated MySQL verification

Mudassir ran `DashboardMysqlTests` separately on 20 December 2026. The saved Maven Surefire XML and text reports confirm **2 passed, 0 failures, 0 errors, 0 skipped** in 10.26 seconds.

- `projectedCountsAndRecommendationsFollowStoredProgressAndMaterialOrder` verified the query against stored progress, ordering, counts, percentages, empty courses and the transition to full completion.
- `anotherLearnersProgressDoesNotCreateOrDuplicateJoinedRows` verified that the same material counted once for each learner and that missing progress counted as not started.

Each case uses synthetic records in a rollback transaction. The isolated test configuration uses Hibernate schema update. To reproduce the run with explicit authorization, use a fresh PowerShell window and enter the password locally.

```powershell
Set-Location 'C:\Users\Mudassir\LearnOBot-Development\LearnOBot-FinalSprint\backend'
$env:GROQ_API_KEY = $null
$env:SPRING_DATASOURCE_URL = 'jdbc:mysql://localhost:3306/learnobotsprinttest'
$env:SPRING_DATASOURCE_USERNAME = 'learnobots_sprint'
try {
    $env:DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Sprint database password' -AsSecureString)).Password
    if (-not $env:DB_PASSWORD) { throw 'Sprint password is required.' }
    .\mvnw.cmd -o '-Dtest=DashboardMysqlTests' test
    if ($LASTEXITCODE -ne 0) { throw 'Dashboard MySQL verification failed.' }
    $suite = ([xml](Get-Content -Raw 'target/surefire-reports/TEST-com.learnobots.backend.DashboardMysqlTests.xml')).testsuite
    if ($suite.tests -ne '2' -or $suite.failures -ne '0' -or $suite.errors -ne '0' -or $suite.skipped -ne '0') {
        throw 'Expected two passing database tests with no skips.'
    }
} finally {
    $env:DB_PASSWORD = $null
}
```

## Limits and Git status

- Learner selection provides no identity verification. Anyone with API access can read and change synthetic progress. Chat ownership remains browser-specific. Use synthetic records only.
- Chat message counts reflect conversations opened during the current visit for linked learners. Dashboard snapshots refresh on entry. Changes made elsewhere require reopening the dashboard.
- Live timing for NFR-1 and NFR-2, the previously recorded development dependency findings and wider SRS/SDS reconciliation remain outside Phase 5. The earlier FR-19 fallback wording, UC-6 indexing failure behavior and course-scoped progress route differences still need release review.
- Backend files under `com/learnobots/backend` include `config/FrontendOrigins`, `controller/DashboardController`, `dto/{LearnerDashboard,StudyRow}`, `repository/CourseRepository` and `service/RecommendationService`. Tests include `DashboardMysqlTests`, `LearnerApiTest` and `service/RecommendationServiceTest`.
- Frontend files include `src/{App.tsx,api.ts,api.test.ts,index.css,types.ts}`, `src/components/{ChatView,DashboardView,DashboardView.test,EmptyState}.tsx` and `tests/dashboard.browser.mjs`. Documentation includes `README.md`, `frontend/FRONTEND.md` and this report.
- Working tree clean at the final tested checkpoint and after the documentation commit. Retrieve the report commit with `git log -1 --format=%H -- LearnOBot_Phase_5_Final_Report.md`. No publication, branch change, pull request or merge occurred. Mudassir must approve any GitHub publication, branch name and PR title.
