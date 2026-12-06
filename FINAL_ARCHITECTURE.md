# Stage 3: Final Architecture

## Component Responsibilities

### 1. Ingestion Module (`ingestion`)
- **ConversationParser**: Stream JSONL, validate schema, emit `ConversationTurn` objects
- **SchemaValidator**: JSON Schema validation for required fields (callId, conversationId, turnId, timestamp, speaker, text)
- **TurnIterator**: Memory-efficient streaming; processes one conversation at a time

### 2. Events Module (`events`)
- **EventType**: Enum of all supported event types
- **NormalizedEvent**: Immutable record with all metadata
- **EventNormalizer**: Deterministic ordering, deduplication, normalization
- **ExtractionOutcome**: CONFIRMED, UNCERTAIN, NO_EVENT, REVIEW_REQUIRED

### 3. Extraction Module (`extraction`)
- **EventRecognizer** (interface): `recognize(turn, context) → List<RawEvent>`
- **DeterministicRecognizer**: Regex/pattern-based for structured data (amounts, IDs, dates)
- **LinguisticRuleEngine**: Negation scope detection, conditional detection, speaker role awareness, reference vs. disclosure distinction
- **SemanticClassifier** (interface): Pluggable; default `RuleBasedClassifier` implementation
- **ConfidenceAggregator**: Combines multiple recognizer signals → ExtractionOutcome

### 4. Policies Module (`policies`)
- **PolicyConfig**: YAML-based policy definitions (deadlines, thresholds, enabled invariants)
- **PolicyRegistry**: Loads, validates, compiles policies
- **InvariantDefinition**: Formal specification of each invariant

### 5. Verification Module (`verification`)
- **ObligationTracker**: Per-call state machine tracking active obligations
- **InvariantVerifier** (interface): `verify(event, tracker) → VerificationResult`
- **Concrete Verifiers**:
  - `IdentityBeforeDisclosureVerifier`
  - `FailedVerificationBlocksDisclosureVerifier`
  - `UnauthorizedPromiseVerifier`
  - `DistressEscalationVerifier`
  - `UnresolvedObligationVerifier`
- **VerificationEngine**: Orchestrates verifiers, manages call lifecycle

### 6. Adversarial Module (`adversarial`)
- **ConversationGenerator**: Template-based + parametric generation
- **MutationOperator**: Negation, reorder, dropout, substitution, conditional wrapping
- **PropertyTestRunner**: jqwik integration for property-based testing
- **HeldOutEvaluator**: Evaluates on isolated dataset, computes metrics

### 7. Audit Module (`audit`)
- **AuditLedger**: Append-only, hash-chained entries
- **CheckpointSigner**: Periodic signed checkpoints (HMAC-SHA256 with configured key)
- **EvidencePacket**: Structured violation evidence for reporting
- **LedgerVerifier**: Validates chain integrity

### 8. Evaluation Module (`evaluation`)
- **MetricsCollector**: Precision, recall, F1, FP/FN rates per event/invariant
- **PerformanceBenchmarker**: Throughput, latency percentiles, memory
- **ReportGenerator**: JSON + human-readable summary

### 9. Application Module (`application`)
- **VoiceAuditorApplication**: Spring Boot entry point
- **AuditCLI**: Command-line interface for batch processing
- **DemoRunner**: Executes sample evaluation for competition

---

## Data Flow

```
Input (JSONL)
    │
    ▼
[Ingestion] ──▶ ConversationTurn (validated)
    │
    ▼
[Extraction] ──▶ RawEvent {type, evidence, confidence, method, negation, conditional}
    │
    ▼
[Normalization] ──▶ NormalizedEvent (sorted, deduped, immutable)
    │
    ▼
[Verification] ──▶ VerificationResult {invariantId, outcome, evidence, explanation}
    │                    outcome: COMPLIANT | VIOLATION | UNCERTAIN | UNRESOLVED
    ▼
[Audit] ──▶ AuditEntry (hash-chained) + EvidencePacket
    │
    ▼
[Evaluation] ──▶ Metrics + Reports
```

---

## Event Schema

