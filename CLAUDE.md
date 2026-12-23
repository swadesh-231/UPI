# CLAUDE.md

Backend that settles offline, phone-to-phone payments exactly once. Read `README.md` for the design.

- Run: `docker compose up --build`. Test: `./gradlew test` (integration tests need Docker).
- `packet` and `mesh` are plain Java. Keep Spring out of them.
- `SettlementService` must lock accounts before it looks for an earlier payment. Do not reorder these steps.
- Never read an `Account` entity before the lock in the same transaction; Hibernate would keep the old balance.
- Reject amounts with more than 2 decimals. Never round money.
- Change the schema only with a new Flyway migration; `ddl-auto` stays `validate`.
- Never log PINs or packet payloads.
- Constructor injection with `@RequiredArgsConstructor`, records for DTOs.
- Lombok only for constructors, getters and loggers. Never `@Data` or `@Setter` on entities: balances change only through `debit` and `credit`.
- Keep Lombok out of `packet` and `mesh`.
