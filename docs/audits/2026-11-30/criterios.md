# Review standard for the existing port

This standard applies to auditing already implemented software and its documented claims, not to proposals for new functionality.

## Accuracy

Every current claim must match the code. Identify historical documentation as such. For a previously reported fix, check the property claimed to be fixed, not merely the presence of a name or guard. Distinguish claimed compatibility from a successful build or tested execution.

## Operation and failures

Review ownership and shutdown order for libobs, UI, source references, threads, locks, EGL, JNI, and MediaCodec. Check error and retry paths, scene/profile persistence, and whether controls correspond to actual actions. A shutdown boolean does not replace waits or a protocol that guarantees object lifetime.

## Trust and resources

Check authentication and authorization on accessible interfaces, file/URL validation, resource release, and memory/queue limits. Do not report generic warnings or demand security changes without a concrete path and consequence.

## Simplicity and reproducibility

Look for reuse of existing mechanisms before proposing new engines or abstractions. Distinguish complexity needed for two frontends from duplication with observable divergence. Verify that patches, manifests, and commands can reproduce the current changes; do not modify or reset existing trees to test this.

## Evidence and classification

- Blocker: prevents reliance on an essential claim or exposes data loss, invalid execution, or a serious failure in an identified flow. This is not automatically equivalent to a production P0; state the impact and conditions.
- Major: significant defect, unresolved concrete risk, or gap that prevents verification of important behavior.
- Nit: a minor improvement in clarity or maintainability without a demonstrated operational failure.

Each finding must cite the file/symbol and lines, causal chain, consequence, recommendation, and verification limits. Prefer a few substantial findings; do not invent incidents, improvement percentages, or requirements for new features. Also report disproven candidates when that helps prevent repeated false positives. Reviewers must not write files or run builds; return the report to the orchestrator.
