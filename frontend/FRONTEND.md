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
- Source reference display and deduplication.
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

Install dependencies:

    npm install

Start the development server:

    npm run dev

Open:

    http://localhost:5173

The backend is expected to run at:

    http://localhost:8080

The backend URL can also be configured using VITE_API_URL.

## Automated Testing

The frontend uses Vitest for unit testing.

Run the tests:

    npm test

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

The Phase 4 run passed 48 tests in four files with zero failures.

## Production Build

Run:

    npm run build

The production build generates optimized frontend
files in the dist directory.

## Security and Validation

- Admin credentials are kept in memory.
- API requests have timeout handling.
- Material uploads accept PDF and TXT files.
- Empty files are rejected.
- Maximum upload size is 10 MB.
- Chat input is limited to 2000 characters.
- Backend error responses are displayed to users.

Backend authorization and validation remain necessary.

## Current Limitations

- Anonymous statistics use browser storage. Linked message counts include chats opened during the current visit.
- Recommendations use the course with the fewest completed materials among courses with unfinished work. A lower course ID breaks ties. The first three incomplete material IDs are shown in ascending order.
- Selection is for synthetic learners only. Anyone can view or change demo progress. The browser cookie is required for linked chats and is shared across users of the same browser profile.
- Reloading starts anonymously. Select the demo learner again to fetch linked session summaries. Saved messages include their original grounding flag. Historical citation details are absent from the current message API.
- AI responses require a configured backend AI service.
- Run `node tests/dashboard.browser.mjs` after building to check navigation and learner switching in Chrome with simulated API responses. This check does not connect to MySQL.
- Dependency security audit findings require review.

## Version Control

Frontend improvements were developed on:

    fatima/frontend

Changes are tracked through Git commits and pushed
to the shared GitHub repository.

Integration into the main branch requires team review.

## Conclusion

The frontend provides an interactive interface for
students and administrators, with course navigation,
AI chat, source references, learning activity,
responsive layouts, and automated unit tests.
