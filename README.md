# Roommate Household Management App

A web app for roommates to share chores and talk to each other. Create a household, invite your roommates, set up one-time or repeating chores that rotate between people automatically, and post updates on a shared message board.

Built for CSDS 393.

## Features

- **Accounts:** register and log in with email and password (session-based auth via Spring Security)
- **Households:** create a household, invite roommates with single-use codes that expire in 7 days, and give people roles (Owner, Administrator, Member)
- **Chores:** create one-time or repeating chores (daily, weekly, every two weeks, monthly)
- **Rotations:** repeating chores pass between members in a set order, and new occurrences are generated in the background
- **Completion tracking:** mark chores done, undo within 24 hours, and see the full completion history
- **Time-zone aware:** all due dates use the household's time zone
- **Message board:** post updates, share away dates, and pin up to 3 important messages
- **Safe concurrent edits:** optimistic locking and idempotency keys stop double-submits and conflicting changes

## Tech stack

| Layer    | Tech |
|----------|------|
| Frontend | React 19, TypeScript, Vite, React Router |
| Backend  | Java 21, Spring Boot 4 (Web MVC, Security, Data JPA, Validation) |
| Database | PostgreSQL 17 (Docker), Flyway migrations |
| Testing  | JUnit, Spring MockMvc, JaCoCo coverage |

## Getting started

### Prerequisites
- Java 21 (`java -version`)
- Node.js 22 LTS (`node -v`)
- Docker Desktop
- Git

### Run locally

Start Docker Desktop, then from the repo root:

**Terminal 1: database + backend**
```bash
docker compose up -d
cd backend
./mvnw spring-boot:run          # Windows: .\mvnw.cmd spring-boot:run
```

**Terminal 2: frontend**
```bash
cd frontend
npm install
npm run dev
```

Open http://localhost:5173.

To stop, press Ctrl+C in both terminals, then run `docker compose down`.

## Running tests

Tests run against the local Postgres container, so start it first (`docker compose up -d`). The tests insert and delete data, so use a dev database only.

```bash
cd backend
./mvnw clean verify             # Windows: .\mvnw.cmd clean verify
```

The coverage report is written to `backend/target/site/jacoco/index.html`.

## Project structure

```
roommate-app/
├── backend/
│   ├── src/main/java/com/roommate/backend/
│   │   ├── account/        # registration, login, sessions
│   │   ├── household/      # households, invites, roles
│   │   │   ├── chore/      # chores, assignments, completion, history
│   │   │   ├── recurrence/ # repeat schedules and rotations
│   │   │   └── message/    # message board
│   │   ├── config/         # security config
│   │   └── common/         # API errors and responses
│   ├── src/main/resources/db/migration/   # Flyway SQL migrations
│   └── docs/               # SRS, design doc, test cases
├── frontend/src/
│   ├── pages/              # one component per screen
│   └── api.ts              # every backend call goes through here
└── docker-compose.yml      # local PostgreSQL
```

## Database migrations

Schema changes live in `backend/src/main/resources/db/migration/`.

- Never edit a migration after it's been pushed. Add a new one instead.
- Name new files `V<next number>__description.sql` (two underscores).
- Each file contains only the new changes. Use `ALTER TABLE` to change existing tables.

## Team

- Stephen Chu: Chore Creation, Chore Recurrence, UI
- Kyle McCann: Database, Household Creation, Message Board
- Brandon Romero: Login/Register Feature, Household Invitation, Household Join
