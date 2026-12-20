# LearnOBot Phase 4 final report

20 December 2026 · `integration/five-hour-sprint` · Local commits only

**Phase 4 accepted after offline and isolated MySQL verification passed.** FR-44 remains partial under the approved anonymous chat policy.

## Baseline and checkpoints

The clean starting HEAD `b7c9e6c6e4e121c434c62654dd4759316cfe694f` contains approved Phase 3 implementation `4422e0eeab921760acba4c03d47c1b9d009466ae` and the Phase 3 report. The Phase 4 coding baseline was `b139c0687008befdf3eb573bd5b1978670ddd167` after recording Mudassir’s isolated Phase 3 result. All four saved Surefire reports confirmed **6 passed, 0 failures, 0 errors, 0 skipped** and Mudassir reported **BUILD SUCCESS**.

| Checkpoint | Scope |
| --- | --- |
| `5e039b6601689925765eb9f0c1b93cbd8bdfb52c` | **FR-35, FR-37, FR-39, NFR-13** · Protected learner CRUD, minimal public profiles, transactional deletion and learner revalidation when saving chat. |
| `802d7307143dfca4571515a24c32e7e9dd827bb8` | **FR-40–42, NFR-13** · Persistent progress with learner, course and material checks, one row per learner/material and modification timestamps. |
| `754bd4181b4ee4422870da23e8d861c5302a6a13` | Same-browser learner switching regression and three opt-in MySQL tests for persistence, concurrent writes, rollback and deletion. |
| `31e01209745ede0a1d4ea1aa585738531195d30c` | **FR-35, FR-40–43, FR-49** · Learner administration with confirmation, profile selection, material controls and browser-owned chat history. |
| `65477d429ca5efef23ccd48edaaf55c9a2eae3a0` | **Final tested implementation** · Keep the selected course when switching learners and allow retrying a failed history request. |

**FR-44 is partially fulfilled.** Linked chats keep their learner association. Anonymous sessions remain permitted with `learnerId=null` and are never reassigned. No student login or personalized recommendations were added.

## API contracts

| Endpoint | Contract |
| --- | --- |
| `GET, POST /api/admin/learners` | List or create learners. Creation accepts `name` and `email` and returns 201. |
| `GET, PUT, DELETE /api/admin/learners/{id}` | View, replace name and email, or delete with 204. Admin responses include `id`, `name`, `email` and `createdAt`. |
| `GET /api/learners` | Public selector returns only `id` and `name`. |
| `GET /api/learners/{learnerId}/courses/{courseId}/progress` | Return one entry per current material with `learnerId`, `courseId`, `materialId`, `status` and `updatedAt`. Missing rows read as `NOT_STARTED` with a null timestamp. |
| `PUT /api/learners/{learnerId}/courses/{courseId}/progress/{materialId}` | JSON body such as `{"status":"IN_PROGRESS"}`. Accepts exactly `NOT_STARTED`, `IN_PROGRESS` or `COMPLETED`. Returns the saved entry. |
| `POST /api/chat` | Include `courseId`, `message`, `sessionId` and `learnerId`. Continuation requires the original learner, course and browser owner. |
| `GET /api/chat/sessions?learnerId={id}` and `GET /api/chat/sessions/{sessionId}/messages?learnerId={id}` | Existing cookie-protected history. Session lists exclude anonymous chats. Messages load on demand. |

Admin routes require `X-Admin-Key`. Names are trimmed and limited to 255 characters. Email is required, trimmed, lowercased and checked for valid format and uniqueness, with a maximum of 254 characters. Errors use sanitized messages with 400 for invalid input, 401 for failed admin access, 403 for denied chat access, 404 for missing resources or cross-course materials, and 409 for duplicate email.

## Integrity and privacy

- The existing JPA mappings declare unique email and learner/material constraints. No schema migration, foreign key changes or data backfill were introduced. The live schema was not inspected. Integrity relies on the existing database constraints and application transactions.
- Progress writes lock the course, learner and material before updating. The learner write lock serializes first writes. Chat takes a shared learner lock after generation. Deletion takes the exclusive learner lock and removes that learner’s citations, messages, sessions and progress before the learner. Shared courses, files, materials, other learners and anonymous sessions stay outside the deletion scope.
- Use synthetic data only. Selection does not authenticate a student. Anyone with API access can read and change demo progress. People sharing a browser profile can access its linked history. Lock the admin screen before sharing a device.
- Linked transcripts stay out of anonymous local storage. Switching clears the draft, messages and sources. Reload starts anonymously. Reopening a linked chat restores its text and grounding flags. The existing history API omits citation details. Dashboard message counts for linked learners reflect chats opened this visit.

