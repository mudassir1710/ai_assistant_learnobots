# LearnOBots AI Learning Assistant

LearnOBots is a web app where students pick a course, ask a question, and get an answer from an AI tutor. When the course has uploaded material that matches the question, the answer is built from that material and shows its sources (file name and page). Otherwise the answer is general and is labelled that way.

Built for SE 200 Software Engineering, SEECS, NUST.

## Team

| Name | Part |
|---|---|
| Mudassir | Chat backend with the Groq API, material upload, frontend |
| Muhammad Rayyan Bilal | RAG & Vector Search (Embeddings, retrieval) |
| [Name] | [Part] |
| [Name] | [Part] |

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

## Before you start

You need:

1. **Java 25** (`java -version`)
2. **MySQL** running on `localhost:3306`
3. **Node.js** (a current LTS version) and npm
4. A **Groq API key** from https://console.groq.com

Maven does not need to be installed. The project includes `mvnw`.

## 1. Create the database

In MySQL Workbench or the `mysql` client:

```sql
CREATE DATABASE learnobots_db CHARACTER SET utf8mb4;
CREATE USER 'learnobots_app'@'localhost' IDENTIFIED BY 'choose-a-password';
GRANT ALL PRIVILEGES ON learnobots_db.* TO 'learnobots_app'@'localhost';
```

The tables are created automatically when the backend starts.

## 2. Set the environment variables

Secrets are never stored in the code. Set these in the same terminal window that starts the backend.

| Variable | Meaning |
|---|---|
| `DB_USERNAME` | MySQL user, for example `learnobots_app` |
| `DB_PASSWORD` | MySQL password |
| `GROQ_API_KEY` | Your Groq API key |
| `ADMIN_API_KEY` | A long secret of your choice. Administrators send it to use the admin screen. |
| `GROQ_MODEL` | Optional. Overrides the default model. |

PowerShell:

```powershell
$env:DB_USERNAME = "learnobots_app"
$env:DB_PASSWORD = "your-database-password"
$env:GROQ_API_KEY = "your-groq-key"
$env:ADMIN_API_KEY = "choose-a-long-secret"
```

macOS or Linux: use `export NAME="value"` instead.

The variables last only as long as the window stays open. If you open a new window, set them again.

## 3. Start the backend

For Phase 2B verification, use the [isolated test and offline browser instructions](LearnOBot_Phase_2B_Final_Report.md) instead of the default database. Chat normally requires HTTPS. For local HTTP development only, opt in and bind the server to loopback.

```powershell
cd backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.address=127.0.0.1 --chat.allow-loopback-http=true"
```

On macOS or Linux, use `./mvnw` with the same arguments.

Wait for `Started BackendApplication`. The backend runs at http://localhost:8080. Check it at http://localhost:8080/api/health.

## 4. Start the frontend

In a second terminal:

```powershell
cd frontend
npm install
npm run dev
```

If PowerShell says scripts are disabled, use `npm.cmd` instead of `npm`.

Open http://localhost:5173. Use `VITE_API_URL=http://localhost:8080` for local HTTP. Check inherited environment variables before building. Keep both browser URLs on `localhost` so the browser can send its chat cookie. For same-origin HTTPS, set `VITE_API_URL` to the site origin.

## 5. First use

1. Open the **Admin** tab and enter your `ADMIN_API_KEY`.
2. Add a course.
3. Select the course and upload a PDF or TXT file.
4. Open the **Learn** tab, choose the course, and ask a question that uses words from the file.

An answer with supporting evidence should show **Based on course material** and a source chip such as `Notes · p. 3`. Click the chip to highlight the source card in the Sources panel.

## Upload rules

- File types: PDF and TXT only.
- Each upload may contain up to 10 MB (10 MiB, 10,485,760 bytes, matching Spring multipart settings).
- Extracted text may contain up to 1,000,000 UTF-16 code units across all pages, including separators. Save TXT as UTF-8. TXT references use page 1.
- PDF processing stops at 2,000 pages, 1,000,000 text positions or 2,000,000 content operators to limit work on dense or malformed documents.
- Scanned PDFs without selectable text are rejected, because there is nothing to extract.
- Uploaded files are stored in `backend/uploads/`. This folder is not committed to Git.
- A database rollback triggers cleanup of new uploads. Deletion stages each file in the same folder with a `.pending-delete` suffix. Spring restores it on rollback or removes it after commit. If the process stops mid-operation or cleanup fails, reconcile the staged file against the corresponding material row before restoring or removing it.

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
| `GET /api/learners/{learnerId}/courses/{courseId}/progress` | One entry per material with learner, course and material IDs, status and last modification time |
| `PUT /api/learners/{learnerId}/courses/{courseId}/progress/{materialId}` | Save a status using a JSON body such as `{"status":"IN_PROGRESS"}` |
| `POST /api/chat` | Start a chat or continue one owned by this browser |
| `GET /api/chat/sessions?learnerId=` | This browser's active sessions for the specified learner |
| `GET /api/chat/sessions/{id}/messages?learnerId=` | This browser's messages for that linked learner and session |

