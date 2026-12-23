# Offline Payment Mesh

[![CI](https://github.com/swadesh-231/UPI/actions/workflows/ci.yml/badge.svg)](https://github.com/swadesh-231/UPI/actions/workflows/ci.yml)

A backend for UPI-style payments made **without internet**. The sender's phone signs and encrypts the payment, nearby
phones pass it on, and the first ones to get a connection upload it. Many copies can arrive at the same moment, and
**each payment still settles exactly once**.

Java 21 · Spring Boot 4 · PostgreSQL · Flyway · Spring Security · Testcontainers · Docker

> This is a simulation for learning. It moves no real money and is not connected to NPCI, UPI or any bank.

![Demo page: one payment, three uploads, one settled and two duplicates](docs/demo.png)

## Try it

You need Docker.

```bash
docker compose up --build
```

Open <http://localhost:8080> and sign in as `operator` / `demo-password`. Pay, pass the packet on three times, and let
the bridges upload it. The same with curl:

```bash
API=http://localhost:8080/api/v1; LOGIN=operator:demo-password

# 1. Alice pays Bob while offline. The payment is only on her phone.
curl -u $LOGIN $API/simulator/payments -H 'Content-Type: application/json' \
     -d '{"senderVpa":"alice@demo","receiverVpa":"bob@demo","amount":250,"pin":"1234"}'

# 2. Phones pass it on, one hop per round. After three rounds all three bridges have a copy.
for i in 1 2 3; do curl -u $LOGIN -X POST $API/simulator/rounds; done

# 3. All bridges come online at once: 3 uploads, 1 settled, 2 duplicates.
curl -u $LOGIN -X POST $API/simulator/uploads
curl -u $LOGIN $API/accounts
```

## How it works

```mermaid
flowchart LR
    A[Alice's phone<br/>signs, then encrypts] --> R[Relay phones<br/>cannot read or change it]
    R --> B1[Bridge 1] & B2[Bridge 2] & B3[Bridge 3]
    B1 & B2 & B3 -->|same payment, in parallel| P[Open packet<br/>check signature]
    P --> S[(Lock accounts,<br/>look for an earlier result,<br/>settle or reject)]
```

**A payment is identified by what the sender signed**, not by the bytes that arrive. Alice's phone picks a payment id and
signs it with everything else. The database allows one result per sender and payment id.

**The database decides who is first.** Settlement locks both account rows, then looks for an earlier result. The first
copy settles; every later copy gets the same answer marked as a duplicate. This also works after a restart and with
several server instances, which an in-memory cache would not.

**Slow work happens before the lock.** Decryption, the signature and the BCrypt check of the PIN run first. Under the
lock the server only compares: if the phone or the PIN was changed in the meantime, the earlier check does not count.

**A replaced phone can ask but not pay.** Each payment stores the key that authorised it. A late copy signed with that
key still gets its result, but a new payment needs the sender's current key, because the old phone may be stolen.
The signature itself is not stored: it covers the PIN, so a leaked database would allow guessing the PIN without BCrypt.

**Every balance can be explained.** An append-only ledger gets one debit and one credit per settled payment and one
opening entry per account, in the same transaction as the balance. The tests check that it adds up.

**Bridges are strangers.** Anyone may upload a packet, so uploading needs no login. The server trusts the signature
inside. A bridge learns only "settled" or "rejected", never the reason, the amount or the names.

| Attack or failure | What stops it | Test |
| --- | --- | --- |
| Many bridges upload the same packet | Row lock and unique constraint | 200 parallel HTTP uploads, 1 settlement |
| A relay re-encodes or the phone re-encrypts a packet | Payment id is inside the signed content | Every base64 form; 20 re-encryptions |
| A payment id is used again for another payment | Compared with the stored payment | 409, nothing settles |
| Someone finds Alice's old phone | Only the current key can pay, checked again under the lock | Phone replaced while a payment waits for the lock |
| Someone invents a payment from Alice | ECDSA P-256 signature from her registered phone | Forged packet gets 403 |
| A relay changes a packet | AES-GCM authenticates every byte | Each byte flipped in turn |
| PIN guessing on a stolen phone | BCrypt hash; locked after 3 wrong PINs | Fourth try fails with the right PIN; 20 parallel guesses count as 3 |
| Two people pay each other at the same moment | Rows are always locked in the same order | 100 parallel payments, no deadlock |
| A balance changes without a reason | Append-only ledger in the same transaction | Ledger equals balances after every integration test |
| Rounding creates money | More than 2 decimals is refused, never rounded | 0.015 and 0.005 rejected |
| Server restarts while packets are travelling | The RSA key is saved, not regenerated | Old packet opens after a restart |

## API

Full documentation is in Swagger at `/swagger-ui.html`. Errors use the RFC 9457 problem format with a stable `code`,
including 401, 404, 405, malformed JSON and 500. The exception is a URL that Tomcat itself refuses, for example one with
`%00`: it never reaches the application and gets Tomcat's plain 400.

| Endpoint | Who | Purpose |
| --- | --- | --- |
| `GET /api/v1/server-key` | anyone | Public key for encrypting payments |
| `POST /api/v1/packets` | anyone | Upload a packet; safe to repeat |
| `POST /api/v1/accounts`, `GET /api/v1/accounts`, `GET /api/v1/accounts/{vpa}` | operator | Open and read accounts |
| `GET /api/v1/payments?vpa=` | operator | Payments with rejection reasons |
| `/api/v1/simulator/**` | operator | Simulated phones |

An upload returns `200` when the payment has a final result, **even if that result is `REJECTED`**, because the upload
worked and the bridge can delete its copy. It returns `4xx` when the packet is unreadable (400), not signed by the
sender's phone (403), or reuses a payment id for a different payment (409).

## Tests

```bash
./gradlew test
```

Unit tests need only Java. The integration tests send real HTTP requests to the application on a real PostgreSQL, which
Testcontainers starts. Without Docker they are skipped; CI fails if they did not run.

### Throughput of one busy receiver

All payments to one receiver need the same row lock, so what happens under that lock limits a busy merchant.

| | Payments per second |
| --- | --- |
| PIN checked under the lock (first version) | 16.9 |
| PIN checked before the lock | 139.6 |

Median of five 5-second runs with 64 senders, 1 receiver and 32 parallel HTTP clients. Measured on an Apple M4 Pro
(12 cores, 24 GB, macOS, on battery) with clients, server and PostgreSQL on the same computer, so compare the two
numbers with each other and not with a production system. The second row is the current version, which also writes the
ledger and runs on a newer Spring Boot. Repeat it with `./gradlew benchmark`.

## Limits

- **The receiver has no guarantee while offline.** Alice can sign two payments that together exceed her balance. The
  server settles the first to arrive and rejects the other. Real systems reduce this risk with small prepaid limits.
- Bluetooth is simulated. The packet format, cryptography and API are what a phone app would use.
- `POST /packets` has no rate limit, and each call costs an RSA decryption. Put a limit in front of it in production.
- The ledger starts when its migration runs: accounts that already exist get their balance of that moment as the opening
  entry, and their earlier payments get no entries.
- If a phone was replaced before payments stored their key, a late copy from it is refused with 403.
- The server key is a file or environment variable. Production would keep it in an HSM or KMS and rotate it.

## Configuration

| Variable | Default | |
| --- | --- | --- |
| `UPI_OPERATOR_PASSWORD` | none, required | Operator login. The server does not start without it |
| `SPRING_DATASOURCE_URL`, `_USERNAME`, `_PASSWORD` | local PostgreSQL | Database |
| `UPI_SERVER_KEY_BASE64` | empty | RSA key for hosts without a permanent disk |
| `UPI_SERVER_KEY_FILE` | `data/server.key` | Otherwise the key is created here on the first start |
| `UPI_SIMULATOR_ENABLED` | `false` | Demo accounts and simulated phones (run one instance only) |
| `UPI_SIMULATOR_LOSS_RATE` | `0` | Chance that one phone-to-phone transfer fails, 0 to 1 |

To deploy, use any host that runs a Docker image next to a PostgreSQL database. Create the key with:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 \
  | openssl pkcs8 -topk8 -nocrypt -outform DER | openssl base64 -A
```

## Run it from IntelliJ

Start Docker, open `LocalApplication` in `src/test/java/com/upi` and press the green arrow, or run
`./gradlew bootTestRun`. It starts its own empty PostgreSQL, turns the simulator on and uses the same login as above.

## Code

| Package | Contents |
| --- | --- |
| `packet` | Payment format, signing, encryption, server key. Plain Java, no Spring |
| `mesh` | Simulated phones and gossip. Plain Java, no Spring |
| `service` | `PacketService` checks a packet, `SettlementService` settles it exactly once |
| `controller`, `dto`, `exception` | REST API |
| `entity`, `repository`, `db/migration` | Accounts, payments and the ledger |
| `resources/static` | Demo page. Plain HTML, CSS and JavaScript |

## Related work

[UPI Without Internet](https://github.com/perryvegehan/UPI_Without_Internet) explores the same idea of routing UPI
payments through a mesh of phones.

## License

[MIT](LICENSE)
