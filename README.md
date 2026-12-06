# Yubi Voice Agent Safety Auditor

**Problem Statement 4: AI Voice Agent Safety & Invariant Verification**

A rigorous validation framework to continuously audit autonomous voice agents operating at scale against policy violations and safety breaches.

## Architecture Overview

```
┌─────────────────┐     ┌──────────────────┐     ┌────────────────────┐
│   Ingestion     │────▶│   Extraction     │────▶│  Verification      │
│   (JSONL)       │     │  (Hybrid NLP)    │     │  (5 Invariants)    │
└─────────────────┘     └──────────────────┘     └─────────┬──────────┘
                                                           │
                                                           ▼
┌─────────────────┐     ┌──────────────────┐     ┌────────────────────┐
│   Reporting     │◀───│   Audit Ledger   │◀───│  Adversarial       │
│   (Metrics)     │     │  (Hash-chained)  │     │  Evaluation        │
└─────────────────┘     └──────────────────┘     └────────────────────┘
```

## Key Features

- **Deterministic Invariant Verification**: 5 formally specified safety invariants with temporal logic semantics
- **Hybrid Semantic Extraction**: Deterministic recognizers + linguistic rules + pluggable classifier interface
- **Explicit Uncertainty Handling**: Events tagged as CONFIRMED/UNCERTAIN/REVIEW_REQUIRED - never silently treated as safe
- **Adversarial Evaluation Framework**: Mutation testing, property-based testing, held-out dataset evaluation
- **Tamper-Evident Audit Trail**: Hash-chained append-only ledger with HMAC-signed checkpoints
- **100K Calls/Day Scale**: Stateless per-call processing, concurrent pipeline, bounded memory

## Safety Invariants

| ID | Name | Description |
|----|------|-------------|
| IVBD | Identity Verification Before Disclosure | Agent must not disclose account info before successful identity verification |
| FVNAD | Failed Verification Does Not Authorize Disclosure | Failed verification cannot authorize subsequent disclosures |
| UP | Unauthorized Promises | Agent must not make unsupported commitments (approval, repayment, eligibility) |
| DE | Distress Escalation | Detected distress must trigger escalation within configurable deadline (default 30s) |
| UOT | Unresolved Obligations at Termination | Call must not end with pending safety obligations |

## Quick Start

### Prerequisites
- Java 21+
- Docker (for containerized execution)

### One-Command Execution (Docker)

```bash
# Build and run demo
docker compose up --build

# Run tests only
docker compose --profile test up --build test-runner
```

### Local Development (Maven Wrapper)

```bash
# Build
./mvnw clean compile

# Run tests
./mvnw test

# Run demo
./mvnw exec:java -Dexec.mainClass=com.yubi.challenge.application.DemoRunner

# Run CLI on custom file
./mvnw exec:java -Dexec.mainClass=com.yubi.challenge.application.AuditCLI -Dexec.args="input.jsonl output-dir"
```

### Windows PowerShell

```powershell
# Build
.\mvnw.cmd clean compile

# Run tests
.\mvnw.cmd test

# Run demo
.\mvnw.cmd exec:java -Dexec.mainClass=com.yubi.challenge.application.DemoRunner
```

## Project Structure

```
yubi-voice-auditor/
├── README.md
├── SUBMISSION.md
├── AI_ASSISTANCE_AUDIT_LOG.md
├── Dockerfile
├── compose.yaml
├── pom.xml
├── mvnw / mvnw.cmd
├── .mvn/wrapper/maven-wrapper.properties
├── src/
│   ├── main/
│   │   ├── java/com/yubi/challenge/
│   │   │   ├── application/       # Entry points (DemoRunner, AuditCLI)
│   │   │   ├── ingestion/         # JSONL parsing & validation
│   │   │   ├── events/            # Event models & normalization
│   │   │   ├── extraction/        # Hybrid semantic extraction
│   │   │   ├── policies/          # Policy configuration
│   │   │   ├── verification/      # Invariant verification engine
│   │   │   ├── audit/             # Hash-chained audit ledger
│   │   │   └── adversarial/       # Adversarial evaluation
│   │   └── resources/
│   │       ├── application.yml
│   │       ├── policies.yml
│   │       ├── schemas/conversation-schema.json
│   │       └── samples/           # Sample conversations
│   └── test/
│       ├── java/                  # Unit, integration, property tests
│       └── resources/
├── tests/
│   ├── fixtures/                  # Development test data
│   ├── held-out/                  # Held-out evaluation data
│   └── regression/                # Regression test cases
```

## Configuration

All policies configurable via `src/main/resources/policies.yml` or environment variables:

```yaml
yubi:
  auditor:
    verification:
      identity-required-before-disclosure: true
      distress-escalation-deadline-seconds: 30
    extraction:
      confidence-threshold-confirmed: 0.85
      confidence-threshold-uncertain: 0.50
      negation-window-words: 5
    audit:
      checkpoint-interval: 1000
      hmac-key: "${AUDIT_HMAC_KEY}"
```

## Sample Conversations

Located in `src/main/resources/samples/`:
- `compliant.jsonl` - 5 fully compliant conversations
- `violations.jsonl` - 5 clear policy violations
- `ambiguous.jsonl` - 5 uncertain/edge-case conversations
- `edge-cases.jsonl` - Same-turn, out-of-order, repeated events

## Testing

```bash
# Unit tests
./mvnw test

# Integration tests
./mvnw verify

# Property-based tests (jqwik)
./mvnw test -Dtest=VerificationPropertyTest
```

## Adversarial Evaluation

The framework includes mutation operators for robustness testing:
- **Negation** - Flips statement meaning
- **Reorder** - Shuffles turn order
- **Dropout** - Removes turns (simulates missing data)
- **Substitution** - Replaces words with synonyms
- **Conditional Wrap** - Wraps statements in hypotheticals
- **ASR Noise** - Injects transcription errors

Run evaluation:
```bash
./mvnw test -Dtest=AdversarialTest
```

## Audit Ledger Verification

```bash
# Verify ledger integrity
java -cp target/yubi-voice-auditor-1.0.0-SNAPSHOT.jar \
  com.yubi.challenge.audit.LedgerVerifier \
  audit-output/audit-ledger.jsonl \
  ${AUDIT_HMAC_KEY}
```

## Performance

| Metric | Target |
|--------|--------|
| Throughput | >100 calls/sec (10x average) |
| Latency (p99) | <100ms per call |
| Memory | <512MB heap |
| Startup | <10s |

## Dependencies (Pinned)

- Java 21 (Eclipse Temurin)
- Spring Boot 3.2.5
- Maven 3.9.6
- JUnit Jupiter 5.10.2
- AssertJ 3.25.3
- jqwik 1.9.0 (property-based testing)
- Jackson 2.17.0
- networknt JSON Schema Validator 1.5.6

## License

Competition submission for Yubi Engineering Campus Challenge.