Admin requests need the header `X-Admin-Key`. A missing or wrong key returns 401.

| Method and path | Purpose |
|---|---|
| `GET, POST /api/admin/courses` | List or add courses |
| `GET, PUT, DELETE /api/admin/courses/{id}` | View, edit or delete a course (deleting removes its materials, progress and chats) |
| `GET, POST /api/admin/courses/{id}/materials` | List or upload materials |
| `GET, PUT, DELETE /api/admin/materials/{id}` | View, rename or delete a material |
| `GET, POST /api/admin/learners` | List learners or add one with a JSON body containing `name` and `email` |
| `GET, PUT, DELETE /api/admin/learners/{id}` | View or update a learner, or delete that learner and their progress, sessions, messages and citations |

Learner names must contain 1–255 characters after trimming. The service trims and lowercases email addresses, requires a valid address of at most 254 characters and returns 409 on a duplicate. The learner response also contains `id` and `createdAt`. Progress updates require an existing learner and a material in the specified course. Missing or mismatched resources return 404 and invalid states return 400.

Both dashboard and recommendation reads are public prototype endpoints. They return 404 for an unknown learner and use `Cache-Control: no-store` on success. The [Phase 5 report](LearnOBot_Phase_5_Final_Report.md) describes the response fields and isolated verification.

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

Chat POSTs require JSON and an Origin of `http://localhost:5173` or the same HTTPS origin. Use `credentials: 'include'` for cross-origin chat requests. The browser receives a host-only HttpOnly cookie on a successful first chat. Continue with the same course and learner (including null). Learner history excludes anonymous sessions. A missing, expired or mismatched credential or a session created before Phase 2B requires starting a new chat.

Controller errors use `{ "error": "message" }`. Common statuses include 400 for invalid input, 401 for an incorrect admin key, 403 for denied chat access, 404 for a missing resource, 415 for unsupported media, 429 for AI rate limiting and 503 for service unavailability.

## How retrieval works

[#how-retrieval-works](#how-retrieval-works)

Code: `backend/src/main/java/com/learnobots/backend/rag/`

1. **Upload**: each page is split into chunks of about 900 characters at sentence boundaries, with 150 characters of overlap (`TextChunker`). Each chunk is turned into a 512-number vector (`HashingEmbedder`) and saved with the chunk.
2. **Question**: the question is analysed the same way (lower case, stop words removed, word endings and synonyms normalised, `TextAnalyzer`) and turned into a vector.
3. **Two rankings**: chunks are ranked by BM25 keyword score (`Bm25Index`) and by cosine similarity to the question vector (`VectorMath`). The chunk and material must belong to the selected course and identify a valid page. A candidate must exceed either the BM25 floor (`rag.min-bm25`, default 0) or the cosine floor (`rag.min-cosine`, default 0.30).
4. **Merge**: the two rankings are combined with Reciprocal Rank Fusion (`RankFusion`).
5. **Diversity**: Maximal Marginal Relevance (`MmrSelector`) picks the top 4 so that near-copies of the same passage are not all sent to the AI.
6. **Answer generation** sends the chosen passages as untrusted JSON data, separate from the tutor instructions. A course-based answer must identify its passages and quote supporting text. The server checks the passage numbers, verbatim text and overlap with question and answer terms. It cites each material page once using the current title. Missing passages or invalid evidence trigger a general answer without citations.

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
- Progress is stored on the server. Chat statistics are separate. Message counts for a selected learner cover chats opened in the current visit. Reopen the dashboard to see changes made elsewhere.
- Vectors are made with a local hashing embedder, not a neural model. Word forms (loop, looping) and a few programming synonyms (function = method) match, but unrelated words that mean the same thing do not.
- Cross-origin requests are allowed only from `http://localhost:5173`. Change this before hosting the app.

## Troubleshooting

| Problem | What to do |
|---|---|
| `Access denied for user` or `Unable to determine Dialect` | The database variables are missing or wrong in this window. Set them again and check that MySQL is running. |
| `mvnw.cmd is not recognized` | You are in the wrong folder. Run `cd backend` first. |
| Browser shows "Server unreachable" | The backend is not running. Start it and refresh the page. |
| "The AI service is unavailable right now" | `GROQ_API_KEY` is missing or invalid in the backend window. Look for `AI service problem:` in the backend log. |
| "Admin key is missing or wrong" | Use exactly the value that `ADMIN_API_KEY` had when the backend started. |
| An admin address returns 404 | The backend was started before the code was added. Restart it. |
| Answer says General knowledge although the file is uploaded | The question shares no words with the file, or the file went to another course. Ask with words from the file. |

## Security notes

- Never commit keys or passwords. `uploads/` is in `.gitignore`.
- If a key appears in a screenshot, a log or a chat, delete it in the Groq console and create a new one.
- Retrieved material is treated as untrusted text in the prompt, so instructions hidden inside a document are not followed.



Repository: https://github.com/mudassir1710/ai_assistant_learnobots
