# LearnOBots AI Learning Assistant

LearnOBots is a web app where students pick a course and ask an AI tutor a question. New grounded answers cite the material title and page. The app labels general answers separately.

Built for SE 200 Software Engineering, SEECS, NUST.

**University prototype for synthetic learners.** Use approved materials only. The browser and admin key controls do not establish student or administrator identity. See the [acceptance report](LearnOBot_Final_Acceptance_Report.md), [requirements matrix](LearnOBot_Requirements_Traceability_Matrix.md) and [demo runbook](LearnOBot_Demo_Runbook.md).

**Phase 6 prototype accepted for synthetic data.** After independent documentation review, Mudassir accepted the [documented limitations](LearnOBot_Final_Acceptance_Report.md#release-review) as development lead. Formal instructor or company SRS approval is separate. Publication and merge remain unauthorized.

The three automated suites reported 256 passes. Mudassir completed the [manual demonstration](LearnOBot_Demo_Runbook.md#final-verification-results). All three local browser chat requests met the ten-second target.

## Team

The SRS assigns these work areas. The Git history also records shared integration, testing and fixes.

| Team member | Work area |
| --- | --- |
| Mudassir Azam | AI chat, Groq integration and project integration |
| Fatima Zahra Mustapha | React and TypeScript frontend, usability and tests |
| Khizer Hayyat | MySQL database and administration backend |
| Muhammad Rayyan Bilal | Retrieval, text processing and vector search |

## What it does

- Lists courses and the materials uploaded for each course.
- Answers questions in simple language using the Groq API.
- Finds matching passages in uploaded PDF and TXT files with hybrid search (keywords + vectors) and cites them.
- Labels answers as **Based on course material** or **General knowledge**.
- Keeps each conversation in a session, so follow-up questions have context.
- Lets administrators manage courses, materials and synthetic learners.
- Tracks each demo learner's material progress and shows their chats from the current browser.
- Shows saved progress by course and recommends up to three incomplete materials.

## Technology

| Part | Technology |
|---|---|
| Backend | Java 25, Spring Boot 4.0.9, Maven |
| Database | MySQL, Spring Data JPA (Hibernate) |
| AI | Groq API, model `openai/gpt-oss-20b` |
| PDF text | Apache PDFBox |
| Frontend | React, TypeScript, Vite |

## Architecture and data

React calls Spring MVC over JSON, except for multipart uploads. An interceptor checks `X-Admin-Key` on `/api/admin/**`. Chat additionally checks the request origin and browser cookie. Services validate input, call the retriever and Groq when needed, and persist through JPA. Chat calls the provider outside the write transaction, then rechecks ownership and references under locks before committing the turn. A failed turn rolls back together.

```mermaid
flowchart LR
  UI[React] --> MVC[Spring MVC]
  MVC --> Services[Java services]
  Services --> RAG[Hybrid retrieval]
  Services --> Groq[Groq over HTTPS]
  Services --> JPA[Spring Data JPA]
  RAG --> JPA
  JPA --> DB[(MySQL)]
  Services --> Files[Local uploads]
```

| Parent | Dependent data and deletion behavior |
|---|---|
| Course | Materials, progress and chat sessions are course-specific. Removing a course also removes its files, chunks, messages and citations. |
| Material | Chunks keep page, text, vector and version. Deletion removes the file, chunks, progress and citations. Chat text remains. |
| Learner | Each email is unique. Each learner and material pair has at most one progress row. Removing a learner removes their progress, linked sessions, messages and citations. Anonymous sessions remain. |
| Chat session | Holds a course ID, optional learner ID, browser token hash and expiration. Messages link by session ID. Each source links an assistant message to a material and page. |

Relationships use scalar IDs. Services enforce ownership and cascade deletion in transactions. The database and local filesystem have separate recovery behavior.

## Windows setup

Use Java 25, MySQL on port 3306, Node.js with npm and Windows PowerShell. Maven is included through the wrapper. Installation and external access require approval. The offline checks below work from an existing dependency cache without database or Groq access.

### Backend

Use a fresh, dedicated MySQL schema and account restricted to that schema. Never point a test at an earlier project database. The bundled default URL refers to the historical development database, so **set an explicit approved URL before starting Spring**. Hibernate uses `ddl-auto=update` and can change tables at startup. Use the [demo runbook](LearnOBot_Demo_Runbook.md) for the separate sprint test schema and authorization gates.

| Environment variable | Purpose |
|---|---|
| `SPRING_DATASOURCE_URL` | JDBC URL for the approved isolated schema |
| `DB_USERNAME`, `DB_PASSWORD` | Runtime database account and password. Spring datasource overrides take precedence. |
| `ADMIN_API_KEY` | Required for administration. An empty key denies access. |
| `GROQ_API_KEY` | Required only for real AI answers. Leave unset unless explicitly approved. |
| `GROQ_MODEL` | Optional model override. The default is `openai/gpt-oss-20b`. |
| `FRONTEND_ORIGINS` | Comma-separated explicit HTTPS origins or local HTTP origins on localhost. Development defaults to `http://localhost:5173`. |
| `VITE_API_URL` | Public backend origin for the frontend build or dev server. Never place secrets in Vite variables. |

In a fresh PowerShell terminal at the project root, use an approved local schema. Keep secrets private and close the terminal when done.

```powershell
Set-Location backend
$schema = Read-Host 'Approved new demo schema name'
if ($schema -notmatch '^[A-Za-z0-9_]+$' -or $schema -eq 'learnobots_db') { throw 'Use a dedicated demo schema.' }
$env:SPRING_DATASOURCE_URL = "jdbc:mysql://localhost:3306/$schema"
$env:DB_USERNAME = Read-Host 'Dedicated database username'
$env:DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Database password' -AsSecureString)).Password
$env:ADMIN_API_KEY = [Net.NetworkCredential]::new('', (Read-Host 'Demo admin key' -AsSecureString)).Password
$env:GROQ_API_KEY = $null
try {
    .\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.address=127.0.0.1 --chat.allow-loopback-http=true"
} finally {
    $env:DB_PASSWORD = $null
    $env:ADMIN_API_KEY = $null
}
```

Check `http://localhost:8080/api/health`. This setup supports administration and saved progress. Chat returns 503 without an authorized AI key. Local HTTP requires explicit loopback opt-in. Use HTTPS elsewhere.

### Frontend

In a second terminal at the project root, run `npm.cmd ci --no-audit --no-fund` inside `frontend` only when an approved installation is needed.

```powershell
Set-Location frontend
$env:VITE_API_URL = 'http://localhost:8080'
npm.cmd run dev
```

Open `http://localhost:5173`. Keep both browser URLs on `localhost` for cookie delivery.

### First use

1. Open the **Admin** tab and enter your `ADMIN_API_KEY`.
2. Add a course.
3. Select the course and upload a PDF or TXT file.
4. In **Learn**, choose the course. Only with approved live access, ask about a specific fact in the file.

A new grounded answer should show **Based on course material** and a source chip such as `Notes · p. 3`. Click the chip to highlight the source card in the Sources panel.

## Upload rules

- File types: PDF and TXT only.
- Each upload may contain up to 10 MB (10 MiB, 10,485,760 bytes, matching Spring multipart settings).
- Extracted text may contain up to 1,000,000 UTF-16 code units across all pages, including separators. Save TXT as UTF-8. TXT references use page 1.
- PDF processing stops at 2,000 pages, 1,000,000 text positions or 2,000,000 content operators to limit work on dense or malformed documents.
- Scanned PDFs without selectable text are rejected, because there is nothing to extract.
- Uploaded files are stored in `backend/uploads/`. This folder is not committed to Git.
- A database rollback triggers cleanup of new uploads. Deletion stages each file in the same folder with a `.pending-delete` suffix. Spring restores it on rollback or removes it after commit. If the process stops mid-operation or cleanup fails, reconcile the staged file against the corresponding material row before restoring or removing it.

If local chunking or embedding fails after storage, the material remains in the catalog with `indexingFailed=true`. It cannot support citations. Upload a new copy when indexing is available. Review existing progress and citations before deciding whether to delete the old record. A database failure still rolls back the upload.

## Synthetic learners and progress

Use **Admin → Learners** to create demo profiles with fictitious names and unique addresses such as `demo@example.test`. Only administrators can see email addresses. Lock the admin screen before sharing the browser.

In **Learn**, choose a demo learner in the course menu. Select **New chat** to see the course materials and change a status. The choices are **Not started** (`NOT_STARTED`), **In progress** (`IN_PROGRESS`) and **Completed** (`COMPLETED`). Each change saves to MySQL. A material with no saved row starts at `NOT_STARTED` with a null `updatedAt`.

Selection does not authenticate anyone. Anyone with API access can see demo names and read or change synthetic progress. Linked history additionally requires the original browser cookie. Anyone sharing that browser profile can select its learners. Switching clears the current transcript and draft, and keeps the course selected. Reloading starts in anonymous mode. Reselect a learner to reopen linked chats. Anonymous chats stay anonymous.

## Learner dashboard

Choose a demo learner in **Learn**, then open **Dashboard**. The dashboard reads current material statuses each time you visit. If a save is pending for the selected profile, it waits for the result. Use **Try again** after a failed dashboard request. Anonymous visitors see browser activity and a prompt to select a learner.

Course and overall progress count completed materials divided by current materials, rounded to two decimal places as a percentage. Overall progress counts every material equally. An empty course stays visible without a percentage. Missing progress counts as not started.

The first eligible course is the one with the fewest completed materials, with ties broken by lowest course ID. Empty and fully completed courses are ineligible. Recommendations include up to three not-started or in-progress materials from that course in ascending material ID order. Select one to open its course and focus the material in **Learn**. This action does not modify progress or send a chat.

## API overview

| Method and path | Purpose |
|---|---|
| `GET /api/health` | Backend status |
| `GET /api/courses` | List courses |
| `GET /api/courses/{id}/materials` | List the materials of a course |
| `GET /api/learners` | List synthetic learner IDs and display names only |
| `GET /api/learners/{learnerId}/dashboard` | Return the learner ID, available course count, overall and per-course progress, and recommendations |
| `GET /api/learners/{learnerId}/recommendations` | Return up to three entries with `materialId`, `materialTitle`, `courseId` and `courseTitle`, or an empty list if none qualify |
| `GET /api/learners/{learnerId}/progress` | One entry per current material across all courses |
| `PUT /api/learners/{learnerId}/progress/{materialId}` | Save the same status JSON as the course-scoped route. The server resolves the course and checks it under lock. |
| `GET /api/learners/{learnerId}/courses/{courseId}/progress` | One entry per material with learner, course and material IDs, status and last modification time |
| `PUT /api/learners/{learnerId}/courses/{courseId}/progress/{materialId}` | Save a status using a JSON body such as `{"status":"IN_PROGRESS"}` |
| `POST /api/chat` | Start a chat or continue one owned by this browser |
| `GET /api/chat/sessions?learnerId=` | This browser's active sessions for the specified learner |
| `GET /api/chat/sessions/{id}/messages?learnerId=` | This browser's messages for that linked learner and session |

Progress responses contain `learnerId`, `courseId`, `materialId`, `status` and `updatedAt`. The frontend retains the course-scoped forms. A dashboard includes `learnerId`, `availableCourses`, `overall`, `courses` and `recommendations`. Each course provides `courseId`, `courseTitle` and `progress`. Both count objects use `totalMaterials`, `completed`, `inProgress`, `notStarted` and `completionPercent`.

Admin requests need the header `X-Admin-Key`. A missing or wrong key returns 401.

| Method and path | Purpose |
|---|---|
| `GET, POST /api/admin/courses` | List or add courses |
| `GET, PUT, DELETE /api/admin/courses/{id}` | View, edit or delete a course (deleting removes its materials, progress and chats) |
| `GET, POST /api/admin/courses/{id}/materials` | List or upload materials |
| `GET, PUT, DELETE /api/admin/materials/{id}` | View, rename or delete a material |
| `GET, POST /api/admin/learners` | List learners or add one with a JSON body containing `name` and `email` |
| `GET, PUT, DELETE /api/admin/learners/{id}` | View or update a learner, or delete that learner and their progress, sessions, messages and citations |
| `GET /api/admin/rag/search?courseId={id}&q={question}` | Inspect ranked material IDs, titles, pages, scores and short passage previews |

Course writes use `title` and `description`. Material creation takes multipart `file` and optional `title`. Rename uses a JSON `title`. Material responses expose `id`, `courseId`, `title`, `fileType`, `fileSize`, `pageCount`, `uploadedAt` and `indexingFailed`. File paths stay on the server. Admin creates return 201, reads and updates 200, and deletes 204.

Learner names must contain 1–255 characters after trimming. The service trims and lowercases email addresses, requires a valid address of at most 254 characters and returns 409 on a duplicate. The learner response also contains `id` and `createdAt`. Progress updates require an existing learner and a material in the specified course. Missing or mismatched resources return 404 and invalid states return 400.

Both dashboard and recommendation reads are public prototype endpoints. They return 404 for an unknown learner and use `Cache-Control: no-store` on success. The [Phase 5 report](LearnOBot_Phase_5_Final_Report.md) describes the response fields and isolated verification.

Session summaries return `id`, `courseId` and `createdAt`. A history entry contains `id`, `role`, `content`, `grounded` and `createdAt`. Historical source details are absent. Chat validates a trimmed question of 1–2,000 characters and sends up to six recent messages in chronological order. The provider completion budget is 500 tokens.

Chat request:

```json
{ "courseId": 1, "message": "What is a variable?", "sessionId": null, "learnerId": null }
```

Chat response:

```json
{
  "sessionId": 1,
  "answer": "A variable is ...",
  "grounded": true,
  "sources": [ { "resourceId": 1, "title": "PythonNotes", "page": 1 } ]
}
```

Chat POSTs require JSON and an approved Origin from `FRONTEND_ORIGINS` or the same HTTPS origin. Use `credentials: 'include'` for cross-origin chat requests. The browser receives a host-only HttpOnly cookie on a successful first chat. Continue with the same course and learner (including null). Learner history excludes anonymous sessions. A missing, expired or mismatched credential or a session created before Phase 2B requires starting a new chat.

Controller errors use `{ "error": "message" }`. Common statuses include 400 for invalid input, 401 for an incorrect admin key, 403 for denied chat access, 404 for a missing resource, 415 for unsupported media, 429 for AI rate limiting and 503 for service unavailability.

## How retrieval works

Code: `backend/src/main/java/com/learnobots/backend/rag/`

1. **Upload**: each page is split into chunks of about 900 characters at sentence boundaries, with 150 characters of overlap (`TextChunker`). Each chunk is turned into a 512-number vector (`HashingEmbedder`) and saved with the chunk.
2. **Question**: the question is analysed the same way (lower case, stop words removed, word endings and synonyms normalised, `TextAnalyzer`) and turned into a vector.
3. **Two rankings**: chunks are ranked by BM25 keyword score (`Bm25Index`) and by cosine similarity to the question vector (`VectorMath`). The chunk and material must belong to the selected course and identify a valid page. A candidate must exceed either the BM25 floor (`rag.min-bm25`, default 0) or the cosine floor (`rag.min-cosine`, default 0.30).
4. **Merge**: the two rankings are combined with Reciprocal Rank Fusion (`RankFusion`).
5. **Diversity**: Maximal Marginal Relevance (`MmrSelector`) picks the top 4 so that near-copies of the same passage are not all sent to the AI.
6. **Answer generation** sends the chosen passages as untrusted JSON data, separate from the tutor instructions. A course-based answer must identify its passages and quote supporting text. The server checks the passage numbers, verbatim text and overlap with question and answer terms. It cites each material page once using the current title. With no qualifying passage the answer is general. When retrieved evidence is insufficient, a separate general call omits the passages and the saved reply explicitly states the limitation. Both paths set `grounded=false` and return no citations.

These checks can reject valid paraphrases and accept misleading excerpts. They cannot guarantee accuracy or prevent every prompt injection.

Settings are in `application.properties` under `rag.`. Chunks uploaded before vector search existed are embedded automatically when the backend starts. To see what the retriever finds for a question, call `GET /api/admin/rag/search?courseId=1&q=what is a loop` with the `X-Admin-Key` header.

## Offline tests

Run each block from the repository root in a fresh PowerShell window with dependencies already cached.

```powershell
cd backend
$env:SPRING_DATASOURCE_URL = 'disabled'
$env:GROQ_API_KEY = $null
.\mvnw.cmd -o "-Dpdfbox.fontcache=target" test
```

This skips the isolated database tests and live Groq. Archive any needed Surefire results before another run replaces them.

```powershell
cd frontend
npm.cmd test
npm.cmd run lint
npm.cmd run build
node tests/dashboard.browser.mjs
```

The browser check uses headless Chrome, a loopback server and synthetic responses. Set `CHROME_PATH` if Chrome is installed outside its standard Windows location.

## Project layout

```
backend/src/main/java/com/learnobots/backend/
  controller/   REST endpoints
  service/      chat logic, Groq client, material upload, retriever
  rag/          text analysis, chunking, embeddings, BM25, rank fusion, MMR
  entity/       database tables
  repository/   database access
  dto/          request and response objects
  security/     admin key check
  config/       web configuration
frontend/src/
  components/   chat, sidebar, sources panel, admin screen
  api.ts        calls to the backend
```

## Known limits

- There is no student login. A browser profile shares one chat credential for up to 30 days. Clearing cookies or reaching expiry ends server access. Local transcripts can remain readable on a shared profile. Use synthetic data only.
- Reopened learner chats show saved answers and grounding labels without the original citation references. Inspect citations on the new response. In the final demo, initial history requests returned 403 and existing chats loaded after refresh. The cause remains unconfirmed.
- Progress is stored on the server. Chat statistics are separate. Message counts for a selected learner cover chats opened in the current visit. Reopen the dashboard to see changes made elsewhere.
- Vectors are made with a local hashing embedder, not a neural model. Word forms (loop, looping) and a few programming synonyms (function = method) match, but unrelated words that mean the same thing do not.
- Only chat allows credentialed CORS. Configure `FRONTEND_ORIGINS` and review cookie delivery before any deployment.

## Troubleshooting

| Problem | What to do |
|---|---|
| `Access denied for user` or `Unable to determine Dialect` | The database variables are missing or wrong in this window. Set them again and check that MySQL is running. |
| `mvnw.cmd is not recognized` | You are in the wrong folder. Run `cd backend` first. |
| Browser shows "Server unreachable" | The backend is not running. Start it and refresh the page. |
| "The AI service is unavailable right now" | Check the authorized backend environment and sanitized provider warnings. Empty replies and timeouts also cause 503. |
| "Admin key is missing or wrong" | Use exactly the value that `ADMIN_API_KEY` had when the backend started. |
| An admin address returns 404 | The backend was started before the code was added. Restart it. |
| Answer says General knowledge although the file is uploaded | The question shares no words with the file, or the file went to another course. Ask with words from the file. |

## Security notes

- Never commit keys or passwords. `uploads/` is in `.gitignore`.
- Rotate any exposed credential through its issuing system. Never share terminal screenshots containing secrets or raw cookies.
- Retrieved material is untrusted. Evidence checks and prompt instructions reduce risk, but do not guarantee correctness or prompt-injection resistance.
