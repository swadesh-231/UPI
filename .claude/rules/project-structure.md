# Project structure

The base package is `com.upi`. `src/test/java` mirrors the folder structure of `src/main/java`.

## Where main code goes

- `packet`, `mesh`: plain Java, no Spring imports.
- `controller`: HTTP only. No business rules and no repositories.
- `service`: business rules and transactions.
- `repository`: Spring Data interfaces.
- `entity`: JPA entities. Their enums go in `entity/enums`.
- `dto`: request and response records.
- `exception`: `ApiException` and the problem responses.
- `config`: Spring configuration and `UpiProperties`.
- `src/main/resources/db/migration`: Flyway migrations, `V<next number>__<name>.sql`.
- `src/main/resources/static`: the demo page, plain HTML, CSS and JavaScript.

## Where tests go

- A unit test goes in the same package as the class it tests: `com/upi/entity/Account.java` is tested by `com/upi/entity/AccountTest.java`.
- Tests that start the application or a database stay in `com/upi`, because they cover several packages: `OfflinePaymentIntegrationTest`, `LedgerTest`, `PinCheckTest`, `SimulatorTest`, `MigrationTest`.
- Every such test uses `@Testcontainers(disabledWithoutDocker = true)`.
- Test helpers go in the package they support, like `com/upi/packet/RawPackets.java`.
- When a main class moves or is renamed, move or rename its test in the same change.
- `.github/workflows/ci.yml` names `com.upi.OfflinePaymentIntegrationTest`. Update it if that class moves.
