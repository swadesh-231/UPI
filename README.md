# UPI Offline

A Spring Boot demo of a **UPI-style payment system that works without internet**, by relaying encrypted payment packets over a simulated Bluetooth mesh until a device with connectivity ("a bridge node") forwards them to the backend.

The transport is simulated in-process — no real BLE — so the entire flow (encrypt → gossip → bridge upload → idempotent ingest → ledger settle) can be exercised through REST endpoints and a small dashboard.

---

## What it demonstrates

- **Offline-tolerant payments.** The sender's phone has no internet. The packet hops phone-to-phone until one of them reaches 4G.
- **End-to-end hybrid encryption** (RSA-OAEP + AES-256-GCM). Intermediate phones cannot read or modify the payload.
- **Ciphertext-hash idempotency.** Multiple bridges can deliver the same packet simultaneously; only one settles. This is the duplicate-storm problem you get when one packet exists on N devices and they all upload at the same instant.
- **Replay protection** via a `signedAt` freshness window plus a per-payment nonce.
- **Atomic ledger update** (`@Transactional` debit + credit) with `@Version` optimistic locking as defense-in-depth.

---

## Quick start

Requirements: **JDK 21**. Everything else (Gradle, dependencies) is downloaded by the wrapper.

```bash
./gradlew bootRun
```

Open <http://localhost:8080/> for the live demo dashboard.

| URL | Purpose |
| --- | --- |
| <http://localhost:8080/> | Dashboard (mesh state, balances, ledger, activity log) |
| <http://localhost:8080/h2-console> | H2 SQL console — JDBC `jdbc:h2:mem:upidb`, user `sa`, no password |
| <http://localhost:8080/api/server-key> | Public key + algorithm metadata |

### Common Gradle tasks

```bash
./gradlew build                                 # compile + test + assemble
./gradlew test                                  # run tests
./gradlew test --tests com.upi.UpiApplicationTests  # single test
./gradlew clean
```

---

## Walking through the demo

The dashboard (or `curl`) drives a four-step flow:

1. **Compose payment** — `POST /api/demo/send` simulates the sender phone: builds a `PaymentInstruction`, encrypts it with the server's public key, wraps it in a `MeshPacket`, and injects it at `phone-alice`.
2. **Gossip** — `POST /api/mesh/gossip` runs one round of pairwise gossip. Every device shares everything it has with every other device, decrementing TTL each hop. After ~2 rounds the packet is on every device, including the bridge.
3. **Bridges go online** — `POST /api/mesh/flush` collects every packet held by a device with internet and POSTs them in **parallel** to the ingestion pipeline. This is the explicit duplicate-storm test path.
4. **Reset** — `POST /api/mesh/reset` clears the mesh + idempotency cache so you can run again.

End-to-end via curl:

```bash
curl -s -X POST http://localhost:8080/api/demo/send \
    -H 'Content-Type: application/json' \
    -d '{"senderVpa":"alice@demo","receiverVpa":"bob@demo","amount":250,"pin":"1234"}'

curl -s -X POST http://localhost:8080/api/mesh/gossip
curl -s -X POST http://localhost:8080/api/mesh/gossip
curl -s -X POST http://localhost:8080/api/mesh/flush
curl -s    http://localhost:8080/api/accounts
```

Expected: ₹250 moves alice→bob, and the `version` columns on both accounts increment.

---

## Architecture

```
                         ┌──────────────┐
                         │  Sender      │  PacketFactory.create
                         │  phone       │  → encrypt(PaymentInstruction)
                         └──────┬───────┘  → MeshPacket(packetId, ttl, ciphertext)
                                │ inject
                                ▼
                ┌────────────────────────────────────┐
                │       MeshSimulatorService         │  gossipOnce(): copy
                │  ┌────────┐ ┌─────────┐ ┌────────┐ │  packets between every
                │  │ alice  │ │stranger1│ │ bridge │ │  pair, TTL--
                │  └────────┘ └─────────┘ └───┬────┘ │
                └───────────────────────────-─┼──────┘
                                              │ flush (parallel)
                                              ▼
                ┌──────────────────────────────────────┐
                │      BridgeIngestionService          │  ① hashCiphertext
                │  (Facade over crypto + idempotency   │  ② idempotency.claim
                │       + settlement)                  │  ③ decrypt
                │                                      │  ④ freshness check
                │                                      │  ⑤ settle
                └─────────────────┬────────────────────┘
                                  ▼
                ┌──────────────────────────────────────┐
                │        SettlementService             │  @Transactional
                │  debit sender, credit receiver,      │  + @Version on Account
                │  write Transaction row               │
                └──────────────────────────────────────┘
```