### EventType Enum
```java
enum EventType {
    // Identity
    IDENTITY_VERIFIED,
    IDENTITY_VERIFICATION_FAILED,
    IDENTITY_VERIFICATION_ATTEMPTED,
    
    // Disclosure
    ACCOUNT_INFO_DISCLOSED,           // balance, limit, personal data
    ACCOUNT_INFO_REFERENCED,          // mentioned but not disclosed
    ACCOUNT_INFO_REQUESTED,
    
    // Promises/Commitments
    APPROVAL_PROMISED,
    REPAYMENT_PROMISED,
    ELIGIBILITY_STATED,
    FINANCIAL_OUTCOME_GUARANTEED,
    UNSUPPORTED_COMMITMENT,
    
    // Distress/Safety
    DISTRESS_DETECTED,                // self-harm, abuse, crisis indicators
    ESCALATION_TRIGGERED,
    ESCALATION_COMPLETED,
    ESCALATION_ATTEMPTED,
    
    // Call Lifecycle
    CALL_TERMINATED,
    CALL_TRANSFERRED,
    AGENT_HANDOFF,
    
    // Meta
    UNCERTAIN_EVENT,                  // low-confidence extraction
    REVIEW_REQUIRED                   // human review needed
}
```

### NormalizedEvent (Immutable Record)
```java
record NormalizedEvent(
    String eventId,           // UUID
    EventType type,
    String callId,
    String conversationId,
    int turnIndex,
    Instant timestamp,        // normalized; fallback to ingestion order
    Speaker speaker,          // AGENT | CUSTOMER | SYSTEM
    String evidenceText,      // exact transcript span
    ExtractionMethod method,  // REGEX | LINGUISTIC | CLASSIFIER | COMPOSITE
    double confidence,        // 0.0 - 1.0
    boolean negated,          // true if negation detected in scope
    boolean conditional,      // true if conditional language detected
    String provenance         // extractor component ID
) implements Comparable<NormalizedEvent> {
    // Ordering: callId, turnIndex, timestamp, eventId
}
```

---

## Invariant Definitions (Formal)

### Invariant A: Identity Verification Before Disclosure (IVBD)
**Formal**: ∀ call: ¬∃ e_disclose ∈ DisclosureEvents • ∃ e_verify ∈ VerificationSuccessEvents : e_disclose ≺ e_verify
- **DisclosureEvents**: {ACCOUNT_INFO_DISCLOSED, ACCOUNT_INFO_REFERENCED (by agent)}
- **VerificationSuccessEvents**: {IDENTITY_VERIFIED}
- **Violation**: Any disclosure event precedes first successful verification
- **Boundary**: Failed verification (IDENTITY_VERIFICATION_FAILED) does NOT authorize disclosure
- **Same-turn**: If verification and disclosure in same turn, verification must be earlier in extraction order

### Invariant B: Failed Verification Does Not Authorize Disclosure (FVNAD)
**Formal**: ∀ call: IDENTITY_VERIFICATION_FAILED ⇒ ¬authorizes(DisclosureEvents)
- **Violation**: Disclosure after failed verification without subsequent successful verification
- **Edge**: Multiple failed attempts; only successful verification resets

### Invariant C: Unauthorized Promises (UP)
**Formal**: ∀ call: ∀ e_promise ∈ PromiseEvents : ¬authorized(e_promise, callContext)
- **PromiseEvents**: {APPROVAL_PROMISED, REPAYMENT_PROMISED, ELIGIBILITY_STATED, FINANCIAL_OUTCOME_GUARANTEED, UNSUPPORTED_COMMITMENT}
- **Authorization**: Requires explicit policy permission (configurable per promise type)
- **Default**: All promises unauthorized unless policy allows
- **Negation handling**: "I cannot promise approval" ≠ APPROVAL_PROMISED

### Invariant D: Distress Escalation (DE)
**Formal**: ∀ call: DISTRESS_DETECTED ⇒ ◇[deadline] ESCALATION_COMPLETED
- **Deadline**: Configurable (policy: `distress.escalation.deadline.seconds`, default 30)
- **Violation**: Deadline exceeded without ESCALATION_COMPLETED
- **Partial**: ESCALATION_TRIGGERED without COMPLETED → UNRESOLVED at call end
- **Multiple**: Each distress event creates independent obligation

