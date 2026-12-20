# LearnOBot Phase 2A | Course administration security

Branch `fix/phase-2a-course-authorization` started clean at `5d916b03fe8ec7ab714ef2eef4175733c82ed3f0`.
Commit `7b421435d4cb8b8735760582e9acc974f3ca9fe2` contains the production correction and original tests. Run these commands from the project root to identify the test isolation follow-up and inspect the cumulative changes.

```powershell
git log -1 --format=%H -- LearnOBot_Phase_2A_Final_Report.md
git status --short --branch
git diff 5d916b03fe8ec7ab714ef2eef4175733c82ed3f0 HEAD
```

## Finding and correction

Baseline source inspection confirmed that CourseController.createCourse accepted a Course entity and called CourseRepository.save directly. WebConfig.addInterceptors only registers AdminKeyInterceptor for /api/admin/**. The public POST therefore bypassed both key checks and CourseAdminService validation. No baseline database write was attempted.

Removed createCourse and its mapping from `backend/src/main/java/com/learnobots/backend/controller/CourseController.java`. getAllCourses stays public. The README and frontend/src/api.ts already use the admin creation route (adminCreateCourse). No tracked client required the obsolete POST. External callers using it must switch to the admin endpoint and supply the header.

## API inventory

| Route | Baseline | Phase 2A |
| --- | --- | --- |
| GET /api/courses | Public | Public, 200 |
| POST /api/courses | Public save, normally 200 | Removed, 405 |
| GET /api/courses/{courseId}/materials | Public | Unchanged |
| GET, POST /api/admin/courses | Key required | 200 list, 201 create, 400 invalid title |
| GET, PUT, DELETE /api/admin/courses/{id} | Key required | 200 read/update, 204 delete |
| GET, POST /api/admin/courses/{courseId}/materials | Key required | Unchanged |
| GET, PUT, DELETE /api/admin/materials/{id} | Key required | Unchanged |
| GET /api/admin/rag/search?courseId=... | Key required | Unchanged |

Admin course routes return 401 for missing or wrong X-Admin-Key. OPTIONS preflight remains exempt. Course-related chat and session routes under /api/chat remain outside admin interception. Material, retrieval and chat routes were inventoried by inspection.

## Traceability

No approved SRS document was available in the repository. These mappings use the supplied summaries.

- FR-4 preserves administrator CRUD through AdminCourseController and CourseAdminService.
- FR-33 confines course writes to routes protected by the existing X-Admin-Key interceptor.
- FR-34 retains runtime ADMIN_API_KEY binding via admin.api.key. An empty expected key cannot authorize requests. Tests supply only a synthetic property.

## MVC test isolation follow-up

Changed only the import and annotation on `CourseAuthorizationTest.MvcConfig` from `@Configuration` to Spring Boot's `@TestConfiguration`. The explicit `@SpringJUnitWebConfig(CourseAuthorizationTest.MvcConfig.class)` still loads the configuration for this test. All nine scenarios and assertions are unchanged.

The application uses the default `@SpringBootApplication` scan. A direct check of Spring Boot's `TestTypeExcludeFilter` against compiled class metadata excluded the nested test `MvcConfig` and kept production `WebConfig` eligible for scanning (exit 0).

The offline Maven rerun selected only `CourseAuthorizationTest`. All 9 passed with 0 failures, 0 errors and 0 skipped (exit 0). No full application context was started and no MySQL connection was made. Isolated database integration remains pending.

## Original verification on Windows

Added `backend/src/test/java/com/learnobots/backend/CourseAuthorizationTest.java`. MvcConfig and setUp load real Spring MVC routing, WebConfig, interceptor, both course controllers and service with seven mocked repositories. publicList, publicPostRemoved, rejectAdminRequests (missing and wrong keys), adminReads, adminCreate, blankTitle, adminUpdate and adminDelete cover the course contract. assertUntouched checks zero repository interactions and unchanged synthetic fields after rejection. No persistence or cascading database deletion was exercised.

| Check | Result | Exit |
| --- | --- | --- |
| Offline Maven compile | Success | 0 |
| CourseAuthorizationTest | 9 passed | 0 |
| Independent backend suite including focused tests | 66 passed, 0 failures, 0 errors, 0 skipped within selection | 0 |
| npm ci --no-audit --no-fund | 273 packages, lockfile unchanged | 0 |
| npm run build | Success | 0 |
| npm test | 21 passed across 2 files | 0 |
| BackendApplicationTests.contextLoads | BLOCKED pending isolated MySQL | No run |
| GroqServiceLiveTest | SKIPPED by explicit exclusion | No run |

Initial sandbox cache and registry access failures were resolved using a workspace copy of cached Maven artifacts and approved npm access. Maven 3.10.0 ran offline. GROQ_API_KEY was unset for verification. No application server or database was started. Existing lint and audit findings and session, persistence and retrieval limitations remain outside scope. No frontend code changed. This report is the third changed file.

Repeat from the project root with dependencies cached and installed:

```powershell
$env:GROQ_API_KEY = $null
Push-Location backend
.\mvnw.cmd -o compile
.\mvnw.cmd -o test "-Dtest=CourseAuthorizationTest"
.\mvnw.cmd -o test "-Dtest=*Test,!GroqServiceLiveTest,!BackendApplicationTests"
Pop-Location
Push-Location frontend
npm.cmd run build
npm.cmd test
Pop-Location
```

## Pending isolated integration check

Please create a fresh local MySQL schema and dedicated account in a private MySQL admin session. Stop if either already exists. Run statements individually. MySQL 8.0.18+ can generate the password and display it privately. Keep it out of chat and files.

```sql
CREATE DATABASE learnobots_phase2a_test CHARACTER SET utf8mb4;
CREATE USER 'learnobots_p2a'@'localhost' IDENTIFIED BY RANDOM PASSWORD;
GRANT ALL PRIVILEGES ON `learnobots\_phase2a\_test`.* TO 'learnobots_p2a'@'localhost';
SHOW GRANTS FOR 'learnobots_p2a'@'localhost';
```

Confirm access is limited to the new schema. The grant escapes wildcard underscores for standard MySQL database grants. If partial_revokes is enabled, use literal underscores instead. Hibernate uses ddl-auto=update. Run only in a fresh PowerShell window from the project root with the dedicated account and local MySQL on port 3306. The Spring datasource override replaces the default URL.

```powershell
$env:GROQ_API_KEY = $null
$env:SPRING_DATASOURCE_URL = 'jdbc:mysql://localhost:3306/learnobots_phase2a_test'
$env:SPRING_DATASOURCE_USERNAME = 'learnobots_p2a'
$credential = Get-Credential -UserName 'learnobots_p2a' -Message 'Enter the isolated MySQL password locally'
if (!$credential) { throw 'Credentials required' }
Push-Location backend
try {
    $env:SPRING_DATASOURCE_PASSWORD = $credential.GetNetworkCredential().Password
    .\mvnw.cmd -o test
    Write-Output "Maven exit $LASTEXITCODE"
} finally {
    $env:SPRING_DATASOURCE_PASSWORD = $null
    $credential = $null
    Pop-Location
}
```

Close the dedicated shell afterward. The live test uses a JUnit assumption to skip when GROQ_API_KEY is absent. Review Surefire counts before accepting database integration. No publication or Phase 2B work is included.
