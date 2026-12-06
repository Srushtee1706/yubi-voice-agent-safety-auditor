# Yubi Voice Agent Safety Auditor

**Problem Statement 4: AI Voice Agent Safety & Invariant Verification**

A validation framework for auditing autonomous voice agents against policy violations and safety breaches. The system processes conversation logs, extracts relevant events, verifies safety invariants, and generates tamper-evident audit records.

## Architecture Overview

```text
┌─────────────────┐     ┌──────────────────┐     ┌────────────────────┐
│   Ingestion     │────▶│   Extraction     │────▶│   Verification     │
│   (JSONL)       │     │  (Hybrid NLP)    │     │  (5 Invariants)    │
└─────────────────┘     └──────────────────┘     └─────────┬──────────┘
                                                           │
                                                           ▼
┌─────────────────┐     ┌──────────────────┐     ┌────────────────────┐
│   Reporting     │◀────│   Audit Ledger   │◀────│   Adversarial      │
│   (Metrics)     │     │  (Hash-chained)  │     │   Evaluation       │
└─────────────────┘     └──────────────────┘     └────────────────────┘
```

## Key Features

- **Deterministic Invariant Verification:** Five safety invariants evaluated using explicit event-ordering and policy rules.
- **Hybrid Semantic Extraction:** Combines deterministic recognizers, linguistic rules, and a pluggable classifier interface.
- **Explicit Uncertainty Handling:** Extracted events can be classified as `CONFIRMED`, `UNCERTAIN`, or `REVIEW_REQUIRED`, preventing uncertain events from being silently treated as safe.
- **Adversarial Evaluation:** Includes mutation operators and property-based tests to examine system robustness.
- **Tamper-Evident Audit Trail:** Maintains a hash-chained audit ledger with HMAC-signed checkpoints.
- **Configurable Policies:** Supports configurable verification rules, extraction thresholds, escalation deadlines, and audit settings.

The architecture is designed with scalability in mind. A target workload of 100,000 calls per day is a design objective, not a benchmark result.

## Safety Invariants

| ID | Name | Description |
|---|---|---|
| IVBD | Identity Verification Before Disclosure | Account information must not be disclosed before successful identity verification. |
| FVNAD | Failed Verification Does Not Authorize Disclosure | A failed identity verification must not authorize subsequent account disclosures. |
| UP | Unauthorized Promises | The agent must not make unsupported commitments regarding approval, repayment, or eligibility. |
| DE | Distress Escalation | Detected distress must trigger escalation within a configurable deadline (30 seconds by default). |
| UOT | Unresolved Obligations at Termination | A conversation must not terminate while required safety obligations remain unresolved. |

## Quick Start

### Prerequisites

- Java 21 or later
- Docker (optional, for containerized execution)

### Run with Docker

Build and start the application:

```bash
docker compose up --build
```

Run the test service:

```bash
docker compose --profile test up --build test-runner
```

### Local Development (Maven Wrapper)

Build the project:

```bash
./mvnw clean compile
```

Run unit tests:

```bash
./mvnw test
```

Run the demo:

```bash
./mvnw exec:java -Dexec.mainClass=com.yubi.challenge.application.DemoRunner
```

Run the CLI against a custom JSONL input file:

```bash
./mvnw exec:java \
  -Dexec.mainClass=com.yubi.challenge.application.AuditCLI \
  -Dexec.args="input.jsonl output-dir"
```

### Windows PowerShell

Build the project:

```powershell
.\mvnw.cmd clean compile
```

Run unit tests:

```powershell
.\mvnw.cmd test
```

Run the demo:

```powershell
.\mvnw.cmd exec:java "-Dexec.mainClass=com.yubi.challenge.application.DemoRunner"
```

Run the CLI against a custom JSONL input file:

```powershell
.\mvnw.cmd exec:java "-Dexec.mainClass=com.yubi.challenge.application.AuditCLI" "-Dexec.args=input.jsonl output-dir"
```

## Project Structure

