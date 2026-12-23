# No comments

Don't add comments when writing code or building the project.

- This covers every file: Java, tests, Gradle, YAML, SQL, JavaScript, CSS, HTML, the Dockerfile and shell scripts.
- It includes line comments, block comments, Javadoc, TODOs and commented-out code.
- Make names and structure explain the code instead. If a design decision needs explaining, put it in `README.md`.
- A shebang line is not a comment; keep it.
- Keep the comments in `V1__accounts_and_payments.sql`. Removing them changes the Flyway checksum, and existing databases would not start.
- Don't remove comments that are already there unless asked.
