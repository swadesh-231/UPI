# Project structure

`src/test/java` mirrors the folder structure of `src/main/java`.

- The base package is `com.upi`.
- A test goes in the same package as the class it tests: `src/main/java/com/upi/entity/Account.java` is tested by `src/test/java/com/upi/entity/AccountTest.java`.
- When a main class moves or is renamed, move or rename its test in the same change.
- Test support classes go in the folder of what they stand in for or support.
- Acceptance tests go through HTTP, so they go in `com/upi/controller`. Only shared acceptance test base classes and the application-level classes stay in `com/upi`.
