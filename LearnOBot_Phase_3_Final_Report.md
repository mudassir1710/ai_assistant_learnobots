# LearnOBot Phase 3 final report

20 December 2026 · `integration/five-hour-sprint` · Local commits only

**Phase 3 accepted. Offline and isolated MySQL verification passed.** The clean baseline `8617b08d18140902fe578498e13ea10cda050653` includes approved Phase 2 implementation `df267aa57e83aeab35bc248abb3cb44bee6ef217` and both documentation commits. The final tested implementation is `4422e0eeab921760acba4c03d47c1b9d009466ae`.

## Implementation and requirements

| Local checkpoint | Changes |
| --- | --- |
| `c7c9876bab92eba512c1ea430deb41d3fa087a74` | **FR-27–32** · Validate PDF and UTF-8 TXT content, declared type, actual bytes and readable text before storage. Preserve metadata, PDF page positions including blank pages, and TXT page 1. Bound extraction and split long text without breaking surrogate pairs. |
| `1bb07d638b4712dc34ced90ecaeacf5fad337bd4` | **FR-27–32, FR-36, FR-38, NFR-13** · Verified admin protection for upload, list, view, rename and delete. Connected inline rename to the existing endpoint. Lock rows during writes. Clean up failed uploads and stage file deletions until transaction completion. Material deletion removes chunks, progress and source references while preserving messages. Course deletion also removes its sessions and messages. |
| `9a62dea41648d8009ff6b7a37526d10ee60b82e9` | **FR-15–20, FR-52–53, NFR-8–9** · Check course, material and page before ranking. Preserve BM25, embeddings, fusion and diversity selection. Add `rag.min-bm25` (default 0) alongside `rag.min-cosine` (0.30). Send untrusted passages separately from tutor instructions. Require cited passage numbers, exact excerpts and relevant terms. Recheck pages and titles under lock and cite each material page once. Missing or inadequate evidence triggers general chat with `grounded=false` and no sources. |
| `4422e0eeab921760acba4c03d47c1b9d009466ae` | **FR-36, FR-38, NFR-13** · Block deletion if a previous attempt left only a staged file. Preserve the row and file for recovery. |

## Verification

| Check | Actual result |
| --- | --- |
| Focused backend tests | 14 upload and chunking checks, 56 administration and related regression checks, and 57 retrieval and chat checks passed in overlapping batches. The interrupted-deletion test failed before the fix and passed afterward. |
| Final backend run in `backend` · `.\mvnw.cmd -o "-Dpdfbox.fontcache=target" test` with `SPRING_DATASOURCE_URL=disabled` and `GROQ_API_KEY` cleared | **BUILD SUCCESS** · 149 reported, **143 passed**, 0 failures, 0 errors, 6 skipped. All 9 file lifecycle tests passed with real temporary files and simulated transaction outcomes. |
| Frontend in `frontend` · `npm.cmd test`, `npm.cmd run lint`, `npm.cmd run build` | **34 passed**, 0 failed or skipped. Lint reported 0 errors and 0 warnings. TypeScript and Vite build passed. |
| Headless Chrome using the production build and simulated API responses | Upload, metadata display, blank-title rejection, failed rename and retry, save and deletion passed. The temporary helper was in ignored build output. |

Five offline skips cover the four MySQL classes below. Surefire counts the disabled parameterized chat class once. The sixth skip was live Groq, which remains untested.

## Isolated MySQL verification

**BUILD SUCCESS** with 6 tests run, **6 passed**, 0 failures, 0 errors and 0 skipped. Mudassir ran the batch on `learnobotsprinttest` as `learnobots_sprint`. The four saved Surefire reports confirm one startup test, one repository filtering test, two chat rollback cases and two material transaction tests covering rollback, committed deletion and course cleanup.

To reproduce the run, use a fresh PowerShell window. The password stays local.

```powershell
Set-Location 'C:\Users\Mudassir\LearnOBot-Development\LearnOBot-FinalSprint\backend'
$env:GROQ_API_KEY = $null
$env:SPRING_DATASOURCE_URL = 'jdbc:mysql://localhost:3306/learnobotsprinttest'
$env:SPRING_DATASOURCE_USERNAME = 'learnobots_sprint'
try {
    $env:DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Sprint database password' -AsSecureString)).Password
    if (-not $env:DB_PASSWORD) { throw 'Sprint password is required.' }
    .\mvnw.cmd -o '-Dtest=BackendApplicationTests,ChatSessionRepositoryTests,ChatTransactionTests,MaterialTransactionTests' test
} finally {
    $env:DB_PASSWORD = $null
}
```

## Limits and review

- The existing 10 MB limit uses Spring's 10 MiB convention (10,485,760 bytes). The 1,000,000-character budget counts UTF-16 code units including extracted separators. Additional processing limits of 2,000 PDF pages, 1,000,000 text positions and 2,000,000 operators may reject dense PDFs. Scans need selectable text.
- MySQL cannot roll back filesystem operations. Spring callbacks restore or discard files. Crashes, uncertain commits or failed cleanup may need manual reconciliation against the material row as described in [README](README.md#upload-rules).
- Exact quotes and term overlap can reject paraphrases or accept misleading text. Answer accuracy and prompt-injection resistance remain imperfect. Live behavior and the 10-second response target remain unmeasured.
- No dependencies changed. The nine moderate development findings from Phase 2 were outside this work and were not re-audited. Progress stores learner, course and material IDs. No learner deletion path was present. Phase 3 was accepted after the isolated run.

## Changed files

The 30 implementation files are grouped below. Java names omit `.java` and the shared `com/learnobots/backend/` prefix.

- Main · `rag/{HybridRanker,RagSettings,TextChunker}`, `repository/{CourseRepository,MaterialRepository}`, `service/{ChatService,ChatTurnPersistence,CourseAdminService,GroundedAnswer,HybridCourseRetriever,IndexedPassage,KeywordCourseRetriever,MaterialFiles,MaterialService,MaterialUpload}` and `backend/src/main/resources/application.properties`.
- Tests · `ChatTransactionTests`, `CourseAuthorizationTest`, `MaterialTransactionTests`, `OfflineChatServer`, `rag/{HybridRankerTest,TextChunkerTest}` and `service/{ChatServiceTest,GroqServiceTest,MaterialLifecycleTest,MaterialRetrievalTest}`.
- Frontend and documentation · `frontend/src/{api.ts,api.test.ts,components/AdminView.tsx}` and `README.md`.

The working tree was clean at the implementation checkpoint. Commit `b7c9e6c6e4e121c434c62654dd4759316cfe694f` added `LearnOBot_Phase_3_Final_Report.md`. The latest report SHA is available with `git log -1 --format=%H -- LearnOBot_Phase_3_Final_Report.md`. Any GitHub publication requires Mudassir's explicit approval of publication, branch name and pull request title.
