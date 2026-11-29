# PathFinder — Java Swing + MySQL (Stage 16 Package)

PathFinder is a desktop career and skill recommendation application built with Java Swing, MySQL 8 and JDBC. This package consolidates the Stage 15 source-level development work and adds final handoff documentation.

## Requirements
- JDK 17 or later
- Maven 3.8+ (for dependency resolution and packaging)
- MySQL Server 8.0+
- MySQL command-line client for manual database operations; `mysql` and `mysqldump` are required by the in-app backup/restore feature
- Gmail account with 2-Step Verification and a Google App Password if email OTP is to be used

## Fresh installation
1. Back up any existing database named `pathfinder`.
2. Open MySQL Workbench or the MySQL CLI and execute `database/pathfinder.sql`. **This is a fresh-install script: it drops and recreates PathFinder tables. Do not run it against a database containing data you need.**
3. Copy `config/app.properties.example` to `config/app.properties`.
4. Edit `config/app.properties` and set the database URL, username and password.
5. For OTP email, set `smtp.username`, `smtp.from`, and `smtp.app_password` using a Google App Password—not the normal Gmail password.
6. Open the `PathFinder_Rebuild` directory as a Maven project.
7. Run `mvn clean package` in that directory, then launch `com.pathfinder.Main` from the IDE or use the generated Maven classpath to run it.
8. On first launch, create the initial Admin account. Register Student accounts from the login screen.

## Existing database migration
- Stage 14/15 database: Stage 15/16 introduces no additional schema migration.
- Stage 13 database: take a full backup, then execute `database/migrations/stage14.sql` exactly once.
- Fresh database: execute only `database/pathfinder.sql`. Do not run the Stage 14 migration after the fresh-install script.

## Configuration
The application reads `config/app.properties` relative to the working directory. A template is provided at `config/app.properties.example`. The real properties file is intentionally excluded by `.gitignore`; never commit credentials.

## Main functionality included
- First-run Admin setup, Student registration/login, role-based access, BCrypt password hashing
- Student profile, profile picture, skills, interests and proficiency levels
- MCQ/rating assessment with question navigation, 20-question minimum bank requirement, history and answer review
- Manual career recommendations with weighted components, career explorer, shortlist, comparison and skill-gap details
- Career roadmaps, phase/task progress and learning resources with skill mapping
- Admin catalogue/question management, analytics, charting, PDF/Excel export and notification type controls
- Activity logs and manual SQL backup/restore

## Important limitations and release status
This is a source-level development handoff, **not a verified final release**. The 97-row compliance matrix is in `REQUIREMENTS_COMPLIANCE_MATRIX.md`. Items that depend on runtime environments remain unverified, including actual Maven dependency resolution, MySQL 8 import/JDBC behavior, SMTP delivery, Swing end-to-end workflows, and real backup/restore. The checklist in `MANUAL_TEST_CHECKLIST.md` has not been executed.

The education/goal recommendation component uses structured fields plus deterministic Admin-curated keyword matching; it is not a machine-learning model or a psychometrically validated career assessment.

## Project documentation
- `FINAL_HANDOFF_GUIDE.md` — setup, migration, configuration and handoff notes
- `REQUIREMENTS_COMPLIANCE_MATRIX.md` — 97-item source-level status
- `MANUAL_TEST_CHECKLIST.md` — testing plan (not executed)
- `IMPLEMENTATION_NOTES_STAGE15.md` — latest development changes
- `database/ERD.md` — database relationship documentation

## Security notes
- Change default/weak MySQL credentials before use.
- Keep `config/app.properties` private.
- Restrict access to local backup files; restore executes SQL from the selected file and can overwrite data.
- Use only trusted SQL backup files.
- Profile images are stored locally under `uploads/profile/`.
