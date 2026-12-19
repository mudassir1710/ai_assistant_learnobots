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
- Conversation history and search.
- Conversation deletion confirmation.
- Source reference display and deduplication.
- Suggested study questions.
- Admin course management.
- Course material upload and validation.
- In-memory admin credential handling.
- Learner activity dashboard.
- Rule-based study recommendations.
- Responsive mobile layouts.

## Frontend Architecture

- App.tsx: Main application and navigation.
- api.ts: Backend API communication.
- types.ts: TypeScript data interfaces.
- storage.ts: Local conversation storage.
- index.css: Application styling.
- ChatView.tsx: Learner chat interface.
- AdminView.tsx: Admin management interface.
- DashboardView.tsx: Learner activity dashboard.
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
- Admin credential handling.

Test results:

- Test files passed: 2
- Tests passed: 21
- Tests failed: 0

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

- Learner activity statistics use browser storage.
- Recommendations are rule-based.
- Server-side academic progress integration is pending.
- Student management requires backend support.
- AI responses require a configured backend AI service.
- Full browser and API integration testing is pending.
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