## Verification

| Check | Observed result |
| --- | --- |
| Focused offline backend batches | 68 passed for CRUD and ownership, 74 passed including progress, then 39 passed and 3 MySQL cases skipped for switching and transaction coverage. Batches overlap. |
| `backend` · `.\mvnw.cmd -o "-Dpdfbox.fontcache=target" test` with `SPRING_DATASOURCE_URL=disabled` and `GROQ_API_KEY` cleared | **BUILD SUCCESS** · 24 Surefire reports, 177 reported, **168 passed**, 0 failures, 0 errors, **9 skipped**. |
| `frontend` · `npm.cmd test`, `npm.cmd run lint`, `npm.cmd run build` | **48 passed** in 4 files, 0 failed or skipped. Lint passed without warnings. TypeScript and Vite production build passed. |
| Production UI in headless Chrome, simulated responses and blocked external connections | Desktop and 375 px mobile checks passed. Covered CRUD, duplicate handling, confirmation and cancellation, locking, progress save and rejection, learner and course switching, delayed history, retry, draft clearing, dashboard isolation and return to anonymous mode after deletion. The temporary helper is in ignored build output. |

Eight skipped entries belong to five MySQL classes. Surefire counts the disabled parameterized chat rollback test once. The ninth skip is live Groq. The separate isolated run covered the database cases. Live Groq remained disabled. Live performance and restart behavior remain unmeasured. No dependencies changed. The nine moderate development findings from Phase 2 were not re-audited.

## Isolated MySQL verification

**BUILD SUCCESS** with 9 tests run, **9 passed**, 0 failures, 0 errors and 0 skipped. Mudassir ran the batch on `learnobotsprinttest` as `learnobots_sprint`. The five saved Surefire reports confirm one startup test, one repository test, two chat rollback cases, two material transaction cases and three learner transaction cases. These covered persistence across transactions, concurrent updates and rollback followed by targeted deletion while preserving other records and the shared file.

To reproduce the run, use a fresh PowerShell window and the dedicated sprint account. The password prompt is local.

```powershell
Set-Location 'C:\Users\Mudassir\LearnOBot-Development\LearnOBot-FinalSprint\backend'
$env:GROQ_API_KEY = $null
$env:SPRING_DATASOURCE_URL = 'jdbc:mysql://localhost:3306/learnobotsprinttest'
$env:SPRING_DATASOURCE_USERNAME = 'learnobots_sprint'
try {
    $env:DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Sprint database password' -AsSecureString)).Password
    if (-not $env:DB_PASSWORD) { throw 'Sprint password is required.' }
    .\mvnw.cmd -o '-Dtest=BackendApplicationTests,ChatSessionRepositoryTests,ChatTransactionTests,MaterialTransactionTests,LearnerTransactionTests' test
} finally {
    $env:DB_PASSWORD = $null
}
```

## Changed files and Git

Java groups omit `.java` and the shared `com/learnobots/backend/` package prefix.

- Backend · `config/FrontendOrigins`, `controller/{AdminLearnerController,ApiExceptionHandler,LearnerController,ProgressController}`, `dto/{LearnerOption,ProgressView}`, `entity/ChatSession`, `repository/{ChatSessionRepository,LearnerRepository,MaterialRepository,ProgressRepository}`, `security/AdminKeyInterceptor`, `service/{ChatTurnPersistence,DuplicateLearnerEmailException,LearnerService,ProgressService}`.
- Backend tests · `ChatOwnershipTest`, `LearnerApiTest`, `LearnerTransactionTests`, `OfflineChatServer`, `service/ChatServiceTest`.
- Frontend under `frontend/src` · `App.tsx`, `api.ts`, `api.test.ts`, `types.ts`, `storage.ts`, `storage.test.ts`, `index.css`, `lib/{history.ts,history.test.ts}`, `components/{AdminView,ChatView,DashboardView,EmptyState,LearnerAdmin,LearnerPicker,Sidebar}.tsx`.
- Documentation · `LearnOBot_Phase_3_Final_Report.md`, `README.md`, `frontend/FRONTEND.md` and `LearnOBot_Phase_4_Final_Report.md`.

The final working tree is clean. Commit `712d4e27e20b00557fba37de7d2031707a3a453d` added the initial report. Run `git log -1 --format=%H -- LearnOBot_Phase_4_Final_Report.md` for the latest report SHA. No branch changes, publication or pull request occurred. Any GitHub publication requires Mudassir’s explicit approval, including the branch name and pull request title.
