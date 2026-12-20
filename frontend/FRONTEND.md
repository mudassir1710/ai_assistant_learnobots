# LearnOBots Frontend Documentation

## Developer

Fatima Zahra Mustapha

## Project Overview

LearnOBots is an AI-powered learning assistant designed
to help students study course materials, ask questions,
and receive AI-generated answers with source references.

## Technologies Used

- React
- TypeScript
- Vite
- CSS
- REST API
- Vitest
- Git and GitHub

## Frontend Features

- Automatic backend health monitoring.
- Course selection, searching and filtering.
- Automatic course and material refreshing.
- User-friendly API error handling.
- API request timeout handling.
- Chat input validation and character counting.
- Copy answer functionality.
- Anonymous history and search in local storage, with confirmation before removing a local copy.
- Synthetic learner selection, browser-owned chat history and saved material progress.
- Administrator controls for adding, editing and deleting synthetic learners.
- Source reference display and deduplication for new grounded answers.
- Suggested study questions.
- Admin course management.
- Course material upload and validation.
- In-memory admin credential handling.
- Dashboard with saved material counts, progress bars and separate chat statistics.
- Rule-based study recommendations that open the matching material in Learn.
- Responsive mobile layouts.

## Frontend Architecture

- App.tsx: Main application and navigation.
- api.ts: Backend API communication.
- types.ts: TypeScript data interfaces.
- `storage.ts` keeps only anonymous conversations in local storage.
- `LearnerPicker.tsx` and `LearnerAdmin.tsx` handle synthetic profiles.
- `lib/history.ts` merges the selected learner's authorized sessions and restores messages on demand.
- index.css: Application styling.
- ChatView.tsx: Learner chat interface.
- AdminView.tsx: Admin management interface.
- `DashboardView.tsx` loads one dashboard per selected learner and visit. Anonymous mode reads the public catalog and local conversations only.
- Sidebar.tsx: Course and conversation navigation.
- Composer.tsx: Question input interface.
- Message.tsx: Chat message rendering.
- SourcesPanel.tsx: Course source references.
- EmptyState.tsx: Welcome screen and study suggestions.
- format.ts: Utility and formatting functions.

## Running the Frontend

For a new, approved installation from the lockfile, use Windows PowerShell in the frontend directory.

    npm.cmd ci --no-audit --no-fund

Start the development server:

    npm.cmd run dev

Open:

    http://localhost:5173

The backend is expected to run at:

    http://localhost:8080

Set `VITE_API_URL` before startup to use a different backend. The [isolated demo](../LearnOBot_Demo_Runbook.md#start-the-isolated-server) uses `http://localhost:18080`.

## Automated Testing

The frontend uses Vitest for unit testing.

Run the tests:

    npm.cmd test
    npm.cmd run lint

Test coverage includes:

- Error message formatting.
- Identifier generation.
- File size formatting.
- Date formatting.
- Source reference formatting.
- Conversation storage and retrieval.
- Invalid storage data handling.
- Conversation storage limits.
- Admin credential handling, learner CRUD and scoped progress requests.
- Learner switching, delayed history results and isolation from the anonymous cache.

Dashboard tests also cover saved progress, recommendation rendering, empty and completed catalogs, wrong learner responses and safe API errors. The [final verification](../LearnOBot_Demo_Runbook.md#final-verification-results) recorded 61 frontend passes, 0 ESLint errors or warnings and a successful production build. Mudassir followed the **Lumen-Module.txt** recommendation, confirmed progress increased from 50% to 100% and verified persistence after refresh.

## Production Build

Run:

    npm.cmd run build

The production build generates optimized frontend
files in the dist directory.

## Security and Validation

- Admin credentials are kept in memory.
- API requests have timeout handling.
- Material uploads accept PDF and TXT files.
- Empty files are rejected.
- Maximum upload size is 10 MB.
- A saved material with `indexingFailed=true` stays visible. Admin and Learn show that it is not searchable. A database failure still rolls back the upload.
- Chat input is limited to 2000 characters.
- Backend error responses are displayed to users.

Backend authorization and validation remain necessary.

## Current Limitations

- Anonymous statistics use browser storage. Linked message counts include chats opened during the current visit.
- Recommendations use the course with the fewest completed materials among courses with unfinished work. A lower course ID breaks ties. The first three incomplete material IDs are shown in ascending order.
- Selection is for synthetic learners only. Anyone can view or change demo progress. The browser cookie is required for linked chats and is shared across users of the same browser profile.
- Reloading starts anonymously. Reselect the learner to request linked history. Initial history requests returned HTTP 403 in the live demonstration. Existing chats loaded after refresh. The cause remains unconfirmed.
- Reopened answers retain their text and grounding labels. The history API omits original citation references, so the frontend cannot restore the source chips.
- AI responses require a configured backend AI service.
- Run `node tests/dashboard.browser.mjs` after building to check navigation and learner switching in Chrome with simulated API responses. This check does not connect to MySQL.
- The [last npm audit](../LearnOBot_Final_Acceptance_Report.md#dependencies-and-privacy) reported nine moderate development dependency findings and zero production-only findings. The nine findings remain open. Mudassir accepted this risk for the synthetic-data prototype.

## Version Control

Frontend improvements were developed on:

    fatima/frontend

The integrated version is on the local `integration/five-hour-sprint` branch. Publication and merging require separate approval.

## Conclusion

The frontend provides an interactive interface for
students and administrators, with course navigation,
AI chat, source references, learning activity,
responsive layouts, and automated unit tests.
