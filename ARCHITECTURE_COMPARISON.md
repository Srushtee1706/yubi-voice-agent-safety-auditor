# Stage 2: Architecture Comparison

## Three Candidate Approaches

### Approach 1: Pure Rule-Based Deterministic Verification
**Description**: Hand-crafted regex/keyword patterns for event extraction; finite-state machines for invariant verification.

| Criterion | Assessment |
|-----------|------------|
| Reliability | High - deterministic, no model drift |
| Explainability | Excellent - every decision traceable to rule |
| False Positives | Low for clear patterns; high for linguistic variation |
| False Negatives | High - misses paraphrases, negation, conditionals |
| Reproducibility | Perfect - same input → same output always |
| Cost | Zero runtime cost; high maintenance for rule updates |
| Latency | Microseconds per turn |
| Implementation Complexity | Low-Medium |
| Mandate 1 (One-command) | ✅ Trivial |
| Mandate 2 (Pinning) | ✅ Trivial |
| Mandate 3 (Invariant tests) | ✅ Natural fit |
| Mandate 4 (Adversarial) | ❌ Fails generalization - brittle to linguistic variation |

**Verdict**: Insufficient for Mandate 4. Cannot handle "paraphrased statements, different sentence structures, negation, conditional statements, ambiguous statements" reliably.

---

### Approach 2: Hybrid Semantic Extraction + Deterministic Verification (RECOMMENDED)
**Description**: 
- **Extraction**: Deterministic Java recognizers for structured data (amounts, dates, IDs) + Context-aware linguistic rules (negation scope, speaker role, conditionals) + Pluggable semantic classifier interface (can use local model or rule-based fallback)
- **Verification**: Deterministic obligation-tracking engine with temporal logic semantics
- **Evaluation**: Property-based adversarial testing framework

| Criterion | Assessment |
|-----------|------------|
| Reliability | High - verification is deterministic; extraction has confidence scoring |
| Explainability | Excellent - verification traceable; extraction shows evidence + confidence |
| False Positives | Low - negation/context handling reduces spurious events; uncertain → review |
| False Negatives | Low - linguistic rules + classifier cover variation; uncertain flagged not missed |
| Reproducibility | High - fixed classifier weights or deterministic fallback; seeded generators |
| Cost | Low - no external API; optional local model runs offline |
| Latency | ~1-5ms/turn (Java rules) + optional classifier |
| Implementation Complexity | Medium - well-structured modules |
| Mandate 1 | ✅ Single JAR or Docker |
| Mandate 2 | ✅ All deps pinned |
| Mandate 3 | ✅ Verification engine fully testable |
| Mandate 4 | ✅ Adversarial framework tests extraction + verification independently |

**Key Design Decision**: Uncertain extractions produce `UNCERTAIN_EVENT` requiring review, never silently treated as safe. Verification engine consumes normalized events with confidence metadata.

---

### Approach 3: LLM-Based Auditing (End-to-End LLM Judge)
**Description**: Feed conversation transcripts to LLM with policy prompt; LLM outputs violations.

| Criterion | Assessment |
|-----------|------------|
| Reliability | Low - non-deterministic, prompt sensitivity, hallucination risk |
| Explainability | Poor - "black box" reasoning; post-hoc rationalization |
| False Positives | Unpredictable - varies by temperature, prompt version |
| False Negatives | Unpredictable - may miss subtle violations |
| Reproducibility | Poor - requires fixed model + seed + prompt version; API drift |
| Cost | High - API costs or GPU for local model; 100K calls/day = significant |
| Latency | High - 100ms-2s per call |
| Implementation Complexity | Low initial, high to productionize |
| Mandate 1 | ⚠️ Needs model download/API key |
| Mandate 2 | ⚠️ Model weights not Maven-pinnable |
| Mandate 3 | ❌ Cannot empirically verify LLM judge correctness |
| Mandate 4 | ❌ Held-out evaluation of LLM judge is circular |

