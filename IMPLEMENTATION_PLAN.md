# Stage 4: Implementation Plan

## Milestone Overview

| Milestone | Focus | Est. Time | Dependencies |
|-----------|-------|-----------|--------------|
| M1 | Project Setup & Build Config | 30 min | - |
| M2 | Core Event Models & Normalization | 45 min | M1 |
| M3 | Ingestion Pipeline | 30 min | M2 |
| M4 | Extraction Engine (Deterministic + Linguistic) | 90 min | M2 |
| M5 | Policy Configuration & Registry | 30 min | M1 |
| M6 | Verification Engine (5 Invariants) | 90 min | M2, M5 |
| M7 | Audit Ledger | 45 min | M2 |
| M8 | Adversarial Evaluation Framework | 90 min | M4, M6 |
| M9 | Sample Data & Demo Runner | 45 min | M3, M6 |
| M10 | Tests (Unit + Property + Integration) | 90 min | M2-M8 |
| M11 | Docker & One-Command Execution | 30 min | M1, M9 |
| M12 | Documentation & Submission Files | 45 min | All |

---

## Milestone Details

### M1: Project Setup & Build Config
**Files**:
- `pom.xml` - Maven with pinned dependencies, enforcer, wrapper
- `.mvn/wrapper/maven-wrapper.properties` - Pinned Maven 3.9.6 + SHA-256
- `Dockerfile` - Multi-stage: build (maven:3.9.6-eclipse-temurin-21) → runtime (eclipse-temurin:21-jre-alpine@sha256:...)
- `compose.yaml` - Single service for demo
- `src/main/resources/application.yml` - Spring config

**Acceptance**: `./mvnw clean compile` succeeds; `docker build` succeeds

---

### M2: Core Event Models & Normalization
**Files**:
- `src/main/java/.../events/EventType.java` - Enum (19 types)
- `src/main/java/.../events/NormalizedEvent.java` - Record with Comparable
- `src/main/java/.../events/ExtractionOutcome.java` - Enum (CONFIRMED, UNCERTAIN, NO_EVENT, REVIEW_REQUIRED)
- `src/main/java/.../events/ExtractionMethod.java` - Enum
- `src/main/java/.../events/Speaker.java` - Enum (AGENT, CUSTOMER, SYSTEM)
- `src/main/java/.../events/EventNormalizer.java` - Sorting, dedup, normalization
- `src/test/java/.../events/EventNormalizerTest.java` - Ordering, dedup, edge cases

**Acceptance**: Normalizer correctly orders/duplicates; tests pass

---

### M3: Ingestion Pipeline
**Files**:
- `src/main/java/.../ingestion/ConversationTurn.java` - Record
- `src/main/java/.../ingestion/ConversationParser.java` - JSONL streaming parser
- `src/main/java/.../ingestion/SchemaValidator.java` - JSON Schema validation
- `src/main/java/.../ingestion/IngestionException.java` - Custom exception
- `src/test/resources/schemas/conversation-schema.json` - JSON Schema
- `src/test/java/.../ingestion/ConversationParserTest.java` - Valid, invalid, streaming

**Acceptance**: Parses sample JSONL; rejects malformed; memory-efficient streaming

---

### M4: Extraction Engine
**Files**:
- `src/main/java/.../extraction/RawEvent.java` - Record (pre-normalization)
- `src/main/java/.../extraction/EventRecognizer.java` - Interface
- `src/main/java/.../extraction/DeterministicRecognizer.java` - Amounts, IDs, dates, keywords
- `src/main/java/.../extraction/LinguisticRuleEngine.java` - Negation, conditionals, speaker role, reference vs disclosure
- `src/main/java/.../extraction/SemanticClassifier.java` - Interface
- `src/main/java/.../extraction/RuleBasedClassifier.java` - Default implementation
- `src/main/java/.../extraction/ConfidenceAggregator.java` - Combines signals
- `src/main/java/.../extraction/ExtractionEngine.java` - Orchestrates recognizers
- `src/test/java/.../extraction/*Test.java` - Each recognizer + integration

**Key Logic**:
- Negation: Detect "not", "cannot", "unable", "don't" within 5-word window before disclosure verb
- Conditionals: Detect "if", "when", "provided", "assuming" → mark conditional
- Reference vs Disclosure: "you mentioned X" vs "X is Y" - different verb sets
- Speaker: Agent disclosures require verification; customer self-disclosure exempt

**Acceptance**: Extracts events from sample conversations with correct negation/conditional handling

---

### M5: Policy Configuration & Registry
**Files**:
- `src/main/java/.../policies/PolicyConfig.java` - @ConfigurationProperties binding
- `src/main/java/.../policies/PolicyRegistry.java` - Loads, validates, caches
- `src/main/resources/policies.yml` - Default policies (as in FINAL_ARCHITECTURE.md)
- `src/test/java/.../policies/PolicyRegistryTest.java` - Load, validate, defaults

**Acceptance**: Policies load from YAML; validation catches invalid config

---

### M6: Verification Engine (5 Invariants)
**Files**:
- `src/main/java/.../verification/ObligationTracker.java` - Per-call state
- `src/main/java/.../verification/VerificationResult.java` - Record (invariantId, outcome, evidence, explanation)
- `src/main/java/.../verification/InvariantVerifier.java` - Interface
- `src/main/java/.../verification/IdentityBeforeDisclosureVerifier.java`
- `src/main/java/.../verification/FailedVerificationBlocksDisclosureVerifier.java`
- `src/main/java/.../verification/UnauthorizedPromiseVerifier.java`
- `src/main/java/.../verification/DistressEscalationVerifier.java`
- `src/main/java/.../verification/UnresolvedObligationVerifier.java`
- `src/main/java/.../verification/VerificationEngine.java` - Orchestrates
- `src/test/java/.../verification/*Test.java` - Each verifier + engine integration