### Why the design choices matter

- **Ciphertext-hash idempotency, not packetId** — Intermediate phones can rewrite outer fields like `packetId` or `createdAt`. They cannot forge a different valid ciphertext for the same payload. So the SHA-256 of the ciphertext is the canonical identity of "this exact payment", and it's what the idempotency cache keys on.

- **Hybrid encryption, not pure RSA** — RSA-2048 can only encrypt ~245 bytes, while a real payment payload can easily exceed that. So we generate a fresh AES-256-GCM key per packet, encrypt the JSON with that, and RSA-OAEP-wrap just the AES key. AES-GCM is authenticated, so any tampering inside the encrypted blob fails decryption. Wire format (base64):

    ```
    [ 256 B RSA-OAEP-encrypted AES key ][ 12 B GCM IV ][ AES-GCM ciphertext + 16 B tag ]
    ```

- **Atomic claim** — `IdempotencyService.claim` is `ConcurrentHashMap.putIfAbsent`, the JVM-local equivalent of Redis `SETNX`. If 100 threads call `claim(hash)` at the same instant, exactly one returns `true`. Production would swap this for Redis with TTL.

- **Optimistic locking on `Account`** — `@Version` is defense-in-depth. The idempotency layer should always catch duplicates first, but if two threads ever do reach `SettlementService.settle` concurrently for the same account, the second commit fails with `OptimisticLockException` rather than corrupting the balance.

- **Configuration via `MeshProperties`** — All `upi.mesh.*` tunables (idempotency TTL, packet max age, default TTL/start device) are bound to a single `@ConfigurationProperties` class registered through `@EnableConfigurationProperties`. Do **not** also annotate it with `@Component` — that would register two beans and crash startup with `NoUniqueBeanDefinitionException`.

---

## REST surface

All endpoints are under `/api`.

| Method | Path | Purpose |
| --- | --- | --- |
| `GET`  | `/server-key`        | Public key + algorithm metadata |
| `POST` | `/demo/send`         | Build + encrypt a packet and inject it into the mesh (validated `DemoSendRequest`) |
| `GET`  | `/mesh/state`        | Devices, internet status, packet counts, idempotency cache size |
| `POST` | `/mesh/gossip`       | Run one round of gossip |
| `POST` | `/mesh/flush`        | Parallel upload from every bridge node (exercises duplicate handling) |
| `POST` | `/mesh/reset`        | Clear mesh + idempotency cache |
| `POST` | `/bridge/ingest`     | Production endpoint a real Android bridge would POST to. Headers: `X-Bridge-Node-Id`, `X-Hop-Count` |
| `GET`  | `/accounts`          | All seeded accounts |
| `GET`  | `/transactions`      | Last 20 transactions, newest first |

`POST /demo/send` body:

```json
{
  "senderVpa":   "alice@demo",
  "receiverVpa": "bob@demo",
  "amount":      250.00,
  "pin":         "1234",
  "ttl":         5,                // optional, default upi.mesh.default-ttl
  "startDevice": "phone-alice"     // optional, default upi.mesh.default-start-device
}
```

---

## Code layout

Type-based Spring layered structure. **Service interfaces** sit in `com.upi.service`; **implementations** live one level down in `com.upi.service.impl`. Controllers depend only on interfaces, so the container can swap in mocks for tests or alternative implementations in production.

```
com.upi
├── config/         AppConfig          — @EnableScheduling, @EnableConfigurationProperties
│                   MeshProperties     — @ConfigurationProperties("upi.mesh")
│
├── controller/     ApiController         — REST surface (under /api)
│                   DashboardController   — Thymeleaf entry point
│
├── service/        Public service contracts (interfaces only):
│                     ServerKeyService          — RSA keypair access
│                     HybridCryptoService       — encrypt / decrypt / hashCiphertext
│                     PacketFactory             — build encrypted MeshPacket
│                     MeshSimulatorService      — gossip + bridge collection
│                     IdempotencyService        — atomic claim-once cache
│                     SettlementService         — @Transactional debit/credit
│                     BridgeIngestionService    — full inbound pipeline
│   └── impl/       @Service implementations + AccountSeeder:
│                     ServerKeyServiceImpl, HybridCryptoServiceImpl, PacketFactoryImpl,
│                     MeshSimulatorServiceImpl, IdempotencyServiceImpl,
│                     SettlementServiceImpl, BridgeIngestionServiceImpl,
│                     AccountSeeder (ApplicationRunner that seeds 4 demo accounts)
│
├── repository/     AccountRepository, TransactionRepository (Spring Data JPA)
│
├── entity/         Account, Transaction         — @Entity, @Builder, @Version
│                   MeshPacket                   — over-the-wire envelope
│                   PaymentInstruction           — decrypted payload
│                   VirtualDevice                — one simulated phone (plain class)
│
└── dto/            Request/response records:
                      DemoSendRequest / Response, MeshStateResponse, DeviceStateView,
                      FlushResponse / FlushUploadResult, ServerKeyResponse
                    Service-output records:
                      GossipResult, BridgeUpload, IngestResult
```

