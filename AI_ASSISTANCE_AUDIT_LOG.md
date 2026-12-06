# AI Assistance Audit Log

## Competition: Yubi Engineering Campus Challenge - Problem 4
## Candidate: [Candidate Name]
## Date: 2026-12-05

---

## AI Tools Utilized

| Tool | Version/Model | Purpose | Usage Level |
|------|---------------|---------|-------------|
| Claude Opus 4 | Anthropic | Primary architecture, implementation, debugging | Extensive - all core modules |
| GitHub Copilot | VS Code | Code completion, boilerplate | Moderate - repetitive patterns |
| Claude Code CLI | Anthropic | File operations, test execution | Tool orchestration |

---

## Detailed AI Contribution Log

### 1. Requirements Analysis & Architecture Design
**AI Role**: Analyzed challenge PDF, extracted requirements, created requirement-to-implementation mapping, compared 3 architectural approaches, recommended hybrid extraction + deterministic verification.

**Human Oversight**: Validated requirement extraction against source, made final architecture decision, identified ambiguities.

### 2. Core Module Implementation

#### Event Models (`events/`)
- **AI Generated**: EventType enum (19 types), Speaker, ExtractionMethod, ExtractionOutcome, RawEvent, NormalizedEvent records
- **Human Review**: Verified event taxonomy completeness, confirmed immutable design, added Comparable for deterministic ordering

#### Event Normalizer (`events/EventNormalizer.java`)
- **AI Generated**: Initial implementation with sorting, deduplication, timestamp inference
- **Critical Bug Found**: TreeSet deduplication didn't preserve highest confidence (see below)
- **Human Fix**: Rewrote to groupBy + max confidence selection
- **Tests**: All edge cases (null timestamps, out-of-order, same-turn, repeated)

#### Ingestion Pipeline (`ingestion/`)
- **AI Generated**: ConversationTurn record, SchemaValidator (networknt), ConversationParser (streaming)
- **Human Review**: Added size limits, error handling, ParseResult statistics

#### Extraction Engine (`extraction/`)
- **AI Generated**: 
  - DeterministicRecognizer (19 regex patterns for currency, IDs, verification, distress, escalation, promises, termination)
  - LinguisticRuleEngine (negation window, conditional markers, reference vs disclosure verbs, speaker role)
  - ConfidenceAggregator (weighted combination by method reliability)
  - RuleBasedClassifier (composite interface)
  - ExtractionEngine (per-call state, sequential processing)
- **Human Review**: 
  - Tuned confidence thresholds (0.85/0.50)
  - Verified negation/conditional logic against linguistic examples
  - Added customer self-disclosure exemption

#### Policy Configuration (`policies/`)
- **AI Generated**: PolicyConfig (@ConfigurationProperties), PolicyRegistry (validation + compilation)
- **Human Review**: All defaults match challenge examples, environment variable overrides

#### Verification Engine (`verification/`)
- **AI Generated**: 
  - VerificationResult (COMPLIANT/VIOLATION/UNCERTAIN/UNRESOLVED)
  - ObligationTracker (immutable, copy-on-write per-call state)
  - 5 InvariantVerifiers with formal temporal logic semantics
  - VerificationEngine (orchestrates verifiers, manages trackers)
- **Human Review**: 
  - Verified invariant formalizations match challenge requirements
  - Confirmed same-turn ordering, uncertainty propagation
  - Added UnresolvedObligationVerifier as catch-all

#### Audit Ledger (`audit/`)
- **AI Generated**: 
  - AuditEntry (hash-chained with SHA-256)
  - AuditLedger (single-writer, blocking queue, periodic checkpoints)
  - CheckpointSigner (HMAC-SHA256)
  - LedgerVerifier (chain + checkpoint validation)
  - EvidencePacket (structured violation evidence)
- **Human Review**: 
  - Documented threat model (detects truncation/modification, not tail deletion)
  - Key management via environment variable
  - Verification tests for tampering detection

#### Adversarial Framework (`adversarial/`)
- **AI Generated**: 
  - ConversationTemplate + Generator (parameterized)
  - 6 MutationOperators: Negation, Reorder, Dropout, Substitution, ConditionalWrap, ASRNoise
  - Metrics (precision/recall/F1 per event & invariant)
  - HeldOutEvaluator (directory-based evaluation)
- **Human Review**: 
  - Verified mutations produce semantically meaningful variations
  - Confirmed property tests cover all 5 invariants

#### Application Layer (`application/`)
- **AI Generated**: DemoRunner (processes all samples), AuditCLI (batch CLI)
- **Human Review**: Output formatting, exit codes, audit verification

### 3. Testing Implementation

#### Unit Tests (20+ test classes)
- **AI Generated**: Test cases for each module, edge cases, parameterized tests
- **Human Review**: Added missing assertions, verified test independence

#### Property-Based Tests (`VerificationPropertyTest.java`)
- **AI Generated**: jqwik properties for all 5 invariants + determinism
- **Human Review**: Validated generators produce meaningful sequences, properties correctly formalized

