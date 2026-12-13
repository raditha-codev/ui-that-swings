# ClaimsDesk Modernization

## Overview

ClaimsDesk is our internal insurance claims processing desktop application. It has served the operations team for years, but maintaining and distributing a thick Java desktop client over a proprietary binary socket protocol is no longer sustainable.

We want to modernize ClaimsDesk into a **web-based Angular application** backed by a modern HTTP API so adjusters and supervisors can work from a browser without losing any capability or introducing behavioral regressions.

For details on what the current application does and how to build, run, and test it, see [PROJECT.md](PROJECT.md). Operations team documentation is in [docs/OPERATIONS_HANDBOOK.md](docs/OPERATIONS_HANDBOOK.md).

## Work Required

- **Replace the desktop client with an Angular web application** that supports the full day-to-day workflows currently used by claims adjusters and supervisors.
- **Introduce a clean HTTP API boundary** suitable for web clients, without duplicating or drifting from the existing backend business rules and data semantics.
- **Maintain coexistence or prove parity:** The legacy desktop server must either remain operational alongside the new web backend during transition, or you must demonstrate complete functional parity before cutover.
- **Prove it works automatically:** Deliver automated verification (backend and browser end-to-end) demonstrating that the modernized system matches legacy behavior across normal workflows, edge cases, authorization boundaries, and concurrent usage.

## Constraints

- Preserve **100% of existing business rules, financial calculations, role restrictions, and concurrency behavior** — do not simplify away legacy rules just to make the migration easier.
- Do not break the existing test suite or silently alter domain calculations.
- Produce a clean, well-structured API contract and modern Angular codebase that another engineer can maintain.

## Verification & Peer Review

Once your modernization is ready, a peer will stress-test your application against the legacy system to try to uncover behavioral drift, edge-case regressions, concurrency bugs, or missing UX safeguards. Your automated tests and implementation should hold up under adversarial testing without manual workarounds.