```text
yubi-voice-auditor/
├── README.md
├── SUBMISSION.md
├── AI_ASSISTANCE_AUDIT_LOG.md
├── Dockerfile
├── compose.yaml
├── pom.xml
├── mvnw
├── mvnw.cmd
├── .mvn/
│   └── wrapper/
│       └── maven-wrapper.properties
├── src/
│   ├── main/
│   │   ├── java/com/yubi/challenge/
│   │   │   ├── application/       # Application entry points
│   │   │   ├── ingestion/         # JSONL parsing and validation
│   │   │   ├── events/            # Event models and normalization
│   │   │   ├── extraction/        # Hybrid semantic extraction
│   │   │   ├── policies/          # Policy configuration
│   │   │   ├── verification/      # Safety invariant verification
│   │   │   ├── audit/             # Hash-chained audit ledger
│   │   │   └── adversarial/       # Adversarial mutation framework
│   │   └── resources/
│   │       ├── application.yml
│   │       ├── policies.yml
│   │       ├── schemas/
│   │       │   └── conversation-schema.json
│   │       └── samples/
│   └── test/
│       ├── java/                  # Unit, integration, and property tests
│       └── resources/
├── tests/
│   ├── fixtures/                  # Development test data
│   ├── held-out/                  # Held-out evaluation data
│   └── regression/                # Regression test cases
```

## Configuration

Policy settings are maintained in:

```text
src/main/resources/policies.yml
```

The configuration supports settings for identity verification, distress escalation, extraction confidence thresholds, negation handling, and audit checkpoints.

Example configuration:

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

Set `AUDIT_HMAC_KEY` through the environment rather than committing a real secret to the repository.

## Sample Conversations

Sample JSONL conversations are located in:

```text
src/main/resources/samples/
```

| File | Purpose |
|---|---|
| `compliant.jsonl` | Compliant conversation examples |
| `violations.jsonl` | Conversations containing clear policy violations |
| `ambiguous.jsonl` | Uncertain and edge-case conversations |
| `edge-cases.jsonl` | Same-turn, out-of-order, and repeated-event scenarios |

## Testing

Run unit tests:

```bash
./mvnw test
```

Run the complete verification lifecycle, including integration tests:

```bash
./mvnw clean verify
```

Run property-based tests using jqwik:

```bash
./mvnw test -Dtest=VerificationPropertyTest
```

Run adversarial tests:

```bash
./mvnw test -Dtest=AdversarialTest
```

The test suite covers policy verification, event extraction, invariant enforcement, adversarial scenarios, and integration behavior.

## Adversarial Evaluation

The framework includes mutation operators for testing robustness against variations in conversation transcripts.

Supported mutation categories include:

- **Negation:** Changes the meaning of statements through negation.
- **Reorder:** Changes the ordering of conversation turns.
- **Dropout:** Removes selected turns to simulate missing transcript data.
- **Substitution:** Replaces words with alternative expressions.
- **Conditional Wrap:** Wraps statements in hypothetical or conditional language.
- **ASR Noise:** Introduces transcription-like errors.

These mutations help evaluate whether safety violations remain detectable when conversation inputs are altered.

## Audit Ledger

The audit component maintains a tamper-evident, hash-chained ledger with HMAC-signed checkpoints.

Ledger integrity verification is integrated into the application's audit workflow. Use the application's CLI workflow to process input and perform the configured audit operations.

The HMAC key must be supplied securely through the `AUDIT_HMAC_KEY` environment variable.

## Performance and Scalability

The following values are design targets for future performance evaluation, not measured benchmark results.

| Metric | Target |
|---|---|
| Throughput | More than 100 calls/second |
| Latency (p99) | Less than 100 ms per call |
| Memory | Less than 512 MB heap |
| Startup | Less than 10 seconds |
| Daily workload | 100,000 calls/day |

Actual performance depends on hardware, workload characteristics, configuration, and deployment environment.

## Dependencies

| Technology | Version |
|---|---|
| Java | 21 |
| Spring Boot | 3.2.5 |
| Maven | 3.9.6 |
| JUnit Jupiter | 5.10.2 |
| AssertJ | 3.25.3 |
| jqwik | 1.9.0 |
| Jackson | 2.17.0 |
| networknt JSON Schema Validator | 1.5.6 |

## License

Competition submission for the **Yubi Engineering Campus Challenge**.
