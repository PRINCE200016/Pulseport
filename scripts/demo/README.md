# Showcase demo data (local only)

`seed-showcase.sql` fills a **local** database with one fictional gym, **FitZone Gym** (`FITZ01`), and 90 days of
history, for the sales showcase website, screenshots and demos. Every name, phone number (`90000xxxxx`) and email
(`@example.com`, `@fitzone.example`, `@showcase.example`) is made up.

> **Never run this on Neon or any live database.** The script refuses to run unless the database is named
> `pulseport_showcase` **and** the same session first ran `SET pulseport.demo_seed = 'yes'`. It also refuses a
> database that already has gyms or non-admin users, or `FITZ01`. That last check alone would pass on an empty
> live database, so the first two are the real guard: never rename a live database, and never set that key there.

## What it creates

- **Platform:** a "Showcase Pro" subscription plan with every feature and Pulsy AI, and a platform admin.
- **Gym:** FitZone Gym, Asia/Kolkata, with an active yearly subscription and two branches:
  - Vijay Nagar (`FITZ01-B01`)
  - Palasia (`FITZ01-B02`)
- **People:**
  - the owner
  - two branch admins, with staff IDs `FITZ01-B01-M1` and `FITZ01-B02-M1`
  - two trainers
  - six staff with 60 days of staff attendance
- **Members:** 40, with Indian names. The member list shows 37; the other 3 are waiting for approval.
  - 31 active, of which 3 expire in 2 to 5 days and 2 are frozen right now
  - 4 expired
  - 2 inactive
  - 3 waiting for approval
  - 4 joined in the last 3 weeks
- **Memberships:** four membership plans and a renewal history back to each member's join date. Receipts run R00001 onwards, with mixed payment modes.
- **Personal training:** two PT packages, six members with PT and their sessions.
- **Referrals:** the demo member referred two friends, one rewarded and one pending.
- **90 days of activity:**
  - visits (punch-ins), with some members, the demo member included, inside the gym right now
  - daily logs (steps, sleep, water, mood)
  - weekly weights
  - workout sessions with body parts, catalogue exercises, sets, reps, weight and effort
- **Plans and progress:**
  - the "Push Pull Legs" workout plan and the "Lean veg diet" plan, assigned to 13 members, with plan ticks
  - badges and streaks; XP and levels follow from the data
  - the demo member's body balance shows legs and core missed
- **Classes:** five classes with past attendance and this week's bookings. The Zumba class is full, with a waitlist.
- **Gym information:** three announcements, eight enquiries (three on a trial pass with trial visits) and notes.
- **Money:** expenses by category for three months, so the money dashboard shows profit.
- **Notifications:** for the owner, the branch admins and the demo member.
- **Pulsy:**
  - a short chat history for the demo member
  - for the demo member, two weekly reports and one monthly report, with rules text (the numbers are computed from the data)
- **Owner report:** last month's owner report is marked as sent (`gyms.monthly_report_sent_for`).

All dates are relative to the day you run it (Asia/Kolkata). The random numbers are seeded, so a fresh database gets
the same data every time.

## Logins

Every account uses the password **`Showcase@2026`**.

| Role | Sign in with |
|---|---|
| Platform admin | `admin@showcase.example` |
| Gym owner | `owner@fitzone.example` |
| Branch admin, Vijay Nagar | `FITZ01-B01-M1` (staff ID) or `vijaynagar@fitzone.example` |
| Branch admin, Palasia | `FITZ01-B02-M1` (staff ID) or `palasia@fitzone.example` |
| Demo member (Ananya Sharma, the richest data) | `member@fitzone.example` or phone `9000000101` |

Other members sign in with their email, such as `rohan.verma@example.com`, and the same password.

## Run it

Use the `pulseport-db` Docker container (Postgres on `localhost:5432`).

1. **Create an empty database.**

   ```sh
   docker exec pulseport-db psql -U postgres -c "DROP DATABASE IF EXISTS pulseport_showcase" -c "CREATE DATABASE pulseport_showcase"
   ```

2. **Migrate it to the current schema (V39 or later).** Start the backend once against it, so that Flyway runs:

   ```sh
   export DATABASE_URL=jdbc:postgresql://localhost:5432/pulseport_showcase DATABASE_USERNAME=postgres DATABASE_PASSWORD=postgres
   # plus the usual local env (JWT_SECRET, OTP_SECRET, CRON_SECRET, PLATFORM_ADMIN_EMAIL, ...; see backend/.env.example)
   cd backend && ./mvnw -q -DskipTests package && java -Duser.timezone=UTC -jar target/pulseport-backend-0.0.1-SNAPSHOT.jar --server.port=8091
   ```

   Keep `-Duser.timezone=UTC`, as on Render (its JRE image runs in UTC). Hibernate stores times in UTC, so a JVM
   in India time shows class times 5:30 hours late (Morning Yoga at 12:30 instead of 07:00).

   Wait for `Started PulsePortApplication`. You can keep it running for the screenshots.

3. **Load the data.** Run this from the repository root:

   ```sh
   docker exec -i pulseport-db psql -U postgres -d pulseport_showcase -v ON_ERROR_STOP=1 \
     -c "SET pulseport.demo_seed = 'yes'" -f - < scripts/demo/seed-showcase.sql
   ```

   `-c` and `-f -` run in one session, in order, so the second key is set when the script starts. It ends with
   `Showcase data loaded: 40 members, ... visits, ... workouts.`

   **Screenshots at a chosen time of day:** the data is built around "now". To build it around another moment (for
   example a believable morning while you seed at night), add `-c "SET pulseport.demo_now = '2026-11-13 10:30+05:30'"`
   before `-f -`. Today's visits then start in the morning, and the members inside started 30 to 105 minutes before
   that time. Nothing of today lands after it. Use today's real date: the backend has no fixed clock and uses its real
   date for "today". It counts a visit as inside for 180 minutes after its check-in by its real clock, so capture before
   the open visits are 3 hours old in real time.

To load it again (for example on another day, so that "today" moves), stop the backend and repeat steps 1 to 3. The
script will not load twice into the same database. Restart the backend after reloading: a backend that kept running
has cached the old accounts, and for example signs the branch admin out with "Your branch has changed".

## Notes

- **No real AI:** the reports use the rules text (`source RULES`), and the Pulsy chat is stored history; no AI was called.
- **Daily job:** don't run it on this database (`POST /internal/jobs/daily`) if you want the data to stay as seeded. It
  would, for example, expire memberships, close open visits and make new reports.
- **Images:** the gym has no logo or photos; images are never stored in the database.
