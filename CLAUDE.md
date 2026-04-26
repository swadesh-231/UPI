# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & run

Spring Boot 4.0.6 on Java 21, built with the Gradle wrapper.

- Run app: `./gradlew bootRun` → dashboard at `http://localhost:8080/`
- Build: `./gradlew build`
- Test: `./gradlew test`
- Single test: `./gradlew test --tests com.upi.UpiApplicationTests`
- Clean: `./gradlew clean`
- H2 console: `http://localhost:8080/h2-console` (JDBC URL `jdbc:h2:mem:upidb`, user `sa`, no password)

App config lives in `src/main/resources/application.yaml`. Tunables under `upi.mesh.*` are bound to `com.upi.config.MeshProperties` and registered via `@EnableConfigurationProperties` in `AppConfig` — do **not** also annotate `MeshProperties` with `@Component` (that registers it twice and crashes startup with `NoUniqueBeanDefinitionException`).

## Stack

- `spring-boot-starter-webmvc` (Spring Boot 4 split: there is no plain `-web` starter — use `-webmvc`)
- `spring-boot-starter-data-jpa` + `com.h2database:h2` (in-memory, `MODE=MySQL`)
- `spring-boot-starter-thymeleaf` (template lookup → `templates/index.html`)
- `spring-boot-starter-validation`
- `jackson-databind` (must be declared explicitly — `-webmvc` doesn't pull it in transitively in 4.0.6)
- Lombok everywhere: `@Getter/@Setter`, `@Builder`, `@RequiredArgsConstructor` for constructor DI, `@Slf4j` for loggers.

## Architecture

Simulates a UPI-style payment system over an offline Bluetooth mesh: a sender's phone with no internet hands an encrypted payment packet to nearby phones, which carry it until one ("a bridge node") reaches the internet and uploads it. Everything except BLE is simulated in-process.

End-to-end flow:

1. **Sender** — `PacketFactory.create` builds a `PaymentInstruction` (sender VPA, receiver VPA, amount, SHA-256(PIN), nonce, signedAt) and encrypts it with `HybridCryptoService.encrypt` using the server's public key. Wraps the ciphertext in a `MeshPacket` (packetId + TTL + createdAt).
2. **Inject** — `MeshSimulatorService.inject` hands the packet to a starting `VirtualDevice`.
3. **Gossip** — `POST /api/mesh/gossip` propagates packets device-to-device, decrementing TTL each hop. `gossipOnce` snapshots holdings before transferring so a packet doesn't traverse N devices in one round.
4. **Bridge flush** — `POST /api/mesh/flush` collects every packet held by a device with internet and POSTs them in **parallel** through `BridgeIngestionService.ingest` — this is the explicit duplicate-storm test path.
5. **Ingestion pipeline** (`BridgeIngestionService`, acts as a Facade over crypto + idempotency + settlement):
   1. SHA-256 the ciphertext (idempotency key — not `packetId`, because intermediates could rewrite that).
   2. `IdempotencyService.claim(hash)` — atomic `putIfAbsent` on a `ConcurrentHashMap`. First wins, others get `DUPLICATE_DROPPED`.
   3. Decrypt with the server's private key (RSA-OAEP unwraps the per-packet AES-256-GCM key). GCM auth-tag failure → `INVALID/decryption_failed`.
   4. Freshness check: signedAt vs now, configurable via `upi.mesh.packet-max-age-seconds`, with 300s future-skew tolerance.
   5. `SettlementService.settle` — single `@Transactional` debit+credit, `@Version` on `Account` for optimistic-lock defense-in-depth.

Key design choices encoded in the code:

- **Ciphertext-hash idempotency** beats packetId-based idempotency because relays can rewrite metadata but cannot forge a different valid ciphertext for the same payload (`HybridCryptoService.hashCiphertext`).
- **Hybrid encryption wire format** (base64): `[256B RSA-OAEP-encrypted AES key][12B GCM IV][AES-GCM ciphertext+16B tag]`. RSA-2048 alone can't carry the JSON payload.
- **Server keypair regenerates every boot** (`ServerKeyHolder.@PostConstruct`) — fine for the demo, would be HSM/KMS-managed in prod.
- **`@EnableScheduling`** on `AppConfig`; `IdempotencyService.evictExpired` runs every 60s.
- **Default mesh** seeded by `MeshSimulatorService` constructor: `phone-alice`, three strangers, one `phone-bridge` (the only device with internet). Reset via `POST /api/mesh/reset`.
- **Account seeding** is in `AccountSeeder` (an `ApplicationRunner`), idempotent on row count.

## Code layout

Packaging is **feature-based, not type-based**. Each domain owns its entities, repos, and services together.

```
com.upi
├── config/   AppConfig (@EnableScheduling, @EnableConfigurationProperties)
│             MeshProperties (upi.mesh.* binding)
├── crypto/   ServerKeyHolder (RSA keypair),  HybridCryptoService (RSA-OAEP + AES-GCM)
├── ledger/   Account, Transaction (entities + JPA repos)
│             SettlementService (@Transactional debit/credit)
│             AccountSeeder     (ApplicationRunner)
├── mesh/     MeshPacket, VirtualDevice, MeshSimulatorService
│             GossipResult, BridgeUpload (record DTOs)
├── payment/  PaymentInstruction (decrypted payload), PacketFactory (Factory)
├── ingest/   BridgeIngestionService (Facade), IdempotencyService, IngestResult
└── web/      ApiController, DashboardController
    └── dto/  DemoSendRequest, DemoSendResponse, MeshStateResponse, ...
```

**Cross-package dependency direction:**
`web → {ingest, ledger, mesh, payment, crypto, config}` ;
`ingest → {ledger, payment, mesh, crypto, config}` ;
`payment → {crypto, mesh}` ;
`ledger → {payment}` (only `SettlementService` consumes `PaymentInstruction`) ;
`mesh, crypto, config` have no inbound deps from other features.

Frontend assets:
- `src/main/resources/templates/index.html` — Thymeleaf template, structure only
- `src/main/resources/static/css/dashboard.css`
- `src/main/resources/static/js/dashboard.js` — wraps a thin API client + DOM renderers behind an IIFE; binds button handlers in `DOMContentLoaded`

## REST surface (under `/api`)

- `GET  /server-key` — public key + algorithm metadata
- `POST /demo/send` — server-side helper that builds + encrypts a packet and injects it into the mesh (validated `DemoSendRequest`)
- `GET  /mesh/state` — devices + idempotency cache size
- `POST /mesh/gossip` — one round of pairwise gossip
- `POST /mesh/flush` — parallel upload from every bridge node (exercises duplicate handling)
- `POST /mesh/reset` — clear mesh + idempotency cache
- `POST /bridge/ingest` — production endpoint a real Android bridge would POST to (headers: `X-Bridge-Node-Id`, `X-Hop-Count`)
- `GET  /accounts`, `GET  /transactions`

## Conventions

- Constructor injection only — no field `@Autowired`. Use Lombok `@RequiredArgsConstructor` on `final` collaborators.
- Entities/DTOs use `@Builder` for clarity at construction sites (`Transaction.builder().packetHash(...)...build()`).
- Response shapes for new endpoints prefer `record`s under `com.upi.dto` rather than ad-hoc `Map.of(...)`.
- Logging via `@Slf4j` (Lombok). Truncate hashes/IDs to ~8–12 chars in log lines.
- Validation annotations belong on DTOs; controllers should pair `@Valid` with `@RequestBody`.