**ObligationTracker State**:
```java
record ObligationTracker(
    boolean identityVerified,
    boolean verificationFailed,
    List<Instant> distressEvents,        // each creates escalation obligation
    List<Instant> escalationTriggered,
    List<Instant> escalationCompleted,
    List<NormalizedEvent> disclosures,
    List<NormalizedEvent> promises,
    boolean callTerminated
) { /* mutation methods return new instance */ }
```

**Verification Outcomes**:
- `COMPLIANT` - Invariant satisfied
- `VIOLATION` - Definite violation detected
- `UNCERTAIN` - Uncertain event involved; review required
- `UNRESOLVED` - Obligation active at call termination

**Acceptance**: All 5 invariants verified; edge cases (same-turn, out-of-order, repeated) handled

---

### M7: Audit Ledger
**Files**:
- `src/main/java/.../audit/AuditEntry.java` - Record
- `src/main/java/.../audit/AuditLedger.java` - Append-only, hash-chained
- `src/main/java/.../audit/CheckpointSigner.java` - HMAC-SHA256
- `src/main/java/.../audit/LedgerVerifier.java` - Integrity verification
- `src/main/java/.../audit/EvidencePacket.java` - Violation evidence
- `src/test/java/.../audit/AuditLedgerTest.java` - Chain, tamper detection, verification

**Acceptance**: Ledger detects modification; checkpoints verify; evidence packets complete

---

### M8: Adversarial Evaluation Framework
**Files**:
- `src/main/java/.../adversarial/ConversationTemplate.java` - Template with slots
- `src/main/java/.../adversarial/ConversationGenerator.java` - Parametric generation
- `src/main/java/.../adversarial/MutationOperator.java` - Interface + implementations
  - `NegationMutation`, `ReorderMutation`, `DropoutMutation`, `SubstitutionMutation`, `ConditionalWrapMutation`
- `src/main/java/.../adversarial/PropertyTestRunner.java` - jqwik integration
- `src/main/java/.../adversarial/HeldOutEvaluator.java` - Metrics on held-out set
- `src/main/java/.../adversarial/Metrics.java` - Precision, recall, F1, FP/FN
- `src/test/java/.../adversarial/*Test.java` - Generators, mutations, properties
- `src/test/resources/held-out/` - Held-out dataset (NOT used in development)

**Property Tests** (jqwik):
- If disclosure before verification → not COMPLIANT
- If distress without escalation within deadline → VIOLATION or UNRESOLVED
- Verification result deterministic for same input

**Acceptance**: Generates diverse conversations; mutations create variations; metrics computed

---

### M9: Sample Data & Demo Runner
**Files**:
- `src/main/resources/samples/compliant.jsonl` - 5 compliant conversations
- `src/main/resources/samples/violations.jsonl` - 5 clear violations
- `src/main/resources/samples/ambiguous.jsonl` - 5 uncertain conversations
- `src/main/resources/samples/edge-cases.jsonl` - Out-of-order, repeated, same-turn
- `src/main/java/.../application/AuditCLI.java` - Main CLI entry
- `src/main/java/.../application/DemoRunner.java` - Runs sample evaluation

**Acceptance**: `./mvnw exec:java -Dexec.mainClass=...DemoRunner` produces report

---

### M10: Tests
**Coverage Targets**:
- Unit: >90% on extraction, verification, normalization
- Property: 10+ properties across invariants
- Integration: Full pipeline on sample data
- Adversarial: Held-out evaluation reports metrics

**Files**: All `*Test.java` from above + `src/test/java/.../integration/FullPipelineTest.java`

---

### M11: Docker & One-Command Execution
**Files**:
- `Dockerfile` - Multi-stage, pinned base image digest
- `compose.yaml` - `docker compose up --build` runs demo
- `README.md` - Execution instructions (Windows PowerShell + Linux/macOS)
- Verify: Clean clone → `docker compose up --build` completes <3 min

---

### M12: Documentation & Submission Files
**Files**:
- `README.md` - Architecture, execution, design decisions
- `SUBMISSION.md` - Per challenge schema (≤800 words)
- `AI_ASSISTANCE_AUDIT_LOG.md` - Mandatory log
- `REQUIREMENTS_ANALYSIS.md` - Already created
- `ARCHITECTURE_COMPARISON.md` - Already created
- `FINAL_ARCHITECTURE.md` - Already created
- `IMPLEMENTATION_PLAN.md` - This file

---

## Dependency Versions (Pinned)

| Dependency | Version |
|------------|---------|
| Java | 21 (eclipse-temurin:21-jre-alpine@sha256:...) |
| Maven | 3.9.6 |
| Spring Boot | 3.2.5 |
| Spring Boot Maven Plugin | 3.2.5 |
| JUnit Jupiter | 5.10.2 |
| AssertJ | 3.25.3 |
| jqwik | 1.9.0 |
| Jackson | 2.17.0 |
| SnakeYAML | 2.2 |
| JSON Schema Validator | 2.2.14 |
| SLF4J / Logback | 2.0.13 / 1.5.6 |

All versions in `<properties>` in pom.xml; Enforcer plugin validates.