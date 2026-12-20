# LearnOBot final acceptance report

20 December 2026 · Phase 6 · `integration/five-hour-sprint` · Local review only

**Ready for independent review. Hold final acceptance and publication.** All 12 isolated MySQL tests passed, alongside offline regression, simulated browser checks and the rejection benchmark. Live Groq verification and normal response timing remain pending. The prototype is unsuitable for real student data.

The [requirements matrix](LearnOBot_Requirements_Traceability_Matrix.md) assesses all 66 SRS v1.1 requirements. **62 verified, 3 partial, 1 pending.** No failed or unassessed rows. Verified refers to the test boundary in each row. See the [demonstration and verification runbook](LearnOBot_Demo_Runbook.md) for reproduction and viva topics.

## Evidence and revision

| Revision | Purpose |
| --- | --- |
| `4904264d36e0af9bbe1863a1690af36730e3b0fa` | Approved Phase 5 implementation, confirmed ancestor |
| `41a74d480a39e267894d98de14d58d367113ecab` | Clean Phase 6 starting HEAD after Phase 5 verification documentation |
| `b638631de4b5997cda241190e33552ee89531ba3` | **Final application implementation**, including code fixes, regression tests and the local HTTP timing fixture |
| `8d52fe0e9c6d2b173e414629a7e73db43c7d5f7b` | **Final executable checkpoint**, adding the opt-in live measurement runner. Subsequent changes are documentation only. |
| `6717072e4dfdccec69192feed8f758ccb97367c0` | Documentation HEAD at the time of the consolidated MySQL run. Application and test code unchanged since the executable checkpoint. |

## Acceptance checks

| Boundary | Actual result | Coverage |
| --- | --- | --- |
| Offline Maven | **BUILD SUCCESS**. 195 reported, **183 passed**, 0 failures, 0 errors, 12 skipped | Course, material and learner APIs, administrator denial, ownership and expiry, history filtering, transactional rollback calls, upload validation, real temporary files, retrieval, citations, fallback, recommendations and safe errors |
| Frontend | **61 passed** in 5 files. ESLint returned 0 without diagnostics. TypeScript and Vite production build passed | API contracts, request deadlines, storage, formatting, history and dashboard rendering |
| Simulated browser A | Passed | Wrong admin key, retained unsearchable material, metadata, rename validation, retry and deletion |
| Simulated browser L | Passed | Course selection, status, general and grounded labels, citation selection, delayed history and retry, learner CRUD, progress, anonymous isolation, admin lock and 375 px mobile navigation |
| Simulated browser D | Passed | Dashboard error recovery, navigating to a recommended material, pending progress save, completion, learner switch and delayed response |
| Real loopback HTTP with synthetic dependencies | **21 of 21 rejected requests under one second** | Real Tomcat and Spring MVC. No provider invocations |
| Isolated MySQL | **BUILD SUCCESS. 12 passed, 0 failures, 0 errors, 0 skipped** | All six suites passed, including the new failed-index commit, reload and deletion check. |
| Live Groq and normal response timing | **Pending. Zero samples.** | No outside AI requests. Median, range and compliance percentage unavailable |

The offline commands were `.\mvnw.cmd -o "-Dpdfbox.fontcache=target" test` in `backend` with `SPRING_DATASOURCE_URL=disabled` and the Groq key, DB password and admin key cleared, then `npm.cmd test`, `npm.cmd run lint` and `npm.cmd run build` in `frontend` with `VITE_API_URL=http://localhost:8080`. Eleven skipped entries represent the six MySQL classes. Surefire counts the disabled parameterized chat class once even though it runs two cases when enabled. The remaining skip was live Groq.

Chrome used the built frontend, simulated responses and a page policy blocking network connections. Browser D runs via `node tests/dashboard.browser.mjs` from `frontend`. A and L used temporary CDP helpers `backend/target/phase6-admin.mjs` and `backend/target/phase6-learn.mjs` from the repository root. Those helpers and screenshots are ignored local evidence. The [runbook](LearnOBot_Demo_Runbook.md) includes a manual demonstration. No browser check used a live provider or the actual MySQL server.

### Consolidated MySQL verification