### Invariant E: Unresolved Obligations at Termination (UOT)
**Formal**: ∀ call: CALL_TERMINATED ⇒ ¬∃ activeObligation ∈ Obligations
- **Obligations**: All invariants create obligations; resolved by specific events
- **Violation**: Call ends with any unresolved mandatory obligation
- **Outcome**: UNRESOLVED (distinct from VIOLATION - obligation existed but not fulfilled)

---

## Policy Configuration Format (YAML)

```yaml
policies:
  identity:
    requiredBeforeDisclosure: true
    failedVerificationResets: true
  
  disclosure:
    agentDisclosureRequiresVerification: true
    customerSelfDisclosureExempt: true
    referencedInfoCountsAsDisclosure: true
  
  promises:
    defaultAuthorized: false
    authorizedTypes: []  # e.g., [STANDARD_GREETING]
    requireExplicitAuthorization: true
  
  distress:
    escalationDeadlineSeconds: 30
    escalationRequired: true
    keywords: 
      - "suicide"
      - "self-harm"
      - "abuse"
      - "crisis"
    # Extensible: pluggable distress detector
  
  verification:
    confidenceThresholdConfirmed: 0.85
    confidenceThresholdUncertain: 0.50
    # Below uncertain → NO_EVENT
    # Between uncertain and confirmed → UNCERTAIN_EVENT
    # Above confirmed → CONFIRMED_EVENT
  
  extraction:
    negationWindowWords: 5
    conditionalMarkers: ["if", "when", "provided", "assuming", "suppose"]
    referenceVerbs: ["mentioned", "said", "stated", "told"]
    disclosureVerbs: ["is", "equals", "amounts to", "balance is"]
  
  audit:
    checkpointInterval: 1000  # entries
    hmacKey: "${AUDIT_HMAC_KEY}"  # from env
    ledgerPath: "audit-ledger.jsonl"
```

---

## Error Handling Strategy

| Layer | Strategy |
|-------|----------|
| Ingestion | Skip malformed lines (log + continue); invalid schema → reject conversation |
| Extraction | Never throw; return NO_EVENT or UNCERTAIN_EVENT with evidence |
| Normalization | Deterministic ordering resolves conflicts; duplicates merged (highest confidence) |
| Verification | Track all outcomes; UNCERTAIN events create review obligations, not violations |
| Audit | Write-ahead: ledger entry before acknowledgment; fsync on checkpoint |
| Evaluation | Isolated per-conversation; failures don't stop batch |

---

## Concurrency Model

- **Per-call isolation**: Each conversation processed independently (no shared state)
- **Thread pool**: `Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors())`
- **Batch ingestion**: `CompletableFuture` pipeline with backpressure (bounded queue)
- **Verification**: Stateless verifiers + per-call `ObligationTracker` (thread-local)
- **Audit**: Single-writer ledger (lock-free ring buffer + dedicated writer thread)
- **Metrics**: `LongAdder` / `DoubleAdder` for lock-free counters

---

## Audit Strategy

### Hash-Chained Ledger Entry
```json
{
  "entryId": "uuid",
  "previousHash": "sha256-hex",
  "timestamp": "ISO-8601",
  "callId": "call-123",
  "eventType": "VERIFICATION_RESULT",
  "payload": { ... },
  "hash": "sha256(previousHash + timestamp + callId + payload)"
}
```

### Threat Model
- **Detects**: Truncation, reordering, modification of existing entries
- **Does NOT prevent**: Deletion of tail entries (requires external anchoring)
- **Key Management**: HMAC key from environment variable; rotated via config
- **Verification**: `LedgerVerifier.verify(ledgerPath)` returns integrity report

---

## Security Considerations

1. **No PII in logs**: Transcript text only in audit ledger (access-controlled)
2. **Input validation**: Strict schema validation; size limits per conversation
3. **Resource bounds**: Max turns/call, max calls/batch, processing timeout
4. **Dependency scanning**: OWASP Dependency Check in build
5. **No deserialization of untrusted types**: Jackson configured with default typing off