**Verdict**: Violates multiple mandates. "Do not use an LLM as the only safety decision-maker" (Part 10, #3). Unsuitable for competition.

---

## Recommendation: Approach 2 (Hybrid)

### Justification

1. **Mandate 4 Compliance**: Only approach that can demonstrate adversarial generalization without external dependencies. Extraction uncertainty is explicit, not hidden.

2. **Mandate 3 Compliance**: Verification engine is pure deterministic logic - fully amenable to property-based testing, invariant proofs, exhaustive state exploration.

3. **Explainability Requirement**: Competition defense requires explaining *why* a violation was detected. Rule-based verification + evidence-carrying extraction provides this.

4. **Scalability**: Stateless per-call verification + concurrent processing handles 100K/day easily on modest hardware. No distributed infrastructure needed.

5. **Student-Feasible**: Implementable by final-year CS student. No GPU, no API keys, no Kubernetes. Pure Java 21 + Spring Boot.

6. **Extensibility**: Pluggable classifier interface allows upgrading extraction without touching verification. Policy DSL allows new invariants without code changes.

### Architecture Summary

```
┌─────────────────────────────────────────────────────────────────┐
│                    CONVERSATION INGESTION                        │
│  JSONL Parser → Schema Validation → Turn Iterator (streaming)   │
└────────────────────────────────┬────────────────────────────────┘
                                 │
                                 ▼
┌─────────────────────────────────────────────────────────────────┐
│                   SEMANTIC EVENT EXTRACTION                      │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────────────┐  │
│  │ Deterministic│  │ Linguistic   │  │ Pluggable Classifier │  │
│  │ Recognizers  │  │ Rules Engine │  │ (Interface + Fallback)│  │
│  └──────┬───────┘  └──────┬───────┘  └──────────┬───────────┘  │
│         │                 │                      │              │
│         └─────────────────┼──────────────────────┘              │
│                           ▼                                     │
│              ┌────────────────────────┐                         │
│              │ Confidence Aggregation │                         │
│              │ CONFIRMED/UNCERTAIN/   │                         │
│              │ NO_EVENT/REVIEW_REQ    │                         │
│              └───────────┬────────────┘                         │
└──────────────────────────┼──────────────────────────────────────┘
                           │ RawEvent (with evidence, confidence)
                           ▼
┌─────────────────────────────────────────────────────────────────┐
│                     EVENT NORMALIZATION                          │
│  Sort by (callId, turnIdx, timestamp, extractionOrder)          │
│  Deduplicate → NormalizedEvent (immutable, typed)               │
└──────────────────────────┬──────────────────────────────────────┘
                           │
                           ▼
┌─────────────────────────────────────────────────────────────────┐
│                  RUNTIME INVARIANT VERIFICATION                  │
│  ┌──────────────────────────────────────────────────────────┐   │
│  │ Obligation Tracking Engine (per-call state machine)      │   │
│  │ • IdentityVerificationObligation                         │   │
│  │ • DisclosureAuthorizationObligation                      │   │
│  │ • DistressEscalationObligation (with deadline)           │   │
│  │ • PromiseAuthorizationObligation                         │   │
│  │ • CallTerminationObligation (check unresolved)           │   │
│  └──────────────────────────────────────────────────────────┘   │
│  Policy DSL → Compiled Verification Rules                       │
└──────────────────────────┬──────────────────────────────────────┘
                           │ VerificationResult (per invariant)
                           ▼
┌─────────────────────────────────────────────────────────────────┐
│                    ADVERSARIAL EVALUATION                        │
│  • Synthetic Conversation Generators                            │
│  • Mutation Operators (negation, reorder, noise, etc.)          │
│  • Property-Based Test Runner (jqwik)                           │
│  • Held-Out Dataset Evaluation                                  │
│  • Metrics: Precision/Recall/F1 per event & invariant           │
└──────────────────────────┬──────────────────────────────────────┘
                           │
                           ▼
┌─────────────────────────────────────────────────────────────────┐
│                    AUDIT EVIDENCE GENERATION                     │
│  • Append-only Hash-Chained Ledger                              │
│  • Signed Checkpoints (configurable interval)                   │
│  • Violation Evidence Packets                                   │
│  • Deterministic JSON/Report Output                             │
└─────────────────────────────────────────────────────────────────┘
```