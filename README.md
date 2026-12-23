# Offline Payment Mesh

[![CI](https://github.com/swadesh-231/UPI/actions/workflows/ci.yml/badge.svg)](https://github.com/swadesh-231/UPI/actions/workflows/ci.yml)

A backend for UPI-style payments made **without internet**. The sender's phone signs and encrypts the payment, nearby
phones pass it on, and the first ones to get a connection upload it. Many copies can arrive at the same moment, and
**each payment still settles exactly once**.

Java 21 · Spring Boot 4 · PostgreSQL · Flyway · Spring Security · Testcontainers · Docker

> This is a simulation for learning. It moves no real money and is not connected to NPCI, UPI or any bank.

## Try it

You need Docker.

```bash
docker compose up --build
```

Open <http://localhost:8080>, press **Authorize** and sign in as `operator` / `demo-password`. Then run the three
simulator steps in Swagger, or use curl:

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

**Bridges are strangers.** Anyone may upload a packet, so uploading needs no login. The server trusts the signature
inside. A bridge learns only "settled" or "rejected", never the reason, the amount or the names.

| Attack or failure | What stops it | Test |
| --- | --- | --- |
| Many bridges upload the same packet | Row lock and unique constraint | 200 parallel HTTP uploads, 1 settlement |
| A relay re-encodes or the phone re-encrypts a packet | Payment id is inside the signed content | Every base64 form; 20 re-encryptions |
| Someone invents a payment from Alice | ECDSA P-256 signature from her registered phone | Forged packet gets 403 |
| A relay changes a packet | AES-GCM authenticates every byte | Each byte flipped in turn |
| PIN guessing on a stolen phone | BCrypt hash; locked after 3 wrong PINs | Fourth try fails with the right PIN |
| Two people pay each other at the same moment | Rows are always locked in the same order | 100 parallel payments, no deadlock |
| Rounding creates money | More than 2 decimals is refused, never rounded | 0.015 and 0.005 rejected |
| Server restarts while packets are travelling | The RSA key is saved, not regenerated | Old packet opens after a restart |

## API

Full documentation is in Swagger at `/`. Errors use the RFC 9457 problem format with a stable `code`.

| Endpoint | Who | Purpose |
| --- | --- | --- |
| `GET /api/v1/server-key` | anyone | Public key for encrypting payments |
| `POST /api/v1/packets` | anyone | Upload a packet; safe to repeat |
| `POST /api/v1/accounts`, `GET /api/v1/accounts/{vpa}` | operator | Open and read accounts |
| `GET /api/v1/payments?vpa=` | operator | Payments with rejection reasons |
| `/api/v1/simulator/**` | operator | Simulated phones |

An upload returns `200` when the payment has a final result, **even if that result is `REJECTED`**, because the upload
worked and the bridge can delete its copy. It returns `4xx` when the packet is unreadable or not signed by the sender.

## Tests

```bash
./gradlew test
```

Unit tests need only Java. The integration tests send real HTTP requests to the application on a real PostgreSQL, which
Testcontainers starts. Without Docker they are skipped; CI fails if they did not run.

## Limits

- **The receiver has no guarantee while offline.** Alice can sign two payments that together exceed her balance. The
  server settles the first to arrive and rejects the other. Real systems reduce this risk with small prepaid limits.
- Bluetooth is simulated. The packet format, cryptography and API are what a phone app would use.
- `POST /packets` has no rate limit, and each call costs an RSA decryption. Put a limit in front of it in production.
- The server key is a file or environment variable. Production would keep it in an HSM or KMS and rotate it.

## Configuration

| Variable | Default | |
| --- | --- | --- |
| `UPI_OPERATOR_PASSWORD` | none, required | Operator login |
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

To run it from an IDE, start a database and set `UPI_OPERATOR_PASSWORD`:

```bash
docker run --rm -p 5432:5432 -e POSTGRES_DB=payments -e POSTGRES_USER=payments -e POSTGRES_PASSWORD=payments postgres:17-alpine
```

## Code

| Package | Contents |
| --- | --- |
| `packet` | Payment format, signing, encryption, server key. Plain Java, no Spring |
| `mesh` | Simulated phones and gossip. Plain Java, no Spring |
| `service` | `PacketService` checks a packet, `SettlementService` settles it exactly once |
| `controller`, `dto`, `exception` | REST API |
| `entity`, `repository`, `db/migration` | Accounts and payments |

## Related work

[UPI Without Internet](https://github.com/perryvegehan/UPI_Without_Internet) explores the same idea of routing UPI
payments through a mesh of phones.
