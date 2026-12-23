# Git workflow

Work directly on `master`; don't ask about branches and don't create them.

## Commit after every change

- After each finished change, commit it right away without asking. One commit per change.
- Use the `commit-commands:commit` skill. If it is not installed, use `git add <files>` and `git commit -m`, and say so.
- `./gradlew build` must pass first. Docker must be running: the integration tests start their own disposable PostgreSQL, and without Docker they are skipped, which does not count as passing. If the build fails, fix it or report it; don't commit.
- A test that fails only sometimes is still a failure. Find the cause; don't just run it again.
- Stage files by name, never `git add -A`. Leave out unrelated changes and mention them.

## Commit messages

- One line, no body: `feat|fix|docs|chore|refactor|style: <specific change>`. Lowercase, imperative, under 72 chars, no period.

## Push

- Push only when the user asks, each time. The only remote branch is `master` on `swadesh-231/UPI`.
- After a push, check that the CI run passed.

## Never

- Claude attribution of any kind in commits.
- `--author`, or changing `git config user.*`.
- Force-push or rewriting pushed history.