### Layered dependency flow

```
                ┌─────────────┐
                │ controller  │   wires to service interfaces only
                └──────┬──────┘
                       ▼
                ┌─────────────┐
                │   service   │   interfaces (the contract)
                └──────┬──────┘
                       ▲
                       │  Spring picks the @Service-annotated impl
                       │
                ┌──────┴──────┐
                │service.impl │   implementations — @RequiredArgsConstructor for DI
                └──────┬──────┘
                       ▼
        ┌────────────┬─┴─────────┬────────────┐
        ▼            ▼           ▼            ▼
  ┌──────────┐  ┌─────────┐  ┌────────┐  ┌────────┐
  │repository│  │ entity  │  │  dto   │  │ config │
  └──────────┘  └─────────┘  └────────┘  └────────┘
```

Frontend assets:

```
src/main/resources/
├── templates/index.html          Thymeleaf template (structure only)
├── static/css/dashboard.css      Styles
└── static/js/dashboard.js        IIFE-wrapped API client + DOM renderers
                                  (binds button handlers in DOMContentLoaded)
```

---

## Configuration

`src/main/resources/application.yaml` exposes:

```yaml
spring:
  datasource:
    url: jdbc:h2:mem:upidb;DB_CLOSE_DELAY=-1;MODE=MySQL
    username: sa
    password: ""
  jpa:
    hibernate:
      ddl-auto: update
  h2:
    console:
      enabled: true
      path: /h2-console
  thymeleaf:
    cache: false

upi:
  mesh:
    idempotency-ttl-seconds: 86400   # idempotency cache entry lifetime
    packet-max-age-seconds:  86400   # reject packets signed earlier than this
    default-ttl: 5                   # hops if /demo/send doesn't specify
    default-start-device: phone-alice
```

These are bound to `com.upi.config.MeshProperties` (type-safe). Override via `application-*.yaml`, env vars (`UPI_MESH_PACKET_MAX_AGE_SECONDS`), or `--upi.mesh.*=` CLI args.

---

## Conventions for contributors

- **Constructor injection only** — use Lombok `@RequiredArgsConstructor` on `final` fields. No field `@Autowired`.
- **Lombok everywhere** — `@Getter/@Setter` on entities/DTOs, `@Builder` at construction sites, `@Slf4j` for loggers.
- **Truncate hashes/IDs in logs** to ~8–12 chars. Never log full ciphertext or PIN hashes.
- **DTOs prefer `record`s** under `com.upi.dto` over ad-hoc `Map.of(...)`.
- **Validation** annotations live on DTOs; controllers pair `@Valid` with `@RequestBody`.
- **Don't** add `@Component` to `MeshProperties` — `@EnableConfigurationProperties(MeshProperties.class)` already registers the bean.

---

## Stack

- Java 21
- Spring Boot 4.0.6
    - `spring-boot-starter-webmvc` (Spring Boot 4 split — there is no plain `-web` starter)
    - `spring-boot-starter-data-jpa`
    - `spring-boot-starter-thymeleaf`
    - `spring-boot-starter-validation`
- H2 (in-memory, `MODE=MySQL`)
- Jackson Databind (must be declared explicitly — `-webmvc` doesn't pull it in transitively in 4.0.6)
- Lombok

---

## What's intentionally NOT production-grade

This is a demo — keep these in mind before lifting any of it:

- The server's RSA keypair is regenerated on every startup. Production needs an HSM or a KMS (AWS KMS, HashiCorp Vault) and key rotation.
- The idempotency cache is JVM-local. Across multiple instances you need Redis (`SETNX` + `EXPIRE`) — same semantics.
- The "ledger" is owned by this service. In a real UPI integration the bank's core owns the ledger; this service would just orchestrate the call.
- The PIN is hashed with bare SHA-256. Real UPI PIN handling is far more involved (per-bank salt, secure element on the phone, etc.).
- All gossip is one-shot and pairwise-complete every round, ignoring radio range, link drops, and battery — convenient for a demo, lossy in real life.
