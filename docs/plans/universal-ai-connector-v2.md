# Adidi Universal AI Connector V2 Roadmap

## Status

- Repository stage: P0-P7 are completed; P8 is paused with P8-A through P8-D authoritative, the unsigned `0.1.0-alpha.0.p8.1` SwiftPM prerelease publicly available with hosted-consumer proof, and Maven credentialed acceptance pending; P9 remains not started
- Current implementation: the accepted P1 host baseline, P2 canonical-contract baseline, completed P3 provider-neutral transport foundation, completed P4 OpenAI Responses adapter, completed P5 Anthropic adapter, completed P6 direct OpenRouter and generic OpenAI-compatible adapters, completed P7 Gateway validation, and the accepted P8-A iOS, P8-B Android, and P8-C Kotlin/JVM console and Compose desktop implementations
- Active requested work package: **P10-A multimodal contract and safety closeout** under [multimodal inputs](multimodal-inputs.md). On November 5, 2026 the owner explicitly selected sequential image/audio delivery, including testing and guarded merge, before on-device integration. This reprioritizes P10 ahead of unfinished P8/P9; it does not complete them. P8 distribution remains paused pending private Maven owner input and its remaining acceptance. P11/P12 remain inactive; complete P10 before activating P11. Only P10 is `In progress`.
- Approved release scope (November 2, 2026): `0.1.0-alpha.0.p8.1` for public Maven Central and GitHub-hosted SwiftPM, with unsigned iOS XCFrameworks; desktop publication is deferred from this libraries-first prerelease and remains required for P8 completion. The later release-completion instruction authorizes routine repository/release steps; private credential entry and sensitive transmissions retain their specific secure handoffs.
- P8-C closeout authority: the API-only acceptance decision and revision-bound Windows/macOS/Ubuntu evidence are recorded in [the closeout record](../verification/p8c-api-acceptance.md); completion becomes authoritative after the documentation closing head passes full verification, independent review, required CI, guarded merge, and resulting-main verification, recorded in the closing PR brief
- P8-B closeout authority: the Android completion proposed in PR #75 becomes authoritative only after exact-head full/live and emulator acceptance, independent review, required CI, guarded merge, and resulting-main verification; the PR brief owns the closing SHA and evidence
- Accepted Apple surface: PR [#9](https://github.com/maneesh888/universal-ai-connector/pull/9) passed local full verification, independent exact-head review, and exact-head GitHub Actions run [29826390650](https://github.com/maneesh888/universal-ai-connector/actions/runs/29826390650), then merged July 21, 2026
- P1 completion evidence: closing head `fdf33e5d197f13f5ab32f23cfc290ad263451946` passed the complete local gate and independent review; exact-head run [29991895652](https://github.com/maneesh888/universal-ai-connector/actions/runs/29991895652) passed; PR [#12](https://github.com/maneesh888/universal-ai-connector/pull/12) merged July 23, 2026; and resulting `main` run [29993494307](https://github.com/maneesh888/universal-ai-connector/actions/runs/29993494307) passed
- P2 completion: ADRs 0001-0007 and P2-D readiness are accepted; P2-E through P2-J delivered canonical Kotlin and Swift host contracts, 21 authoritative schemas, 173 fixture documents, deterministic host verification, and atomic closeout evidence in the milestone-closing pull request
- P2 closeout authority: the transition in this milestone-closing candidate is accepted only after exact-head review and required checks pass, the pull request merges, and the resulting `main` workflow is inspected; those self-referential identifiers belong in the pull-request brief
- P3 completion: P3-A through P3-E delivered injectable Ktor transport, URL/header/timeout policy, bounded SSE and response metadata, immutable per-client provider registration, transport-bound adapter construction, cancellation/cleanup integration, and authoritative terminal arbitration through deterministic tests and existing host consumers
- P3 closeout authority: the transition in this milestone-closing candidate is accepted only after the full local gate, exact-head review and required checks, guarded merge, and resulting `main` workflow inspection pass; those self-referential identifiers belong in the pull-request brief
- P4 completion: P4-A through P4-E delivered the internal OpenAI Responses adapter, provider-neutral host configuration and credential supply, bounded non-streaming and structured translation, canonical errors and capabilities, incremental streaming, active cancellation, concurrent lifecycle and close-race coverage, fail-closed local live proof, and automated secret and package-boundary audits
- P4 closeout authority: the transition in this milestone-closing candidate is accepted only after the complete deterministic and live exact-head gates, exact-head ordinary CI and secretless live-policy status, independent review, guarded merge, and resulting `main` workflow inspection pass; those self-referential identifiers belong in the pull-request brief
- P5-A completion: activated P5 and recorded the direct Messages protocol, provider-neutral credential boundary, one-file provider-specific environment convention, structured-output decision, provider-aware impact selection, exact-head pre-push routing, and secretless regressions without adding Anthropic network behavior or a live task
- P5-A completion authority: exact head `a7d6fb2833140cbcd26b6a30f603c5c226e7a800` passed deterministic and affected OpenAI live gates, ordinary CI, secretless live-policy status, and independent review; PR [#39](https://github.com/maneesh888/universal-ai-connector/pull/39) merged as `5635ec01d72e7f627a9ad62ca0f97be039fe6b96`, and resulting `main` run [31170045356](https://github.com/maneesh888/universal-ai-connector/actions/runs/31170045356) passed
- P5-B completion authority: exact head `4f05c3b36e1a91761f68e5359950d1a5669bedbf` passed deterministic and affected Anthropic live gates, ordinary CI, secretless live-policy status, and independent review; PR [#42](https://github.com/maneesh888/universal-ai-connector/pull/42) merged as `17349ba41a8888d225f503c7d1ef7082bd42d6b6`, and resulting `main` run [31214200835](https://github.com/maneesh888/universal-ai-connector/actions/runs/31214200835) passed
- P5-C completion authority: exact head `e896dcc5e1504967f4228dae16b60db040869d86` passed deterministic and affected Anthropic live gates, ordinary CI, secretless live-policy status, and independent review; PR [#48](https://github.com/maneesh888/universal-ai-connector/pull/48) merged as `e09d548513449320f648b0be31f7251e8e802342`, and resulting `main` run [31220845292](https://github.com/maneesh888/universal-ai-connector/actions/runs/31220845292) passed
- P5-D completion authority: exact head `0d0b030b72ca204baeb27163d936d788e696292c` passed deterministic and complete delivered-provider live gates, ordinary CI, secretless live-policy status, and independent review; PR [#49](https://github.com/maneesh888/universal-ai-connector/pull/49) merged as `de00a1a9bc7770ab399dd3ae9222944fb54160ae`, and resulting `main` run [31318381641](https://github.com/maneesh888/universal-ai-connector/actions/runs/31318381641) passed
- P5 completion: P5-A through P5-E delivered direct Anthropic Messages readiness, provider-neutral credential supply, bounded non-streaming and structured translation, canonical errors and capabilities, incremental streaming, cancellation, concurrent lifecycle and close-race coverage, targeted live proof, and the existing automated secret and package-boundary audits
- P5 closeout authority: exact head `d0b2a7f97bb12f075ad28e9636306b11c41424dc` passed the complete deterministic and affected Anthropic live gate, ordinary CI, secretless live-policy status, and independent review; PR [#50](https://github.com/maneesh888/universal-ai-connector/pull/50) merged as `d984631ea8de5f3f1c377ac72df155d23b6710da`, and resulting `main` run [31328462444](https://github.com/maneesh888/universal-ai-connector/actions/runs/31328462444) passed
- P6-A completion: activated P6 under the explicit August 7, 2026 sequencing decision, recorded the direct OpenRouter Chat Completions and generic compatibility boundaries, extended the one-file provider-specific input convention, and proved three-provider selection/isolation with stubs while keeping OpenAI as the only delivered live gate
- P6-A completion authority: exact head `759e7db62b9881429f0a81ba0a3a03ce4466f7e5` passed deterministic and affected OpenAI live gates, ordinary CI, secretless live-policy status, and independent review; PR [#40](https://github.com/maneesh888/universal-ai-connector/pull/40) merged as `6feabf364b1a20e0544c4583456cd7bef35bc5dc`, and resulting `main` run [31179405791](https://github.com/maneesh888/universal-ai-connector/actions/runs/31179405791) passed
- P6-B completion: delivered the internal direct OpenRouter Chat Completions registration, bounded non-streaming text request/response and usage translation, host-supplied bearer authentication, deterministic malformed/redaction/cancellation coverage, the exact-head OpenRouter live task, and real `openai,openrouter` provider selection
- P6-B completion authority: exact head `7c8bd034d9c73f7533753b0a52fbbee8413ce077` passed deterministic, OpenAI, and OpenRouter live gates, ordinary CI, secretless live-policy status, and independent review; PR [#41](https://github.com/maneesh888/universal-ai-connector/pull/41) merged as `4a69e73d96a94d76ec47c3517648fe0ef0e23be1`, and resulting `main` run [31209384740](https://github.com/maneesh888/universal-ai-connector/actions/runs/31209384740) passed
- P6-C completion: delivered the internal generic `openai-compatible` registration, conservative non-streaming Chat Completions construction and translation, safe generic errors, deterministic URL/header/unknown-field/cancellation coverage, and representative live compatibility coverage through the existing OpenRouter gate
- P6-C completion authority: exact head `a68528ad5d6ba78fff68d9cdf0c117eb1a19c86c` passed the complete deterministic and delivered-provider live gates, ordinary CI, secretless live-policy status, and independent review; PR [#52](https://github.com/maneesh888/universal-ai-connector/pull/52) merged as `999f9e3410d6a1cdb733fac9c99319002eb2cb18`, and resulting `main` run [31334952957](https://github.com/maneesh888/universal-ai-connector/actions/runs/31334952957) passed
- P6-D completion: delivered strict JSON-schema request/response revalidation, OpenRouter typed errors, fixed generic status errors, bounded request/retry metadata, conservative capability reporting, and targeted deterministic/live coverage
- P6-D completion authority: exact head `02dda3027a59a7805461de8f87a4067a0b69b090` passed the full local gate, complete delivered-provider live gates, ordinary CI, secretless live-policy status, and independent review; PR [#53](https://github.com/maneesh888/universal-ai-connector/pull/53) merged as `a6c63cf4dce4d9a1ee17795c65ce936c9cd637ab`, and resulting `main` run [31337372432](https://github.com/maneesh888/universal-ai-connector/actions/runs/31337372432) passed
- P6-E completion: delivered incremental direct and generic Chat Completions SSE translation, strict ordering and terminal handling, safe mid-stream failures, deterministic cancellation-boundary coverage, and targeted live streaming/cancellation smokes
- P6-E completion authority: exact head `dc80de7dd99a01ef833175a5780c5d5873f3de3c` passed the complete deterministic and delivered-provider live gates, ordinary CI, secretless live-policy status, and independent review; PR [#54](https://github.com/maneesh888/universal-ai-connector/pull/54) merged as `4721d4077ce51f1a4072fe11a7930c7e9ba810ac`, and resulting `main` run [31340246682](https://github.com/maneesh888/universal-ai-connector/actions/runs/31340246682) passed
- P6 completion: P6-A through P6-F delivered direct OpenRouter and conservative generic OpenAI-compatible readiness, provider-neutral credential supply, bounded non-streaming and structured translation, safe errors and metadata, conservative capabilities, incremental streaming, cancellation, cross-adapter concurrent lifecycle and close-race coverage, targeted live proof, and the existing automated secret and package-boundary audits
- P6 closeout authority: exact head `0978f3f9cbf5a62670148136affbadaec17c9508` passed the full deterministic and delivered-provider live gates, ordinary CI, secretless live-policy status, and independent review; PR [#55](https://github.com/maneesh888/universal-ai-connector/pull/55) merged as `96938e56c8d7f4d002257f2a8325de08c416380e`, and resulting `main` run [31341874748](https://github.com/maneesh888/universal-ai-connector/actions/runs/31341874748) passed
- P7-A completion: P7 was activated on August 11, 2026 after the external LLM Gateway's standard Chat Completions contract was pinned to an exact tested commit; P7-A records the conservative base-URL, authentication, request, response, structured-output, error, streaming, cancellation, and proof boundaries and adds Gateway-representative deterministic fixtures without changing runtime behavior
- P7-A completion authority: exact head `bdde3b603ec8511294209d5d382e8880b5ecce82` passed the full local gate, ordinary CI, independent review, and secretless live-policy status; PR [#57](https://github.com/maneesh888/universal-ai-connector/pull/57) merged as `052e4598e4ce6a347c2283ecadd143fc3e3057ec`, and resulting `main` run [31492933413](https://github.com/maneesh888/universal-ai-connector/actions/runs/31492933413) passed
- P7-B completion: accepts omitted non-streaming usage while keeping null, incomplete, or negative present usage malformed, preserves safe status-only Gateway error handling, adds a dedicated exact-head Gateway live task and fail-closed runner, and extends delivered live-impact routing and secretless-policy validation to the Gateway
- P7-B completion authority: exact head `4aa2134120279771871cb8b180bbf464f78a37e5` passed the full deterministic and Gateway live gates, ordinary CI, secretless live-policy status, and independent review; PR [#58](https://github.com/maneesh888/universal-ai-connector/pull/58) merged as `f93d3ed2d7eff2856f610f486fdaff85bd5c5987`, and resulting-`main` run [31527045862](https://github.com/maneesh888/universal-ai-connector/actions/runs/31527045862) passed
- P7 completion: P7-A through P7-C validate the pinned Gateway standard intersection through the existing generic adapter, including deterministic fixtures, omitted-usage compatibility, safe errors, exact-head live proof, concurrent lifecycle and cleanup, copy-paste Kotlin and Swift configuration, and existing secret/package-boundary audits
- P7 closeout authority: exact head `8d7498293178a475b72428de485eb8becf0df4be` passed the full deterministic and Gateway live gates, ordinary CI, secretless live-policy status, and independent review; PR [#59](https://github.com/maneesh888/universal-ai-connector/pull/59) merged as `ebdbaf6e1d923f5090a709602b10d9b2e553cb2e`, and resulting `main` run [31539555497](https://github.com/maneesh888/universal-ai-connector/actions/runs/31539555497) passed
- Package version target: `0.1.0-alpha.1`
- Initial host surfaces: Android, iOS, and Kotlin/JVM on Linux, Windows, and macOS
- OpenAI-compatible Gateway validation is complete. P8 is delivering live model discovery and
  exact-model connection flows sequentially, with P8-A iOS, P8-B Android, and P8-C Kotlin/JVM
  console and Compose desktop completed. Cross-platform parity is authoritative; the unsigned SwiftPM prerelease is publicly available with hosted-consumer proof while Maven credentialed acceptance remains pending. OpenKeyboard integration remains deferred.

This document is the package repository's source of truth for implementation order. Complete one work package at a time and record verification evidence before advancing. Task modes, lifecycle automation, and reporting are defined in `AGENTS.md` and `docs/DEVELOPMENT_WORKFLOW.md`.

## Product boundary

Adidi Universal AI Connector is an independent Kotlin Multiplatform package. It must not depend on OpenKeyboard, SwiftUI, App Group storage, Keychain storage, keyboard actions, keyboard prompts, or Gateway V1 DTOs.

The package owns provider-neutral public models. Provider protocols remain internal adapters. An
OpenAI-compatible Gateway uses the existing generic `openai-compatible` adapter rather than a
Gateway-specific public or internal protocol:

```text
Canonical request
    -> provider adapter
    -> provider request/response
    -> canonical response/error/stream events
```

Initial foundations:

- Kotlin Multiplatform
- kotlinx.coroutines and `Flow`
- kotlinx.serialization
- Ktor client with an injectable `HttpClient` or engine
- deterministic fake providers and Ktor `MockEngine` tests

## Host integration and platform strategy

The initial alpha optimizes for broad practical reach without maintaining every Kotlin/Native target:

| Host surface | Initial delivery | Verification expectation |
|---|---|---|
| Android | Kotlin Multiplatform Android library | Shared tests, AAR packaging, Android sample build, and P8 emulator lifecycle/live-sample proof |
| iOS | Swift façade over a device-and-simulator XCFramework | Kotlin/Native tests, Swift Package tests, SwiftUI sample builds, and P8 Simulator live-sample proof |
| Linux | Kotlin/JVM artifact | JVM tests plus P8 console and Compose desktop consumer/runtime proof on Linux |
| Windows | Kotlin/JVM artifact | JVM tests plus P8 console and Compose desktop consumer/runtime proof on Windows |
| macOS | Kotlin/JVM artifact plus the Apple delivery toolchain | JVM/Compose desktop proof and the Apple verification suite on macOS |

Native macOS ARM64 and Linux X64 may be added when a no-JVM or native-language consumer requires them. Windows Kotlin/Native, JavaScript, and Wasm remain demand-driven. A host is not described as supported merely because the compiler can produce a target: the repository must also test its public API, packaging, documented consumption path, and lifecycle behavior.

The initial JVM console remains the headless and server-oriented proof. P8 must add live model
discovery, exact selection, and connection testing to that console flow, and add one Compose
Multiplatform desktop demonstration application that runs from the same JVM code on macOS,
Windows, and Linux. Every sample retains a zero-configuration deterministic mode and makes live
mode an explicit host-configured choice. Native desktop library targets remain demand-driven; the
demonstration application consumes the Kotlin/JVM artifact.

The host-facing developer experience must converge on:

- one documented dependency path per host surface;
- one primary client entry point;
- a simple default configuration plus optional advanced injection;
- idiomatic Kotlin `suspend`/`Flow` and Swift `async`/`AsyncThrowingStream` behavior;
- stable host-native errors and cancellation;
- samples that consume package boundaries rather than internal source shortcuts;
- installation and first-use snippets kept executable by consumer smoke tests.

## Platform-complexity budget

Cross-platform delivery is a foundation cost, not a platform tax that every later feature may repay. Reuse the P1 host, packaging, sample, and CI boundaries, and keep later behavior behind the shared contracts unless a milestone explicitly changes those contracts.

| Milestones | Expected platform cost | Allowed host-surface change |
|---|---|---|
| P1 | High, one-time foundation | Establish targets, package boundaries, thin samples, lifecycle behavior, and the deterministic host matrix |
| P2-P3 | Controlled contract stabilization | Finalize canonical models, the primary client contract, construction, transport injection, ownership, and cleanup without adding host targets or provider-specific host APIs |
| P4-P7 | Low | Implement provider adapters, then validate an OpenAI-compatible Gateway through the existing generic adapter; reuse the stable Kotlin and Swift entry points and existing samples |
| P8 | High, phased host and distribution work | Deliver sample-host live workflows sequentially for iOS, Android, Kotlin/JVM console, and Compose desktop, prove parity, then add publication, released-artifact consumers, signing, and checksums without duplicating connector behavior per host |
| P9 | Verification and hardening | Exercise the complete matrix and fix defects; do not introduce a new platform surface as incidental release work |

Apply these guardrails to every future work package:

- Do not add another host target, sample, or CI lane without an approved consumer requirement and an explicit maintenance-cost decision.
- During P2-P3, change the supported Kotlin or Swift façade only when the canonical contract, construction, or lifecycle requires it. After P3 acceptance, keep those host entry points stable through P7 except for an approved compatibility, correctness, or security fix.
- P4-P7 must not add per-provider Swift, Android, or JVM implementations, DTOs, controls, or lifecycle paths. Provider differences stay behind canonical shared contracts and internal adapter modules. P7 must not add a Gateway-specific adapter when the existing generic OpenAI-compatible boundary is sufficient.
- Keep the Android, iOS, and JVM samples as stable contract consumers. Update all samples only when
  an approved canonical host behavior changes, not merely because another provider adapter is
  added. P8-A through P8-D explicitly sequence host-owned model discovery and exact-model
  connection flows over the already-delivered public contracts; they do not authorize
  package-owned UI, credential storage, or provider/Gateway administration.
- Use affected-module and targeted host tests during implementation. Run the repository's mandatory quick gate at commit time and the complete supported platform matrix at push, pull-request, and release gates rather than repeatedly in the inner edit loop. The trusted reader-only prose exception in `docs/DEVELOPMENT_WORKFLOW.md` may select hygiene; plans, policy, source, configuration, dependencies, and mixed changes retain the normal gates.
- If a proposed P3-P7 feature materially requires changes across the shared API, Swift façade, Android/JVM host API, all samples, packaging scripts, and CI lanes, pause implementation. Record the cross-platform reason in an ADR or scoped plan decision and either correct the abstraction or explicitly approve the wider platform cost before proceeding.
- Do not reintroduce the retired POC Swift or callback surfaces. Later milestones extend the single product-facing Kotlin client and Swift façade established by P1.

## Live provider and gateway verification gate

Keep normal commits, deterministic suites, pull-request CI, and GitHub Actions secretless. Beginning with P4, any change that can affect live provider or Gateway behavior must also pass the affected live suite locally before the initial pull request is created and before every later push that updates that pull request. The pre-push hook applies this only when the candidate differs from the base in a path classified by `scripts/live-impact.sh`. This includes later changes to the shared P3 transport, authentication, streaming, retry, error-mapping, or log-redaction paths after a live adapter exists.

P4 must introduce a separate `./scripts/check-live.sh` entry point before its first adapter pull request. The live gate must:

- read credentials only from the developer's process environment or an OS-backed credential store; any optional local env file must be ignored by Git and accompanied only by a value-free example;
- use dedicated, revocable, low-quota test credentials and never print credentials, authorization headers, full request bodies containing sensitive input, or unredacted provider responses;
- run the deterministic adapter suite first, then the smallest live response, streaming, error, and cancellation smoke tests needed for the affected provider or Gateway;
- bind its evidence to the exact commit SHA and record the command, provider or Gateway target, model or test fixture, execution date, result, and proof boundaries in the pull-request review brief; and
- treat a missing credential, unavailable provider, rate limit, or failed assertion as a blocked pull-request creation or update for affected live behavior, not as a skipped success.

Any head change invalidates earlier local live evidence and requires the affected live suite to run again before the updated head is pushed. Documentation-only and unrelated deterministic changes do not require live credentials.

After the draft pull request is created, a separate secretless workflow must classify the exact head and enforce retention of the matching local-live result in the pull-request body. The stable status targets the credential-free `live-policy` Environment and is a mandatory readiness and merge condition; its deployment completes automatically after the evidence assertions pass. An affected PR records `Local live verification: passed`, the exact head SHA, `No credential or provider response body retained.`, and `Trust boundary: local execution is contributor-attested; GitHub verifies retained exact-head evidence only.` Any head change invalidates that evidence. GitHub does not rerun provider tests, receive a provider credential, or independently prove local execution. The protected `live-provider` Environment and reviewer protection remain reserved but unused by this local-only policy. Never expose secrets to fork pull requests or use `pull_request_target`. The ordinary `ci.yml` workflow remains read-only and secretless.

## Milestones

| ID | Work package | Status | Evidence |
|---|---|---|---|
| P0 | iOS-Kotlin interoperability POC | Completed | 6 Kotlin tests, 8 Swift tests, XCFramework and sample build passed July 17, 2026 |
| P1 | Cross-platform package and client-sample baseline | Completed | Product Kotlin API, JVM console, Android app, and Apple façade/sample accepted; closing head `fdf33e5d197f13f5ab32f23cfc290ad263451946` passed local verification, independent review, exact-head run 29991895652, PR #12 merge, and resulting `main` run 29993494307 |
| P2 | Canonical core and JSON contracts | Completed | Provider-neutral Kotlin and Swift host contracts, 21 authoritative schemas, 173 fixture documents, deterministic compatibility checks, and host consumers; exact-head closeout evidence belongs in the milestone-closing pull-request brief |
| P3 | HTTP transport and provider registry | Completed | Provider-neutral transport, policy, SSE/metadata, registry, and integrated lifecycle behavior accepted through deterministic tests and existing host consumers; exact-head closeout evidence belongs in the milestone-closing pull-request brief |
| P4 | OpenAI Responses adapter | Completed | Internal Responses request, response, structured-output, error, capability, streaming, cancellation, lifecycle, secret-safety, live-evidence, and package-boundary behavior; exact-head closeout evidence belongs in the milestone-closing pull-request brief |
| P5 | Anthropic adapter | Completed | Internal Messages request, response, structured-output, error, capability, streaming, cancellation, lifecycle, secret-safety, live-evidence, and package-boundary behavior; exact-head closeout evidence belongs in the milestone-closing pull-request brief |
| P6 | OpenRouter and OpenAI-compatible adapters | Completed | Internal direct and generic Chat Completions request, response, structured-output, error, capability, streaming, cancellation, lifecycle, secret-safety, live-evidence, and package-boundary behavior; exact-head closeout evidence belongs in the milestone-closing pull-request brief |
| P7 | OpenAI-compatible Gateway validation | Completed | P7-A through P7-C are authoritative; PR #59 closed the lifecycle and acceptance milestone; see `openai-compatible-gateway-validation.md` |
| P8 | Production distribution and host integration | Paused | P8-A iOS is accepted through PR #69; P8-B Android closeout is recorded in PR #75; P8-C is complete under the API-only acceptance decision, using revision-bound Windows PR #77 and macOS/Ubuntu evidence plus successful PR #77 resulting-main CI; see [P8-C acceptance](../verification/p8c-api-acceptance.md); P8-D parity is authoritative through PR #88 and successful resulting-main CI; the unsigned `0.1.0-alpha.0.p8.1` SwiftPM prerelease is public with hosted-consumer proof; Maven credentialed acceptance, desktop distribution, physical-device execution, and immutable `0.1.0-alpha.1` acceptance remain pending |
| P9 | Release hardening and internal alpha | Not started | |
| P10 | Multimodal inputs | In progress | P10-A contract/safety foundation is proposed complete subject to its exact-head acceptance gates under the November 5 sequential reprioritization. P10-B image, P10-C audio and P10-D acceptance remain not started; no provider media support is claimed |
| P11 | Native on-device AI | Not started | Direct Apple Foundation Models and Android ML Kit integration; lightweight adapters and explicit output-format semantics |
| P12 | Downloaded local models | Not started | Evaluate llama.cpp and LiteRT-LM first; optional runtime dependencies, plain-text defaults, and local-only inference |

Only one row may be `In progress` at a time.

## P0 completion boundary

The accepted POC proves:

- Swift imports a Kotlin/Native XCFramework through a local Swift Package.
- Swift calls synchronous and asynchronous Kotlin functions.
- Kotlin `Flow` is exposed as Swift `AsyncThrowingStream`.
- Kotlin failures map to stable Swift errors.
- Swift task and stream cancellation cancel Kotlin coroutine jobs.
- The standalone iOS sample compiles for an iOS Simulator.

P0 does not prove provider networking, canonical AI behavior, Android/JVM consumption, iOS device distribution, or OpenKeyboard integration.

## P1: Cross-platform package and client-sample baseline

Implement the work package in `cross-platform-client-samples.md` without adding real provider networking.

Acceptance requires:

- JVM, Android, iOS ARM64, and iOS Simulator ARM64 targets compile.
- Shared deterministic behavior is tested from common code.
- JVM console, Android, and iOS Swift samples consume the same shared client contract.
- Samples compile as external consumers through documented package boundaries and do not import internal implementation packages.
- The Apple XCFramework contains device and simulator slices.
- Async response, streaming, stable errors, and cancellation remain covered.
- The supported Kotlin and Swift entry points have documented construction, lifecycle, concurrency, cancellation, and cleanup behavior.
- Linux, Windows, and macOS CI prove the Kotlin/JVM consumer path before JVM host-OS portability is claimed.
- Generated artifacts and secrets remain excluded from Git.

## P2: Canonical core and JSON contracts

Use the active work package in `canonical-core-json-contracts.md`. P2 was activated only after P1
completed and P2 became the sole milestone marked `In progress`; ADRs 0001-0007 and the P2-D
readiness review now govern its implementation.

Define provider-neutral identifiers, targets, inputs, response formats, generation parameters, responses, outputs, usage, capabilities, model descriptors, errors, and streaming events.

Before implementation, close these decisions in ADRs:

- error delivery and cancellation semantics;
- streaming event and terminal-event model;
- provider and model capability representation, including unknown support;
- provider-extension mechanism;
- JSON Schema subset and validation policy;
- schema/OpenAPI/Kotlin source-of-truth policy;
- contract versioning and compatibility rules.

Acceptance requires schema-valid fixtures, unknown-field compatibility, unknown-value compatibility, and no vendor DTOs in public signatures.

The canonical API must remain small enough for one primary client entry point. Provider extensions must not force ordinary consumers to handle vendor DTOs or construct provider-specific request objects.

## P3: HTTP transport and provider registry

Add injectable Ktor transport, base URL normalization, safe header handling, timeouts, SSE parsing, request-ID and retry-after extraction, cancellation propagation, and log redaction.

Default construction must select supported platform transport behavior without requiring ordinary consumers to create a Ktor `HttpClient`. Advanced consumers may inject a transport or engine for control and deterministic tests. Resource ownership and cleanup must be explicit for both paths.

Generation retries remain disabled by default. Never reconnect or retry after response content begins.

P3 verification remains deterministic through Ktor `MockEngine` and local fixtures because no provider adapter is active yet. Once P4 establishes the live suite, any later P3 change that can affect live behavior is subject to the local pre-push live gate and secretless GitHub evidence policy above.

## P4-P6: Provider adapters; P7: Gateway validation

The provider-adapter delivery order is:

1. OpenAI Responses
2. Anthropic Messages
3. OpenRouter and generic OpenAI-compatible endpoints

Each adapter owns its provider DTOs, request translation, response translation, structured-output handling, streaming translation, capability reporting, and canonical error mapping. Each adapter milestone must add deterministic mock coverage and targeted live response, streaming, error, and cancellation smoke coverage. A pull request that adds or changes live adapter behavior may not be created or updated until the affected live suite passes locally for its exact head, and it may not merge until the secretless GitHub policy validates that exact-head evidence and completes the required `live-policy` deployment.

An explicitly recorded provider-credential blocker may defer an incomplete adapter milestone and
allow the next adapter milestone to proceed. Deferral is not completion: unimplemented packages
retain their acceptance criteria, no provider proof is claimed, and the deferred adapter remains
a P9 release blocker. Only one non-deferred milestone may be `In progress`.

P4 also establishes the secret-safety baseline required by live testing: ignored local secret files, a value-free environment example, documented credential names and rotation procedure, log-redaction assertions, and the separate `./scripts/check-live.sh` command. Provider credentials are host-supplied test inputs; they must never be embedded in mobile or desktop artifacts, committed configuration, normal CI, samples, or logs.

P4 completed through `openai-responses-adapter.md`. P4-A established the protocol,
provider-neutral configuration decision, secret-safety convention, and protected local-live
evidence foundation; P4-B added non-streaming request and response translation; P4-C added
structured output, errors, and capabilities; P4-D added streaming translation and active
cancellation; and P4-E reconciled concurrent lifecycle, cleanup, host consumption, secretless CI,
and package boundaries. P5 was activated on August 7, 2026; P5-A completed protocol and
authentication-test readiness without adding Anthropic runtime behavior. The remaining P5
packages were then explicitly deferred for lack of a dedicated credential/model, and P6-A was
completed under `openrouter-openai-compatible-adapters.md`. The dedicated Anthropic inputs are now
available, so P5-B resumed and became authoritative through PR #42. P5-C became authoritative
through PR #48, P5-D became authoritative through PR #49, and P5-E completed P5 authoritatively
through PR #50 and resulting-`main` verification. P6-C completed authoritatively through PR #52,
P6-D through PR #53, and P6-E through PR #54. P6-F completed lifecycle and acceptance through
PR #55 and resulting-`main` verification before P7 was activated.

P7 does not introduce a fourth provider protocol. It validates the existing generic
`openai-compatible` adapter against the separately maintained LLM Gateway's finalized standard
Chat Completions contract. The Gateway is configured as an independently selectable
`openai-compatible` endpoint through its base URL, model identifier, and Gateway-owned bearer
credential. The connector does not depend on the Gateway's internal model backend, routing,
storage, or administration choices and does not assume that it stores OpenAI, Anthropic, or other
provider credentials. P7 was activated on August 11, 2026 under
`openai-compatible-gateway-validation.md` after the external contract was pinned to a tested
Gateway commit. P7-A freezes that conservative standard intersection and adds deterministic
compatibility fixtures without adding Gateway runtime behavior. P7-B corrects the demonstrated
omitted-usage gap and adds the dedicated fail-closed local Gateway proof route without adding a
Gateway-specific adapter or host surface. P7-C reconciles Gateway-representative concurrency,
close races, cleanup, redaction, copy-paste Kotlin and Swift configuration, and the existing host
package boundaries without activating P8.

## P8: Production distribution and host integration

Use the bounded work packages in `production-distribution-host-integration.md`. P8-A activated P8
as the sole milestone marked `In progress`. P8 is now paused under the November 5 P10 sequencing decision; its remaining acceptance is unchanged. P8-A through P8-D are authoritative. Unsigned preparation PR #62 merged as `1732ee2d3b30ea153f075e27ae2c007d68175649` with successful resulting-main [CI 41447350341](https://github.com/maneesh888/universal-ai-connector/actions/runs/41447350341). The unsigned `0.1.0-alpha.0.p8.1` SwiftPM prerelease is public with hosted-consumer proof while P8-F credentialed acceptance remains pending; P8-H/P8-I/P8-K/P8-L
remain `Not started`.

Harden and distribute the product-facing Swift façade and combined device-and-simulator XCFramework established in P1. Publish Android/JVM artifacts through documented Maven coordinates and Apple artifacts through a remote Swift Package. Add an installable Compose Multiplatform desktop demonstration application for macOS, Windows, and Linux. Define signing and checksums where required, synchronized versioning, API compatibility policy, and clean-consumer compatibility tests.

P8 first delivers the same bounded live workflow sequentially to the iOS sample, Android sample,
Kotlin/JVM console, and Compose desktop application, then proves cross-platform parity before
starting distribution. Every host preserves its zero-configuration deterministic path and owns
direct-provider or OpenAI-compatible Gateway configuration, secure credential handling, model
discovery, exact selection, and connection testing. The connector package remains independent of
SwiftUI, Compose, platform credential stores, account state, and provider/Gateway administration.

Acceptance requires:

- one copy-paste dependency declaration for Android/JVM and one remote Swift Package dependency for Apple;
- consumer fixtures that resolve released artifacts rather than repository source projects;
- compiled first-use examples for Kotlin and Swift;
- user-visible Android, iOS, and desktop demonstrations covering response, streaming, stable errors, and cancellation;
- iOS, Android, Kotlin/JVM console, and Compose desktop samples whose deterministic modes remain
  credential-free and whose explicit live modes present supported, empty, unsupported, error,
  cancelled, and retrying model-discovery states;
- an exact-model picker with manual model-ID entry enabled only for an explicit `.unsupported`
  discovery result, plus a visible **Test Connection** action that always attempts discovery before
  a minimal `respond` request on the exact selected model and never falls back to or substitutes
  another model; the console provides the equivalent headless flow, and a supported empty list
  remains a non-success state that blocks `respond` on every host;
- sample-host ownership of direct-provider or OpenAI-compatible Gateway configuration and secure
  credentials through iOS Keychain, Android Keystore-backed host storage, secure or session-only
  JVM/desktop host input, with no credential persistence, UI dependency, account state, or
  Gateway-specific contract added to the connector package;
- a desktop deterministic mode that starts without an account, network, gateway, provider credential, or secret;
- opt-in live modes that accept host-provided adapter configuration only after the corresponding adapter milestone is complete;
- OpenAI-compatible Gateway configuration limited to provider ID `openai-compatible`, its base URL, model identifier, and a host-owned Gateway credential supplier, with no assumption about Gateway internals and no secret logging or committed credentials;
- local pre-push live gates and protected secretless GitHub evidence policy pass for any distribution or sample change that affects live provider or Gateway behavior;
- deterministic iOS sample state tests, the existing Swift package/XCFramework/sample build and
  device-link gates, and opt-in exact-head live proof through the actual iOS sample with at least
  two exact selected models;
- normal iOS Simulator interaction proof for the live sample workflow;
- Android deterministic state tests, build/consumer gates, and normal emulator lifecycle/runtime
  proof covering launch, live connection, cancellation, background/foreground, and credential
  clearing;
- P8-C deterministic consumer/controller coverage and opt-in library API proof on Linux, Windows,
  and macOS under the September 29, 2026 API-only acceptance decision; the revision-bound evidence
  and Gateway deployment limits are recorded in [P8-C acceptance](../verification/p8c-api-acceptance.md).
  Interactive UI and native credential-store checks are optional for P8-C closeout; later packaged
  desktop launch and lifecycle requirements remain assigned to their distribution packages;
- cross-platform deterministic fixture, state, error, cancellation, lifecycle, redaction, and
  exact-model/no-substitution parity across every current host surface before distribution begins;
- self-contained desktop distributions built and smoke-tested on their matching macOS, Windows, and Linux hosts;
- documented minimum toolchain and platform versions;
- no manual framework copying, generated artifact commits, or repository-specific build steps for consumers.

## P9: Alpha release

Release `0.1.0-alpha.1` only after:

- deterministic tests pass on JVM, Android, and iOS;
- all initial adapters pass deterministic and live request, response, error, structured-output, streaming, and cancellation tests on the exact release head;
- the complete live suite passes locally before the release pull request is created or updated, and its exact-head evidence passes protected secretless GitHub policy before merge;
- Swift distribution and samples are verified;
- the Android, iOS, and desktop demonstration screens are launch-tested and retain deterministic no-secret modes;
- documented Android, iOS, JVM/Linux, JVM/Windows, and JVM/macOS consumer paths resolve and compile from released artifacts;
- API compatibility and secret scans pass;
- public API documentation and known limitations are published.

## P10: Multimodal inputs

Use the bounded work packages in `multimodal-inputs.md`. P10-A activates P10 as the sole milestone
marked `In progress` under the explicit November 5 sequential reprioritization. The original
post-alpha order is deferred for this work; P8/P9 retain their unfinished acceptance. P10 changes
the request contract and is not evidence of P8 distribution or P9 alpha-release completion.

The initial P10 acceptance scope is provider-neutral image and audio input. Images and audio must
be represented as typed, bounded media parts alongside ordered text, with stable MIME-type,
size, and reference/byte-source validation. Each delivered adapter must declare its media support
conservatively and reject unsupported media before network dispatch. Implementations must preserve
host-owned media lifecycle, cancellation, cleanup, and redaction; media bytes, local paths, and
provider file references must not appear in errors, diagnostics, or retained proof artifacts.

P10 does not require every provider/model to accept every medium. The first delivered adapter for
each medium must receive deterministic translation, capability, rejection, cancellation, and
cleanup coverage plus targeted live proof. Text-only use remains the baseline and must retain its
existing API and behavior.

Documents (including PDF and office formats), video, generated media output, realtime media
sessions, local transcoding/DSP, and media storage are not initial P10 acceptance. They remain
separate future extensions and require their own provider-intersection, extraction, lifecycle, and
proof decisions before activation.

## P11: Native on-device AI

The separate [on-device research and delivery goals](on-device-model-integration.md) track native
OS models and downloaded runtimes, with source dates, platform questions and independent acceptance
goals. Research does not activate either milestone.

P11 is future work after P10 and remains `Not started`. It does not waive the unfinished P8 and P9
gates: the [on-device plan](on-device-model-integration.md) requires P8, P9 and P10 to be complete
before activation. A separate activation change must define bounded work packages and make P11 the
sole milestone marked `In progress` before implementation.
Recording this milestone has `Milestone effect: none`; it does not activate native inference or
change P8 distribution, P9 alpha-release, or P10 multimodal acceptance.

Start with direct access to OS-managed models through Apple Foundation Models on supported iOS,
iPadOS, and macOS hosts, and the Android ML Kit GenAI Prompt API backed by AICore. Use small,
optional platform adapters and only the necessary official SDK dependencies. Keep platform-neutral
semantics in Kotlin `commonMain`, preserve the single Kotlin client and Swift façade, and keep
Swift/native bridging and platform SDK types internal. Before implementation, resolve and document
the macOS consumption/packaging path: the current desktop consumer uses Kotlin/JVM, so native
Apple access is not automatically covered by existing desktop proof.

Adopt useful availability, streaming, cancellation, and lifecycle patterns from existing projects
such as [ondevice-ai](https://github.com/adrianczuczka/ondevice-ai),
[Apfel](https://github.com/Arthur-Ficial/apfel), and
[Google's GenAI samples](https://github.com/googlesamples/mlkit/tree/master/android/genai),
with source provenance and license obligations recorded for reused code. These are research
references, not approved runtime dependencies. Do not add full wrapper libraries, agent frameworks,
local HTTP servers, or bundled-model inference engines for this bounded OS-model support.

Output-format acceptance is explicit:

- Plain-text requests must use the native text-generation path. Do not inject JSON instructions,
  schemas, or wrapper-specific JSON formatting when the caller has not requested structured output.
- Distinguish a transport's JSON envelope from generated model content: normal protocol encoding
  is acceptable, but it must not force the answer itself into JSON or leak an envelope as answer text.
- Avoid any wrapper or integration mode, including an Apfel path, that imposes unrequested JSON
  content. Do not work around that behavior by silently stripping JSON or changing the prompt.
  This is an integration acceptance rule, not a claim that every Apfel mode behaves this way.
- Structured generation is opt-in and capability-gated. Reject unsupported guarantees explicitly;
  JSON prompting with validation/retry must not be advertised as native schema-constrained generation.
- Cover both plain-text and explicitly structured requests with deterministic tests and targeted
  device proof, including streaming. Preserve model-authored content rather than assuming that
  text resembling JSON is necessarily a wrapper defect.

Acceptance also requires:

- runtime availability and readiness states that distinguish unsupported, disabled, not ready,
  downloadable/downloading where supported, and ready, without promising app-controlled downloads
  on platforms that do not expose them;
- explicit on-device execution with no silent cloud fallback or model substitution; distinguish
  model provisioning/network setup from offline inference after the model is ready;
- conservative per-platform capability reporting, documented OS/SDK/hardware/language/region
  requirements, and stable errors for policy restrictions, quotas, refusals, and context limits;
- correct conversion of native streaming semantics, including Apple's accumulated snapshots,
  plus cancellation propagation, exactly-once termination, request isolation, and cleanup;
- verification of Android foreground restrictions and Apple host/extension restrictions before
  claiming background or keyboard support; OpenKeyboard integration remains separate deferred work;
- deterministic fake-backed coverage and targeted real-device/native-host proof on each claimed
  platform, with no inference proof inferred from compilation, simulator, or emulator success alone.

Revalidate [Apple Foundation Models](https://developer.apple.com/foundation-models-framework/)
and [Android ML Kit Prompt API](https://developers.google.com/ml-kit/genai/prompt/android)
requirements at activation. Windows native AI, additional OS AI tasks, custom model downloads,
MLX/llama.cpp/LiteRT-LM backends, automatic cloud routing, and native multimodal parity are outside
the initial P11 scope. P12 reserves downloaded-model inference and its initial runtime evaluation;
all other extensions require separate bounded decisions.

## P12: Downloaded local models

Follow the downloaded-model goals in the [on-device research track](on-device-model-integration.md#goal-register),
separately from native OS-model delivery and [image/audio inputs](multimodal-inputs.md).

P12 follows P11 and remains `Not started`. A separate activation change must define bounded work
packages and make P12 the sole milestone marked `In progress` before implementation. Recording
this milestone has `Milestone effect: none`; no runtime dependency, model download, or inference
behavior is activated by this roadmap entry.

Support host-provided downloaded models running inside the application on iPhone/iPad and Android,
separately from P11's OS-managed models. Evaluate
[llama.cpp](https://github.com/ggml-org/llama.cpp) and
[LiteRT-LM](https://developers.google.com/edge/litert-lm/overview) first. Select an engine only after
comparing supported model formats and architectures, licensing, native package size, Kotlin/Swift
integration, hardware acceleration, cancellation, and actual device behavior. Evaluation does not
commit the package to shipping both engines or supporting arbitrary model files.

Keep inference engines in optional backend modules with explicit host opt-in. The core connector
and consumers using remote or OS-native models must not transitively acquire these runtimes or
model weights. Preserve the single Kotlin client and Swift façade; keep engine types, native
handles, and platform bridges internal. Reuse focused upstream patterns with provenance and
license obligations recorded, without importing entire application or orchestration frameworks.

Acceptance requires:

- host-owned model acquisition, consent, storage, and deletion; the backend accepts a prepared
  model through a documented boundary, validates compatibility/integrity before loading, and
  reports missing, invalid, unsupported, and insufficient-resource failures explicitly;
- local-only inference with no cloud fallback, remote inference, automatic model substitution,
  or prompt/response transmission; network access for explicit model acquisition is separate
  from inference, and offline operation is proved after provisioning;
- plain-text generation by default, with no injected JSON instructions, schema, or grammar unless
  structured output is explicitly requested; reject wrappers that force JSON answer content and
  never silently strip JSON to disguise that behavior;
- separation of internal configuration/response envelopes from model-authored answer text;
  preserve legitimate model-authored JSON as content, and capability-gate requested structured
  output without claiming validation/retry is equivalent to constrained generation;
- documented memory budgets for each supported device/model/runtime configuration, covering
  model weights, conversation/KV caches, temporary computation buffers, native/GPU allocations,
  and host-app headroom; measure peak whole-process footprint as well as runtime counters,
  because model file size and advertised device RAM are not safe allocation budgets;
- admission checks before loading and generation, using tested budgets and current platform
  memory signals where available; treat available-memory readings as estimates, not reservations,
  and reject unsupported workloads with stable insufficient-resource errors rather than relying
  on memory-limit entitlements, allocation failure, or OS termination;
- on-demand loading only after an explicit inference/load request, separate from downloading or
  validating a model; coalesce concurrent loads of the same model, bound resident models and
  active generations, and begin with one resident model and one active generation per backend
  instance until broader concurrency has measured resource and isolation proof;
- bounded input/context, output tokens, conversation/KV-cache growth, and generation concurrency;
  reject over-budget requests explicitly without silent history truncation, model substitution,
  forced output-format changes, or cloud fallback;
- explicit load/unload ownership and a documented idle/background/memory-pressure policy that
  the host can invoke; cancellation and unloading must await or safely terminate active native
  work before releasing model/session handles, buffers, and unused runtime caches, with no
  use-after-free, leaked allocations, duplicate terminal events, or cross-request state sharing;
- safe recovery from cancellation, failed or partial loading, repeated load/unload cycles, memory
  pressure, and background/foreground transitions; do not depend on receiving a memory warning
  before termination, and do not promise unrestricted background inference;
- deterministic fake-backed tests plus real iPhone/iPad and Android evidence for each claimed
  runtime/platform combination, using identified model artifacts, quantization, context settings,
  engine versions, hardware, and OS versions; exercise load, first generation, long bounded
  contexts, budget rejection, cancellation during loading and generation, unload/reload, repeated
  cycles, memory pressure, and background/foreground recovery on real iOS/iPadOS and Android
  devices; record peak memory and post-unload retained memory to detect growth or unreleased
  resources, and never substitute simulator/emulator or compile-only results for device proof;
- comparative evaluation of task quality, time to first output, sustained generation speed, peak
  memory, installed runtime/model footprint, thermal/battery effects, cancellation, and
  background/foreground recovery before selecting defaults or making performance claims;
- consumer packaging checks proving optional dependency isolation, and documentation of supported
  models, model licenses, minimum device requirements, and known limitations.

Start the evaluation with small quantized text models and bounded contexts; model size alone does
not establish usable performance or safe memory requirements. Desktop support, additional engines
such as MLX or MLC LLM, multimodal inference, model training, model catalogs/download UI, and
keyboard/background execution guarantees require separate scoped decisions. P12 does not activate
these extensions or change the host-owned storage and UI boundary.

## Deferred work

The following remain outside this package roadmap until explicitly activated:

- LLM Gateway server implementation or deployment; it is maintained as an independent project
- OpenKeyboard application and keyboard-extension migration
- package-owned provider/model-selection UI, package credential storage, account management, and
  provider or Gateway administration; P8-A through P8-C allow only the current sample hosts to own
  their bounded live configuration, model-loading interaction, and secure host credential handling
- Gateway administration, billing, quotas, internal backend routing, and model allowlists
- agent frameworks, tool execution, and RAG
- documents (including PDF and office formats), video, generated media output, realtime media
  sessions, local transcoding/DSP, and media storage; P10 reserves only provider-neutral image and
  audio input as its initial scope
- native desktop library targets without a demonstrated no-JVM or native-language consumer requirement; the planned P8 graphical desktop demo uses Kotlin/JVM
- Java-specific, JavaScript, Wasm, and additional Kotlin/Native façades or sample hosts until their
  consumer demand and maintenance cost are approved