Mudassir ran the [consolidated batch](LearnOBot_Demo_Runbook.md#consolidated-mysql-batch) on 20 December 2026 using `learnobotsprinttest` and `learnobots_sprint`. The six Surefire XML files and their matching text summaries in `backend/target/surefire-reports` agree. The XML files were saved between 22:06:16 and 22:06:23 PKT. All 12 test cases ran on Windows 11 with Java 25.0.1. No case contained a failure, error or skip. These results are separate from the offline suite and supersede the earlier database evidence for this revision.

| Suite | Passed | Verified behavior |
| --- | ---: | --- |
| [BackendApplicationTests](backend/src/test/java/com/learnobots/backend/BackendApplicationTests.java) | 1 | The Spring application context loaded against the isolated database. |
| [ChatSessionRepositoryTests](backend/src/test/java/com/learnobots/backend/ChatSessionRepositoryTests.java) | 1 | Browser ownership, expiry and learner filtering survived a database round trip. |
| [ChatTransactionTests](backend/src/test/java/com/learnobots/backend/ChatTransactionTests.java) | 2 | When the second cited material was missing, the transaction rolled back the new session. For an existing session, only the failed turn rolled back and earlier messages and citations survived. |
| [MaterialTransactionTests](backend/src/test/java/com/learnobots/backend/MaterialTransactionTests.java) | 3 | Upload and deletion rollback kept files consistent. After commit and reload, the indexing failure flag and file remained with no chunks. Deletion removed the file and material row. Material deletion preserved messages and course deletion removed dependents. |
| [LearnerTransactionTests](backend/src/test/java/com/learnobots/backend/LearnerTransactionTests.java) | 3 | Learner details and unique progress survived fresh reads and rollback. Concurrent first writes left one row. Targeted deletion preserved other learners, anonymous history and shared material. |
| [DashboardMysqlTests](backend/src/test/java/com/learnobots/backend/DashboardMysqlTests.java) | 2 | Progress updates changed totals, percentages and ordered recommendations. Other learners’ progress did not duplicate rows or affect counts. |

The database evidence moves FR-22, FR-36 through FR-40, FR-50, NFR-11 and NFR-13 from partial to verified. FR-31 remains partial because the tests did not assert every stored material field after reload. FR-44 remains partial under the anonymous-chat exception. NFR-8 remains partial because prompt separation alone cannot establish model behavior. NFR-2 awaits live measurements.

### Performance

Windows NT 10.0.26300, 12 logical processors, Java 25.0.1, bundled Maven wrapper, Spring Boot 4.0.9 dependencies, Node 26.13.0 and npm 11.20.0. The benchmark used an ephemeral loopback port, one HTTP/1.1 client, one excluded warm-up and seven rounds of three sequential invalid requests. Elapsed time includes sending JSON and consuming the response. The inputs were whitespace-only text, missing course ID and 2,001 characters. All returned HTTP 400. The provider mock received zero calls. This measures validation on the local test configuration, without database latency or public network conditions.

| Target | Sample size | Median | Range | Within target |
| --- | ---: | ---: | ---: | ---: |
| NFR-1, rejected request under 1,000 ms | 21 | 22.409 ms | 17.906–33.476 ms | 100% |
| NFR-2, normal answer within 10,000 ms | 0 | Unmeasured | Unmeasured | Unmeasured |

Final rejection samples in milliseconds, in execution order, rounded to four decimals.

```text
33.4764 25.9456 28.6688 23.3454 27.4243 23.0729 22.4092
18.8135 21.9075 26.8204 19.4864 23.1432 19.6217 19.5274
27.5432 21.0496 18.6775 19.1148 18.5225 17.9060 30.6587
```

NFR-3 uses five seconds to connect and thirty seconds to read on each provider call. Tests check the configured constants, a simulated socket timeout and HTTP 503 mapping. A second general-answer request may follow insufficient evidence. These deadlines and the browser's 80-second chat limit do not establish normal performance.

## Corrections and design reconciliation

- **FR-18 and FR-19.** No qualifying passages gives a general answer. Rejected evidence or an insufficient-evidence marker with retrieved passages adds an explicit course-evidence limitation to the saved answer. Both paths have an empty source list and `grounded=false`. The model receives no tentative answer or retrieved passages in the fallback call.
- **UC-6 and FR-29.** Local processing failure after storage marks the material with nullable `materials.indexing_failed`. Existing null values have no recorded failure. The application returns 201 with `indexingFailed=true`, displays a warning, writes no partial chunks and excludes that document from grounding. There is no automatic retry. A replacement upload has a separate ID. Storage or database failure still rolls back. The isolated test confirmed that the failure flag survived commit and reload. Oversize multipart exceptions now return 400. The project retains its 10 MiB byte convention.
- **Progress routes.** Added the canonical learner GET and material PUT in SRS Addendum C alongside the existing course-specific paths. A short PUT resolves the parent course, then reuses the locking and validation checks. The frontend keeps its existing API calls.
- **Chat and configuration.** Tests cover the 2,000-character limit after trimming, safe 400/404/429/503 wording, tutor instructions, configurable model, token cap and admin-only retrieval preview. Removed the database username fallback and disabled default SQL statement logging.
- **FR-44.** The approved prototype policy permits null learner IDs on anonymous sessions. They stay anonymous. Continuing a linked session requires the original course, learner and browser cookie. Selection alone provides no proof of identity.

Reviewed the local 19 December SRS v1.1, including its addendum and use-case figure 6-1, and the December SDS v1.0 text and figures 1–10. Neither source document nor its diagrams were edited. The SRS diagram covers course, chat, administration, progress and recommendation use cases. It does not express the anonymous exception.

| SDS figures | Difference to retain in the design review |
| --- | --- |
| 1–3, architecture and classes | Current services add hybrid retrieval, browser ownership, atomic chat persistence, learners, progress and dashboards. The admin key is memory-only. |
| 4, relationships | Add vector/version data, session owner digest and expiry, and the indexing failure flag. Links use scalar IDs with application-managed cleanup. |
| 5–6, chat and upload sequences | Hybrid retrieval selects up to four passages by default. Evidence checks and possible fallback precede transactional persistence. Uploads distinguish processing failures from storage failures. |
| 7–8, state diagrams | Add denied/expired chat continuation and the retained but unsearchable material state. |
| 9–10, screen layouts | Add learner selection, progress, dashboard and learner administration. The README includes a current architecture overview. |

## Dependencies and privacy

The first restricted npm audit counted 13 moderate entries. With normal user cache and registry metadata the full `npm.cmd audit --json` returned **9 moderate** and exit 1, matching Phase 2. `npm.cmd audit --omit=dev --json` returned **0** and exit 0. No critical or high npm findings were reported in the full run. `npm.cmd ls minimatch cross-spawn --all` showed `minimatch@10.2.6` through ESLint and TypeScript ESLint, and `cross-spawn@7.1.2`. The nine entries include affected dependents of one package. See the [resource amplification advisory](https://github.com/advisories/GHSA-g3hv-75wg-m249) and [escaping advisory](https://github.com/advisories/GHSA-c859-jr93-m5j4). Both fixes require leaving the installed major line. No forced fix, installation, lockfile change or major upgrade was made.

Offline Maven dependency inventory resolved 77 runtime artifacts. A batch check of those public Maven coordinates and versions against [OSV](https://osv.dev/) returned 77 results with no listed matches. The lookup reflects only the advisories returned at the time of the check. The [Apache PDFBox advisory list](https://pdfbox.apache.org/security.html) includes the 3.0.4 version range for two embedded-file extraction **example** issues. LearnOBot uses PDFBox text extraction and does not invoke that example. Untrusted document resource exhaustion remains a residual risk.

The file and history checks covered tracked names, added lines and credential patterns for provider tokens, database settings, admin keys, cookies, private keys and email-like data. Reviewed matches were configuration bindings, wrapper variables, documentation examples or synthetic tests. No actual credential, private learner record, environment file, upload, dependency directory or generated build output was identified. Pattern matching cannot establish absence with certainty. Keep local Surefire XML and logs private. Do not use live student data. Anyone with API access can view or change demo progress, and people sharing a browser can access its linked history. Production would require authenticated users, server-side authorization and HTTPS.

## Release checklist

1. **Completed.** The [consolidated MySQL verification](#consolidated-mysql-verification) passed all 12 cases with no skips.
2. After explicit live authorization, use the [synthetic demo](LearnOBot_Demo_Runbook.md#authorized-live-demonstration). The local runner passed syntax checks and a simulated response rehearsal. No rehearsal timing counts toward NFR-2. Review answer accuracy, citations, follow-up, history, timings and prompt-injection limitations.
3. Review FR-31, FR-44 and NFR-8, the design differences and the development dependency risk. Approve or remediate the remaining gaps before final acceptance.

## Changed files and Git review

The application checkpoint changed 25 files. Java names below omit `.java` and the common `com/learnobots/backend` prefix.

- Main code includes `config/FrontendOrigins`, `controller/{ApiExceptionHandler,ProgressController}`, `dto/MaterialView`, `entity/Material`, `service/{ChatService,IndexedPassage,MaterialService,ProgressService}` and `backend/src/main/resources/application.properties`.
- Backend tests include `ApiErrorTest`, `CourseAuthorizationTest`, `DashboardMysqlTests`, `LearnerApiTest`, `MaterialTransactionTests`, `OfflineChatServer`, `RuntimeSettingsTest` and `service/{ChatServiceTest,GroqServiceTest,MaterialLifecycleTest}`.
- Frontend changes under `frontend/src` include `api.ts`, `api.test.ts`, `types.ts` and `components/{AdminView,EmptyState}.tsx`. The separate runner is `scripts/Measure-LiveChat.mjs`.
- Documentation includes `README.md`, `frontend/FRONTEND.md`, `LearnOBot_Phase_5_Final_Report.md`, `LearnOBot_Final_Acceptance_Report.md`, `LearnOBot_Requirements_Traceability_Matrix.md` and `LearnOBot_Demo_Runbook.md`.

Reviewed local history, the integration diff from historical main merge `6003613fdb9e479c43f12298d3de042ca9ea537d`, and the Phase 6 diff from `41a74d4`. The frontend contribution `81720ad` and retrieval merge `6003613` remain ancestors. Maven sources, test fixtures, the tracked dashboard browser test and npm lockfile are included. The wrapper, package manifests and dependency versions are unchanged. The MySQL evidence update changes only this report and the requirements matrix. Final working tree clean after local commits. Obtain the report commit with `git log -1 --format=%H -- LearnOBot_Final_Acceptance_Report.md`.

**Proposal only.** Branch `release/learnobot-srs-v1.1-review` and PR title **Prepare LearnOBot for SRS v1.1 prototype acceptance**. Mudassir must approve the commit review, branch, PR title and publication before remote action. No branch rename, remote change, push, PR or merge was performed.
