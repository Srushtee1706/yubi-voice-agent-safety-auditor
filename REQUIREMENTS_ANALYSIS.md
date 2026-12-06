# Stage 1: Challenge Analysis - Requirement-to-Implementation Mapping

## Source Document Analysis

### Explicit Requirements from Challenge

| # | Requirement | Source | Implementation Mapping |
|---|-------------|--------|------------------------|
| R1 | Continuous audit of autonomous voice agents at 100K daily calls scale | Problem Statement | Modular monolith with concurrent processing, batch ingestion, bounded memory |
| R2 | Detect policy violations and safety breaches | Problem Statement | Invariant verification engine with configurable policies |
| R3 | One-command execution (build + test + sample evaluation + audit report) | Mandate 1 | `docker compose up --build` or `./mvnw clean verify` |
| R4 | Complete within 3 minutes on clean clone | Mandate 1 | Optimized build, parallel test execution, minimal dependencies |
| R5 | Strict dependency pinning (Maven, plugins, wrapper, Java image) | Mandate 2 | Fixed versions in pom.xml, maven-wrapper.properties with checksum |
| R6 | Reproducible builds, no unpinned dependencies | Mandate 2 | Maven Enforcer plugin, dependency checksums |
| R7 | Empirical invariant verification via automated tests | Mandate 3 | JUnit 5 + AssertJ + jqwik for property-based testing |
| R8 | Test coverage: valid/invalid sequences, boundaries, repeated/missing/out-of-order/same-turn events, failed verification, call termination with unresolved obligations, temporal conditions | Mandate 3 | Comprehensive test suites per invariant |
| R9 | Dynamic/adversarial generalization (no hardcoded/overfitted solutions) | Mandate 4 | Adversarial evaluation framework with generators, mutations, held-out datasets |
| R10 | Evaluation on unseen templates, paraphrases, negation, conditionals, ambiguity, interruptions, ASR noise, large volumes | Mandate 4 | Synthetic conversation generators + mutation operators |
| R11 | Separate dev/validation/held-out datasets, no leakage | Mandate 4 | Isolated test resource directories |
| R12 | Report measurable results (precision, recall, F1, FP/FN rates, per-event/invariant) | Mandate 4 | Evaluation module with metrics computation |

### Submission Deliverables

| Deliverable | Path | Status |
|-------------|------|--------|
| README.md | `/README.md` | Architecture, execution flow, run commands |
| SUBMISSION.md | `/SUBMISSION.md` | Technical write-up (≤800 words) per schema |
| Dockerfile | `/Dockerfile` | Production container definition |
| Source code | `/src/` | Modular, enterprise-grade Java 21 + Spring Boot |
| Tests | `/tests/` | Unit, edge-case, invariant test conditions |
| AI_ASSISTANCE_AUDIT_LOG.md | `/AI_ASSISTANCE_AUDIT_LOG.md` | Mandatory audit log |

### Repository Structure Mandate

```
yubi-challenge-/
├── README.md
├── SUBMISSION.md
├── Dockerfile
├── src/
└── tests/
```

### Technical Mandates Summary

1. **Java 21 + Spring Boot** (pinned version)
2. **Maven with Wrapper** (pinned distribution + checksum)
3. **JUnit 5 + AssertJ + Property-based testing (jqwik)**
4. **Docker** for reproducible execution
5. **No external API dependencies** for core demonstration
6. **No Python as primary language**
7. **Modular monolith** preferred (unless strong justification otherwise)

---

## Ambiguities & Assumptions

| Ambiguity | Assumption Made | Configurable? |
|-----------|-----------------|---------------|
| Exact policy rules (Yubi internal policies not provided) | Define representative invariants based on challenge examples (A-E) | Yes - policy DSL/config |
| Distress escalation deadline | Configurable parameter (default 30 seconds) | Yes |
| Peak traffic multiplier | Configurable burst factor (default 10x average) | Yes |
| Event extraction approach | Hybrid: deterministic recognizers + pluggable classifier interface | Yes - classifier pluggable |
| ASR noise model | Configurable noise injection (word dropout, substitution) | Yes |
| Audit ledger storage | In-memory append-only with hash chaining for demo; file persistence optional | Yes |
| Conversation input format | JSONL with schema validation | Yes - extensible parsers |
| "100K daily calls" scale interpretation | ~1.16 calls/sec average; design for 10x burst (11.6 calls/sec) | Yes |

---

## Requirement-to-Component Mapping

| Requirement | Component | Package |
|-------------|-----------|---------|
| R1, R7, R8 | Invariant Verification Engine | `verification` |
| R2, R9, R10 | Adversarial Evaluation Framework | `adversarial` |
| R3, R4 | Application Entry Point + CLI | `application` |
| R5, R6 | Build Configuration | `pom.xml`, `.mvn/` |
| R11 | Test Data Management | `tests/fixtures`, `tests/held-out`, `tests/regression` |
| R12 | Evaluation & Reporting | `evaluation`, `reporting` |
| Conversation Ingestion | Ingestion Pipeline | `ingestion` |
| Semantic Event Extraction | Extraction Engine | `extraction` |
| Event Normalization | Event Models + Normalizer | `events` |
| Policy Configuration | Policy DSL/Config | `policies` |
| Audit Evidence Generation | Audit Ledger | `audit` |