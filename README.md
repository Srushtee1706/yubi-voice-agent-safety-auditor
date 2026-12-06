# Yubi Voice Agent Safety Auditor

**Problem Statement 4: AI Voice Agent Safety & Invariant Verification**

A Java-based validation framework for auditing autonomous voice-agent conversations against defined safety policies and detecting potential policy violations.

## Architecture Overview

```text
┌─────────────────┐     ┌──────────────────┐     ┌────────────────────┐
│    Ingestion    │────▶│   Extraction     │────▶│   Verification     │
│     (JSONL)     │     │  (Hybrid Rules)  │     │  (5 Invariants)    │
└─────────────────┘     └──────────────────┘     └─────────┬──────────┘
                                                           │
                                                           ▼
┌─────────────────┐     ┌──────────────────┐     ┌────────────────────┐
│    Reporting    │◀────│   Audit Ledger   │◀────│    Adversarial     │
│    (Metrics)    │     │  (Hash-chained)  │     │    Evaluation      │
└─────────────────┘     └──────────────────┘     └────────────────────┘
```

## Key Features

- **Deterministic Invariant Verification:** Checks five safety invariants against extracted conversation events.
- **Hybrid Semantic Extraction:** Combines deterministic recognizers, linguistic rules, and a pluggable classifier interface.
- **Explicit Uncertainty Handling:** Events can be classified as `CONFIRMED`, `UNCERTAIN`, or `REVIEW_REQUIRED`, preventing uncertain events from being silently treated as safe.
- **Adversarial Evaluation:** Includes mutation-based tests and property-based testing to evaluate robustness.
- **Tamper-Evident Audit Trail:** Maintains a hash-chained audit ledger with HMAC-signed checkpoints.
- **Configurable Policies:** Supports configurable verification, extraction, and audit settings.

## Safety Invariants

| ID | Name | Description |
|---|---|---|
| IVBD | Identity Verification Before Disclosure | Account information must not be disclosed before successful identity verification. |
| FVNAD | Failed Verification Does Not Authorize Disclosure | Failed identity verification must not authorize subsequent disclosure. |
| UP | Unauthorized Promises | The agent must not make unsupported commitments regarding approval, repayment, or eligibility. |
| DE | Distress Escalation | Detected distress must trigger escalation within the configured deadline (30 seconds by default). |
| UOT | Unresolved Obligations at Termination | A conversation must not terminate while safety-related obligations remain unresolved. |

## Quick Start

### Prerequisites

- Java 21 or later
- Docker (optional, for containerized execution)

### Docker Execution

Build and run the application:

```bash
docker compose up --build
```

Run the test profile:

```bash
docker compose --profile test up --build test-runner
```

### Local Development (Maven Wrapper)

Build the project:

```bash
./mvnw clean compile
```

Run unit and property-based tests:

```bash
./mvnw test
```

Run unit and integration tests:

```bash
./mvnw clean verify
```

Run the demo:

```bash
./mvnw exec:java -Dexec.mainClass=com.yubi.challenge.application.DemoRunner
```

Run the CLI with a custom input file:

```bash
./mvnw exec:java -Dexec.mainClass=com.yubi.challenge.application.AuditCLI -Dexec.args="input.jsonl output-dir"
```

### Windows PowerShell

Use the Maven wrapper batch file:

```powershell
.\mvnw.cmd clean compile
```

Run unit and property-based tests:

```powershell
.\mvnw.cmd test
```

Run all tests, including integration tests:

```powershell
.\mvnw.cmd clean verify
```

Run the demo:

```powershell
.\mvnw.cmd exec:java -Dexec.mainClass=com.yubi.challenge.application.DemoRunner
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
│   │   │   └── adversarial/       # Adversarial mutation utilities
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
│   ├── fixtures/
│   ├── held-out/
│   └── regression/
```

## Configuration

Policy settings are maintained in:

```text
src/main/resources/policies.yml
```

The configuration supports settings such as:

- Identity verification requirements
- Distress escalation deadlines
- Extraction confidence thresholds
- Negation detection window
- Audit checkpoint interval
- Audit HMAC key

Example configuration structure:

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

Set the `AUDIT_HMAC_KEY` environment variable before running the application when HMAC signing is required. Keep secret keys out of source control.

## Sample Conversations

Sample JSONL conversations are located in:

```text
src/main/resources/samples/
```

The sample categories include:

- `compliant.jsonl` — compliant conversation scenarios
- `violations.jsonl` — conversations containing policy violations
- `ambiguous.jsonl` — uncertain and edge-case scenarios
- `edge-cases.jsonl` — same-turn, out-of-order, and repeated-event scenarios

## Testing

Run all unit and property-based tests:

```bash
./mvnw test
```

Run integration tests together with the unit test suite:

```bash
./mvnw clean verify
```

Run the property-based verification tests separately:

```bash
./mvnw test -Dtest=VerificationPropertyTest
```

Run adversarial mutation tests separately:

```bash
./mvnw test -Dtest=AdversarialTest
```

## Adversarial Evaluation

The project includes mutation operators designed to test the robustness of conversation analysis:

- **Negation:** Changes the meaning of statements by introducing or modifying negation.
- **Reorder:** Changes the order of conversation turns.
- **Dropout:** Removes turns to simulate missing conversation data.
- **Substitution:** Replaces words with alternative terms.
- **Conditional Wrap:** Rewrites statements as hypothetical or conditional statements.
- **ASR Noise:** Introduces transcription-like errors.

Run the adversarial tests:

```bash
./mvnw test -Dtest=AdversarialTest
```

## Audit Ledger

The audit module maintains a hash-chained ledger and supports HMAC-signed checkpoints to help detect unauthorized changes to recorded audit entries.

Ledger initialization and integrity checks are handled by the audit implementation. Refer to the application configuration and audit module for the configured ledger path and verification behavior.

## Performance Targets

The following values are design targets, not independently benchmarked performance results:

| Metric | Design Target |
|---|---|
| Throughput | More than 100 calls per second |
| Latency (p99) | Less than 100 ms per call |
| Memory | Less than 512 MB heap |
| Startup | Less than 10 seconds |

Actual performance depends on hardware, workload, configuration, and execution environment. These targets should be validated through dedicated benchmarks before being treated as measured results.

## Dependencies

| Component | Version |
|---|---|
| Java | 21 |
| Spring Boot | 3.2.5 |
| Maven Wrapper | 3.9.6 |
| JUnit Jupiter | 5.10.2 |
| AssertJ | 3.25.3 |
| jqwik | 1.9.0 |
| Jackson | 2.17.0 |
| networknt JSON Schema Validator | 1.5.6 |

## License

Competition submission for the Yubi Engineering Campus Challenge.