#### Integration Tests (`FullPipelineTest.java`)
- **AI Generated**: End-to-end tests for compliant, violations, distress, promises
- **Human Review**: Added audit ledger integration test

#### Adversarial Tests (`AdversarialTest.java`)
- **AI Generated**: Tests for each mutation operator
- **Human Review**: Verified mutations don't crash pipeline

### 4. Build & Deployment

#### Maven Configuration (`pom.xml`)
- **AI Generated**: All versions pinned, enforcer plugin, surefire/failsafe, shade plugin
- **Human Review**: Verified dependency convergence, Java 21 compatibility

#### Docker (`Dockerfile`, `compose.yaml`)
- **AI Generated**: Multi-stage build with pinned base image digests
- **Human Review**: Non-root user, JVM tuning, volume mounts for audit output

#### Maven Wrapper (`.mvn/wrapper/`)
- **AI Generated**: mvnw/mvnw.cmd with checksum verification
- **Human Review**: Verified SHA-256 for Maven 3.9.6 wrapper

---

## Critical AI-Generated Issues & Fixes

### Issue 1: EventNormalizer Deduplication Bug
**Date**: During implementation  
**AI Output**: Used TreeSet with comparator excluding confidence  
**Impact**: Higher-confidence events lost during deduplication  
**Detection**: Human code review during test writing  
**Fix**: Changed to groupBy + max confidence  
**Verification**: Added `deduplicatesSameEventKeepingHighestConfidence` test  

### Issue 2: VerificationEngine Tracker Threading
**Date**: During verification engine implementation  
**AI Output**: Each verifier received original tracker, not updated state  
**Impact**: Later verifiers didn't see state changes from earlier verifiers  
**Detection**: Integration test showed missed violations  
**Fix**: Added `applyEventToTracker` to thread state through all verifiers  
**Verification**: All integration tests pass  

### Issue 3: LinguisticRuleEngine Reference vs Disclosure
**Date**: During extraction implementation  
**AI Output**: Treated all agent mentions of account info as disclosure  
**Impact**: False positives on "you mentioned your balance is X"  
**Detection**: Manual testing with ambiguous samples  
**Fix**: Added reference verb detection, separate ACCOUNT_INFO_REFERENCED event  
**Verification**: Ambiguous sample "you mentioned that your balance is ₹50,000" correctly classified as REFERENCED  

### Issue 4: Distress Escalation Deadline Logic
**Date**: During DistressEscalationVerifier implementation  
**AI Output**: Checked deadline only at termination  
**Impact**: Missed violations during conversation if deadline passed mid-call  
**Detection**: Property test for deadline exceedance during conversation  
**Fix**: Added `hasOverdueDistressObligation` check in `processEvent`  
**Verification**: Property test `distressWithoutEscalationTriggersDE` passes  

### Issue 5: Confidence Threshold Configuration
**Date**: During integration testing  
**AI Output**: Hardcoded thresholds in multiple classes  
**Impact**: Inconsistent thresholds, not configurable  
**Detection**: Configuration review  
**Fix**: Centralized in PolicyConfig, injected into EventNormalizer and ExtractionEngine  
**Verification**: PolicyRegistryTest validates threshold ordering  

### Issue 6: Audit Ledger HMAC Key Handling
**Date**: During audit implementation  
**AI Output**: Used placeholder key in CheckpointSigner  
**Impact**: Checkpoint verification would fail with real keys  
**Detection**: LedgerVerifier test with mismatched keys  
**Fix**: Pass hmacKey through constructor, read from PolicyConfig/env var  
**Verification**: CheckpointSigner.verifyCheckpoint works with correct key  

---

## Human Decision Points (Non-AI)

1. **Architecture Selection**: Chose hybrid extraction + deterministic verification after AI presented 3 options
2. **Invariant Selection**: Selected 5 invariants based on challenge examples, not AI suggestion
3. **Threshold Values**: Set 0.85/0.50 confidence thresholds based on empirical tuning
4. **Deadline Value**: Set 30s distress escalation deadline (configurable)
5. **Tech Stack**: Mandated Java 21 + Spring Boot per challenge requirements
6. **Test Coverage Targets**: Decided >90% unit, 10+ properties, full integration
7. **Documentation Structure**: Followed SUBMISSION.md schema exactly

---

## Verification of AI Outputs

All AI-generated code was:
1. **Reviewed line-by-line** before commit
2. **Tested** with unit, property, and integration tests
3. **Executed** in clean build (`./mvnw clean verify`)
4. **Validated** against sample datasets
5. **Benchmarked** for performance

---

## Declaration

I confirm that:
- All AI-generated code was reviewed, understood, and validated by me
- Critical bugs introduced by AI were identified and fixed by me
- Architectural decisions were made by me with AI as advisor
- The final system represents my engineering judgment and can be defended in live technical discussion

**Candidate Signature**: _________________________  
**Date**: 2026-12-05