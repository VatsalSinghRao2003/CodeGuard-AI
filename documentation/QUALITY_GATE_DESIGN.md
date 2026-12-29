# Quality Gate Design

Quality gates convert raw findings into deterministic merge/release decisions driven by versioned `quality_policies` records.

## Default Policy Thresholds (`V1__initial_schema.sql`)

| Setting | Default | Description |
| --- | --- | --- |
| `max_critical_findings` | `0` | Maximum allowed critical findings |
| `max_high_findings` | `3` | Maximum allowed high findings |
| `max_medium_findings` | `25` | Maximum allowed medium findings |
| `block_on_secrets` | `true` | Immediately trigger blocking when secrets are detected |
| `block_on_breaking_api` | `true` | Trigger blocking on detected breaking API changes |
| `allow_ai_only_blocking` | `false` | Prevent unverified AI-only findings from blocking merges |

## Severity Actions

| Severity | Default Action |
| --- | --- |
| `CRITICAL` | `BLOCK` |
| `HIGH` | `REQUIRE_HUMAN_APPROVAL` |
| `MEDIUM` | `WARN` |
| `LOW` | `PASS` |

## Evaluation Order

1. Check hard-stop rules (`block_on_secrets`, `block_on_breaking_api`).
2. Filter eligible findings (exclude AI-only findings from blocking decisions when `allow_ai_only_blocking = false`).
3. Compare counts against `max_critical_findings`, `max_high_findings`, and `max_medium_findings`.
4. Emit the strictest triggered decision (`BLOCK` > `REQUIRE_HUMAN_APPROVAL` > `WARN` > `PASS`) along with a human-readable `quality_gate_reason` and the evaluated `policy_version`.

## Auditability

Each completed review snapshots `quality_gate_decision`, `quality_gate_reason`, and `policy_version` on the `reviews` table so historical decisions remain reproducible even after a policy is updated.
