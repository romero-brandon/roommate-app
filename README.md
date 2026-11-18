# roommate-app

Important: This is just a temporary readme so you two can get setup on your own computers, we will replace it later with the actual stuff that needs to go in a readme for a project like this. 


## Prereqs to download
- Java 21 (check it with java -version)
- Git
- Node.js 22 LTS (check with node -v)
- Docker Desktop (download online)

If you need help downloading let me know, I suggest using the terminal for downloading just like ask ai for help. I pasted a thing from ai to help with installing too below. For mac to download everything cleanly, i downloaded homebrew and used homebrew to download everything directly from the terminal (similar to what you would do in linux or windows, but mac doesnt have this natively). 

### Windows (Kyle)
Install with winget in PowerShell:
```powershell
winget install EclipseAdoptium.Temurin.21.JDK
winget install OpenJS.NodeJS.LTS
winget install Git.Git
winget install Docker.DockerDesktop
```
Docker Desktop may ask you to enable WSL 2 and restart, which is normal.

### Mac (Stephen)

**1. Install Homebrew** (skip if `brew -v` already works)
```bash
/bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"
```
When it finishes, it prints two "Next steps" commands (starting with `echo` and `eval`).
**Copy and run them**, or `brew` won't be found. Then close and reopen the terminal.

**2. Install everything**
```bash
brew install git node
brew install --cask temurin@21
brew install --cask docker-desktop
```
If the Docker one says "no cask found," download Docker Desktop from docker.com instead.

**3. Check it worked**
```bash
java -version    # should say 21
node -v          # v22 or higher
git --version
docker -v
```

**4. Open Docker Desktop once** from Applications, accept the prompts, and wait until it says it's running.
Then follow **Running locally** below.

I'm using VSCode, I suggest you do the same but if you want you can use IntelliJ, I know its better for the java portion of the project but it'll be harder to work with react and the front end, which is better on VSCode. Postgres runs on Docker no need to do any other download with that. 

When you have everything downloaded and situated do the following in order:

## Running locally
- Clone the repo.
- Make sure Docker Desktop is open. 
- Run everything from the `roommate-app` folder.
- First open a terminal:

**Terminal 1 (database + backend):**

Mac:
```bash
docker compose up -d
cd backend
./mvnw spring-boot:run
```

Windows (PowerShell):
```powershell
docker compose up -d
cd backend
.\mvnw.cmd spring-boot:run
```
The backend keeps running in this terminal. Leave it open.

Then, open a separate terminal:
**Terminal 2 (frontend):** open a new terminal in `roommate-app`, then:
```bash
cd frontend
npm install
npm run dev
```
Same commands for windows and mac.

Open http://localhost:5173. You should see **"Backend: ok. Users in DB: 0"**.

To stop: Ctrl+C in both terminals, then `docker compose down`.

## Backend tests and coverage

Tests are in `backend/src/test/java`. JaCoCo records which backend Java code the
tests execute and generates a coverage report. It does not write tests or prove
that their assertions are correct.

The current tests connect to the local PostgreSQL database. Start Docker Desktop
and run `docker compose up -d` from the repository root first. Use a local
development database because these tests insert and delete test data.

Windows (PowerShell), from the repository root:

```powershell
cd backend
.\mvnw.cmd clean verify
```

Mac/Linux, from the repository root:

```bash
cd backend
./mvnw clean verify
```

After a successful run, open `backend/target/site/jacoco/index.html` in a browser.
Click a package, then a class, then its source file to see coverage: green lines
were executed, red lines were missed, and yellow lines have partial coverage.
The report includes line and branch coverage; branches show whether alternative
paths through conditions were exercised. XML and CSV reports are in the same
folder for other tools to consume.

`test` runs the tests and collects coverage data; `verify` also generates the
report. No minimum coverage percentage is enforced. Generated files in `target/`
are already ignored by Git.

## Chore scheduling

Open a household and select **View chores**. Owners and administrators can
create chores and choose the recurrence and rotation order. For recurring
chores, the first due date is entered in the household's time zone. Keep the
backend running so it can generate later occurrences. A paused rotation can be
resumed from the chore list by selecting a new order, next member, and future
start time.

The backend queues assignment and reminder emails in PostgreSQL. To enable
delivery, start the backend with `APP_CHORES_EMAIL_ENDPOINT` set to the URL of
your email relay. The relay accepts a JSON POST with `to`, `subject`, and `text`
and returns a 2xx status when it accepts the message. It should deduplicate
retries using the `Idempotency-Key` request header. Set
`APP_CHORES_EMAIL_TOKEN` if the relay requires a bearer token.

## About file structure:
Looks a lot scarier than it actually is, a lot of these files don't get changed heavily. 

```
roommate-app/
├── backend/src/main/
│   ├── java/com/roommate/backend/   ← Java code (controllers, services)
│   └── resources/db/migration/      ← SQL files that build the database
├── frontend/src/                    ← React code
│   └── api.ts                       ← all calls to the backend go through here
└── docker-compose.yml               ← the database setup
```

## SUPER IMPORTANT about DB
So all the db stuff is in `db/migration/`

- Never want to edit a past SQL file in `db/migration/` once it's pushed. Add a new one instead.
- Want to name it `V<next number>__description.sql` (two underscores), and say in the group chat which number you're taking so we don't both make a V2.
- Each file only has the new changes, not the whole database.

For example, in V2 we would have the household table and in that file we want the SQL for the household table, and don't have to repeat what we already have in V1. If we want to change something we have in V1, just use alter table.
