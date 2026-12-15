# P8 Production Distribution and Host Integration

## Status and activation gate

Status: `Paused` under the November 5 sequential P10 reprioritization; P8-A through P8-D are authoritative. P8-J independent Apple candidate freeze follows locally verified P8-G implementation under the November 2 end-to-end release request. P8-F credentialed acceptance remains pending private owner input; it does not block SwiftPM. This sequencing exception does not mark E/F/G complete before acceptance or weaken any publication gate.

P0-P7 and P8-A through P8-D are authoritative. PR #88 merged as `047169abbcb1438adfe29f9c8acb0c08fa9ed646` and resulting-main CI run 40956077878 passed. P8 is unfinished and paused while P10 is the sole roadmap milestone marked `In progress`.
P8-G implementation and P8-J freeze records remain subject to their original acceptance; the unsigned
`0.1.0-alpha.0.p8.1` SwiftPM prerelease is public with hosted-consumer proof. No unfinished package
is marked complete by this pause. P8-H/P8-I/P8-K/P8-L remain `Not started`, and P9 remains inactive until P8 closes
authoritatively. On November 2 the owner approved a first public library prerelease at
`0.1.0-alpha.0.p8.1`: Maven Central under `com.myadidi` and GitHub-hosted iOS SwiftPM,
with unsigned iOS XCFrameworks. Desktop publication is deferred from that release, not
removed from P8 completion. The later end-to-end release request authorizes routine repository and
approved-version publication steps; private credential entry and sensitive transmissions still
require their specific secure handoffs. Preparation merge is not a completed distribution freeze.

The earlier plan-authoring change had `Milestone effect: none`. P8-A advances the roadmap with the
iOS sample-host workflow but adds no publication task, remote artifact, release tag, or supported
distribution claim.

## Objective

Deliver one installable, versioned package path for each accepted host surface while preserving the
single Kotlin client and Swift façade established by P1-P7:

- first deliver the live model-discovery and exact-model connection workflow sequentially through
  the iOS sample, Android sample, Kotlin/JVM console, and Compose desktop application while
  retaining every zero-configuration deterministic demonstration;
- publish Android and Kotlin/JVM variants through one Kotlin Multiplatform Maven coordinate;
- distribute the Swift façade through a remote Swift Package whose binary target is a checksummed
  device-and-simulator XCFramework archive;
- add one Compose Multiplatform desktop demonstration consuming the Kotlin/JVM artifact on macOS,
  Windows, and Linux;
- keep installation and first-use examples executable through clean external consumers; and
- establish synchronized versioning, public API compatibility, artifact integrity, signing, and
  matching-host package proof for the P9 alpha release.

P8 proves distribution mechanics with a disposable pre-alpha candidate that precedes
`0.1.0-alpha.1`. P9 alone may publish the roadmap's alpha version.

P8-A through P8-C are intentionally sequential host stages: iOS first, Android second, then the
Kotlin/JVM console and Compose desktop application on Linux, Windows, and macOS. P8-D closes their
deterministic parity before P8-E starts the existing distribution roadmap. This ordering does not
reduce the already accepted cross-platform package surface or authorize a new host target.

## Sample-host live boundary

- Every existing deterministic response, ordered streaming, stable error, response cancellation,
  and stream cancellation path remains the zero-configuration default. It requires no account,
  network, Gateway, provider credential, environment input, or secret.
- Live mode is an explicit host choice. Each sample owns the selected delivered-provider or
  OpenAI-compatible Gateway configuration: provider ID, base URL when required, exact model ID,
  and credential. Gateway use remains provider ID `openai-compatible` plus its `/v1` base URL and
  host-owned bearer credential; no Gateway internal contract enters a sample or the package.
- Every host calls the public `listModels` API and renders or reports loading/supported, empty,
  unsupported, error, cancelled, and retrying states. A successful non-empty result drives exact
  selection. Manual model-ID entry is enabled only for an explicit `.unsupported` result; a
  supported empty list remains a non-success state that blocks `respond`.
- **Test Connection**, or the console equivalent, first attempts discovery, resolves the exact
  selected or explicitly entered model, then issues one minimal `respond` on that same identifier.
  Errors, cancellation, and a supported empty list stop before `respond`; only `.unsupported` may
  continue after manual entry. No fallback, alias replacement, routing substitution, or retry on a
  different model is allowed.
- Presentation remains host-owned. SwiftUI/Compose views render state, host view models or console
  controllers own actions, and host configuration/credential services own client construction and
  secret lifecycle. The connector package remains independent of UI frameworks, platform secret
  stores, application storage, accounts, and provider/Gateway administration.

### Host credential boundaries

- iOS masks credential entry and stores any retained credential only through a sample-host
  Keychain service. Clearing live configuration removes it.
- Android masks entry and protects any retained credential through a sample-host Android
  Keystore-backed service. Plain `SharedPreferences`, resources, and build configuration are not
  credential stores; clearing live configuration removes protected state.
- The Kotlin/JVM console accepts credentials through documented process environment or non-echoing
  interactive input, keeps them only for the process lifetime, and never accepts them as command
  history-visible arguments or persists them.
- Compose desktop uses a host-owned secure-store adapter for macOS Keychain, Windows Credential
  Manager, or Linux Secret Service. If the matching service is unavailable, live credentials are
  session-only and persistence is disabled rather than falling back to plaintext storage.
- No host writes credentials to source, bundled resources, logs, diagnostics, screenshots, crash
  text, test fixtures, or retained proof artifacts. Redaction and clear/remove behavior receive
  deterministic coverage on every host.

## Distribution architecture

### Kotlin and Android

- The public root coordinate is `com.myadidi:universal-ai-connector:<version>`.
- Maven Central is the supported remote repository. The Kotlin Multiplatform root publication owns
  Gradle metadata and selects the published JVM or Android variant for supported consumers.
- The root, JVM, Android, `iosArm64`, and `iosSimulatorArm64` publications are uploaded together so
  every variant referenced by root Gradle metadata resolves. The iOS Kotlin/Native artifacts are
  publication-graph dependencies, not a supported Apple host API; Apple consumers use only the
  Swift façade and remote Swift Package.
- Every publication carries complete POM, source, Central-compatible Javadoc, Gradle metadata where
  applicable, checksum, and signature artifacts from the same exact source head and version. The
  internal Gradle module name `bridge` does not become the product artifact ID.
- P8 local checks publish to an isolated repository under build output. Remote Central publication
  is explicit, credentialed, immutable, and never runs from pull-request or ordinary CI events.
- The Central namespace, portal token, and PGP signing identity are host-owned release inputs. They
  are never committed, printed, retained in build output, or made runtime dependencies.
- The Android sample remains a thin consumer of the public Kotlin API. Its P8 live UI and
  Keystore-backed host service do not enter the Maven artifact or create an Android-specific
  connector implementation.

This follows Kotlin's current Multiplatform publication model, in which the root publication and
every metadata-referenced target publication are uploaded together, and Maven Central requires
complete POM, sources, Javadoc, checksum, and signature metadata.

### Apple

- A repository-root `Package.swift` is the remote consumer manifest. It exposes the existing
  `UniversalAiConnector` product and Swift-native wrapper sources.
- The manifest references a public GitHub release asset named
  `UniversalAiConnectorBridge.xcframework.zip` through a remote binary target and an exact SwiftPM
  checksum. The archive contains the XCFramework at its root.
- `swift-package/Package.swift` remains the local-development manifest and may reference only the
  exact locally built XCFramework. Local and remote manifests must expose the same product and
  supported Swift API.
- The remote manifest, archive, checksum record, tag, and release asset are bound to the same
  version and source head. A changed archive requires a new version; release assets are immutable.
- The existing device and simulator slices remain the accepted Apple target set. P8 does not add
  another Apple platform or expose Kotlin implementation types through Swift.

This follows Apple's binary Swift Package boundary: a public ZIP with the XCFramework at its root,
a URL-based binary target, and a checksum produced by `swift package compute-checksum`.

### Desktop demonstration

- Add one Kotlin/JVM Compose Multiplatform application under `samples/desktop`; it consumes the
  same public Maven artifact as other external JVM consumers.
- The default deterministic mode starts without network access, accounts, environment inputs,
  provider credentials, or a Gateway. It demonstrates one response, ordered streaming, a stable
  error, response cancellation, and stream cancellation through user-visible controls.
- Live mode is explicit and reuses the P8-C model-discovery and exact-selection controller. Its
  provider ID, base URL when required, exact model ID, and credential remain host-owned; secure
  persistence uses only the matching OS credential service and otherwise stays session-only. The
  application does not enumerate accounts, administer a Gateway, or add a provider-specific client
  or public API.
- Gateway live configuration remains provider ID `openai-compatible`, its `/v1` base URL, an exact
  model ID, and a host-owned credential. No Gateway internal contract enters the application.
- Compose `jpackage` tasks produce matching-host packages: DMG on macOS, MSI on Windows, and DEB on
  Linux. Cross-compilation is not accepted as matching-host proof.
- Published desktop artifacts include SHA-256 checksums. macOS distribution must be Developer ID
  signed and notarized before it is claimed as downloadable; Windows signing is required only if a
  trusted signing identity is available and otherwise remains an explicit alpha limitation. Linux
  package metadata identifies the maintainer, license, version, and supported architecture.

## Version and compatibility policy

- `gradle.properties` owns one canonical SemVer value used by Maven publications, Swift release
  assets, documentation, and desktop metadata. Scripts may derive platform-safe package versions
  but must reject semantic drift.
- P8 library proof uses the owner-approved `0.1.0-alpha.0.p8.1`, below the reserved
  `0.1.0-alpha.1` under SemVer and Maven qualifier ordering. Recheck unused immutable destinations
  and finalize source/artifact identity before publication; version approval is not upload authority.
- Tags use `v<version>`. For the approved first libraries-only release, Kotlin and Apple
  distribution-producing changes must be frozen together. Desktop-producing changes are deferred
  to a separately verified publication; all remain required for P8 completion. Commands fail closed unless the
  tag, Gradle version, remote Swift manifest, archives, and exact `HEAD` agree and the worktree is
  clean.
- Published Maven versions, Git tags, release assets, checksums, and Swift binary-target URLs are
  immutable. A correction uses a new version.
- P8 establishes a checked-in Kotlin public API baseline and a checked Swift façade/header
  baseline. Additive changes require deliberate baseline updates; breaking changes are rejected
  unless an explicit pre-1.0 compatibility decision, migration note, and version change accompany
  them.
- `0.1.0-alpha.1` makes no source or binary stability promise beyond the documented alpha policy,
  but accidental public surface drift remains a failed gate.

## Clean-consumer boundary

Distribution proof is stronger than repository packaging or sample compilation:

- Kotlin fixtures are standalone Gradle builds with no project dependency, composite build,
  source-directory import, or repository-specific task. They resolve the public coordinate from
  an injected repository URL, compile first use, and exercise construction and closure.
- Remote Kotlin proof starts from an empty dependency cache where practical, resolves the exact
  immutable Central version, and runs on Linux, Windows, and macOS.
- A standalone Swift fixture declares only the repository URL and exact tag requirement. It
  resolves the remote manifest and binary asset, compiles first use through the Swift façade, and
  does not copy an XCFramework manually.
- Android, iOS, JVM console, and desktop examples remain thin public consumers. Repository samples
  may keep deterministic test doubles, but release proof must not substitute a source project for
  the published dependency.
- No clean-consumer proof may fall back to `mavenLocal`, a Gradle included build, a local package
  path, an untagged Git revision, or a generated artifact outside the declared remote channel.

## Work packages

Execute one package at a time after activation.

### P8-A: iOS live sample and model discovery

Status: `Completed`.

Acceptance evidence: PR [#69](https://github.com/maneesh888/universal-ai-connector/pull/69)
records deterministic sample-state and Keychain checks, the full Apple build/link gates, all four
delivered live gates, and normal iPhone 17 Pro / iOS 26.0 Simulator interaction on exact source head
`38e9f735603ce12f18a7fefa3f52bc06e98cd66c` on September 10, 2026. The actual sample discovered
and connected with exact selected models `gpt-5.6-luna` (OpenAI) and `claude-sonnet-5` (Anthropic)
on that head, with masked credentials and no retained provider response bodies. Exact-head CI run
[34508878215](https://github.com/maneesh888/universal-ai-connector/actions/runs/34508878215)
and live-policy run [34508971278](https://github.com/maneesh888/universal-ai-connector/actions/runs/34508971278)
passed. The PR merged as `32bca29d2f2baafa4a31c368630e9b47cdfaa574`; resulting-main run
[34510228731](https://github.com/maneesh888/universal-ai-connector/actions/runs/34510228731)
passed. This record relies on the contributor-attested runtime evidence in that PR; it does not
claim a new live execution, physical-device execution, or distribution proof.

The Android implementation candidate records this previously merged iOS acceptance before
implementing and closing P8-B. Its proposed status transition becomes authoritative through its own
exact-head full/live gates, emulator acceptance, independent review, CI, guarded merge, and
resulting-main verification.

- Activate P8 as the only `In progress` milestone while keeping every later P8 package
  `Not started`.
- Preserve the zero-configuration deterministic iOS sample and add an explicit live mode through
  the existing public Swift façade; Android, Kotlin/JVM, and desktop remain assigned to the later
  sequential host packages.
- Add sample-host configuration for delivered providers and the OpenAI-compatible Gateway, with
  masked credential entry and Keychain-backed host storage isolated from the connector package.
- Add the `listModels` UI state machine for loading/supported, empty, unsupported, error,
  cancellation, and retry, plus an exact model picker and manual model-ID fallback enabled only for
  an explicit `.unsupported` result. A supported empty list remains blocking.
- Implement **Test Connection** as discovery followed by one minimal `respond` on the exact selected
  model, with explicit manual continuation only for `.unsupported` discovery, a blocking supported
  empty result, and no model fallback or substitution.
- Add deterministic sample-host state tests covering discovery results, retry, cancellation,
  credential clearing/redaction, exact selection, `.unsupported` manual fallback, supported-empty
  blocking, and the no-substitution connection sequence.
- Run the existing Swift package, combined XCFramework, simulator sample-build, and generic-device
  link gates. Opt-in live acceptance must use the actual iOS sample on one exact source head and
  prove discovery plus minimal response for at least two exact selected models.
- Record normal Simulator interaction proof for the complete visible live workflow.

P8-A adds no remote publication, Maven coordinate, remote Swift binary, desktop application,
Android/JVM UI, release tag, or supported distribution claim.

### P8-B: Android live sample and model discovery

Status: `Completed`.

PR [#75](https://github.com/maneesh888/universal-ai-connector/pull/75) owns the exact closing
head, commands, September 18, 2026 runtime record, independent review, CI, merge, and resulting-main
evidence. The candidate adds Compose discovery and exact-model connection controls, Android
Keystore-backed host storage, and explicit debug-only credential seeding through the canonical
live configuration loader. Deterministic state and bootstrap coverage includes empty/unsupported
results, retry, cancellation, exact selection, redaction, clearing, and no substitution; emulator
instrumentation covers protected storage recovery/deletion and socket teardown.

Completion requires actual Pixel 9 Pro / Android 16 (API 36) emulator discovery and connection on
at least two exact models, plus cancellation, background/foreground, and credential clearing on
the same closing head. The PR records OpenAI, Anthropic, OpenRouter, and Gateway checks separately
from host UI proof. Its proposed completion becomes authoritative only after the exact-head full
and affected live gates, runtime acceptance, independent review, required CI, guarded merge, and
resulting-main verification pass. No physical-device, hardware-backed emulator key, later-host,
or distribution proof is implied; P8-C is activated separately below.


- Preserve the Android sample's zero-configuration deterministic mode and add an explicit live
  Compose UI through the existing public Kotlin client; do not duplicate connector behavior in
  Android code.
- Add the shared discovery states, exact picker, `.unsupported`-only manual entry, supported-empty
  blocking, retry/cancellation, and exact-model **Test Connection** behavior established by P8-A.
- Keep provider/Gateway configuration in an Android host service. Mask credential input, protect
  retained values through an Android Keystore-backed service, and prove clear/remove and redaction
  without adding secrets to resources, build configuration, preferences, logs, or the package.
- Add deterministic view-model/state tests plus existing Android host, AAR, and sample-consumer
  gates.
- On one exact head, use the actual Android application to prove discovery and minimal response on
  at least two exact selected models, then record normal emulator install, launch, visible
  connection, cancellation, background/foreground, and credential-clearing evidence.

P8-B adds no new provider protocol, package-owned UI or credential storage, remote publication,
new host target, or distribution claim.

### P8-C: Kotlin/JVM console and Compose desktop live samples

Status: `Completed`.

The September 29, 2026 closeout adopts the user's explicit API-only acceptance scope. Library API
functionality and deterministic consumer/controller coverage are required; interactive desktop UI
and native credential-store exercises are optional. The [acceptance record](../verification/p8c-api-acceptance.md)
binds Windows, macOS, and Ubuntu results to their actual tested revisions, records the actual
Gateway deployment limits and first-attempt failures, and explains the accepted cross-revision
evidence. It supersedes the former single-head interactive-host requirement for P8-C only.

The documentation closing head must pass the full local gate, independent exact-head review,
required CI, guarded merge, and resulting-main verification before this transition becomes
authoritative. The closing PR brief owns those identifiers. P8-D remains `Not started`.

Activated September 20, 2026 by the explicit desktop implementation request, from accepted
main `49264f65ddfbcd452ee538ebb097c48e2fdaa7f7`, after checking P8-A/P8-B acceptance and
concurrent ownership. The original matching-host runtime/live acceptance was narrowed to API
functionality by the closeout decision above.

Bounded Windows source proof was recorded on September 21, 2026 after the source hosts merged
through PR #76. On Windows 10 x64 with JDK 21 and Gradle 9.7.1, the Windows CI-equivalent
deterministic matrix passed and the Compose application opened a responsive window. A later
interactive run found a blank surface after failed DirectX 12 initialization, so the desktop
Gradle application now selects Skiko's software renderer on Windows.

Exact commit `6722c705fbc1364508885e948142e937b382681f` added the Windows-safe
contributor tooling and passed the complete quick gate on September 22, 2026. On that commit,
the live adapter suites and JVM console discovery/connection flows passed for OpenAI
`gpt-5.6-luna`, Anthropic `claude-sonnet-5`, and OpenRouter
`google/gemini-2.5-flash-lite`. Anthropic required one immediate retry after a generated
structured response missed the requested schema. The configured loopback Gateway was not
listening and returned transport failures for every live case. Exact commit
`f200c2a6e596fff6730e03446f25629eb26ba8ea` then passed all six Gateway adapter cases against the
hosted OpenRouter service through the generic `openai-compatible` configuration. No credential or
provider response body was retained.

On September 28, 2026, the rebased Adidi-branded Windows PR head passed the complete quick gate and
fresh live adapter verification for OpenAI, Anthropic, OpenRouter, and the hosted
OpenAI-compatible Gateway path. The real JVM console visibly completed discovery and exact-model
connection for OpenAI `gpt-5.6-luna` and Anthropic `claude-sonnet-5`. The normally launched Compose
application visibly loaded OpenAI models, selected and connected with exact model `gpt-5.6-luna`,
discarded the response body, exposed and completed cancellation, and cleared session plus
saved-credential configuration. The launcher revalidated the exact source head after close. No
credential or provider response body was retained. These historical observations are supplementary;
the final Windows API evidence is bound to PR #77 head `3e1a71a3e26984750b234b3548ccd3238795c2c9`.
The acceptance record adds the macOS/Ubuntu API results, including the actual configured Gateway,
and successful PR #77 resulting-main CI. P8-D remains `Not started`.

- Extend the Kotlin/JVM console with a zero-configuration deterministic path and an explicit
  headless `listModels` -> exact selection -> minimal `respond` connection flow. Only
  `.unsupported` permits manual model entry; a supported empty result fails closed.
- Add the Compose desktop application for Linux, Windows, and macOS over the same public Kotlin
  client and a platform-neutral controller. Preserve the deterministic response, streaming,
  stable-error, and cancellation controls while adding the shared discovery states and visible
  exact-model **Test Connection** behavior.
- Keep console credentials process-scoped and out of command history. Use the matching host's
  credential service for optional desktop persistence and fall back only to session memory when
  secure persistence is unavailable.
- Add deterministic console/controller/state, redaction, cancellation, lifecycle, and secure-store
  availability tests, plus launchable UI semantics.
- Record successful library API suites on Linux, Windows, and macOS for the delivered OpenAI,
  Anthropic, OpenRouter, and generic Gateway routes, with deterministic consumer/controller
  coverage and exact source/model identities. At least two exact models must be exercised without
  fallback or substitution. Accept the recorded September 28 runs on their distinct revisions
  together with PR #77 resulting-main CI for this documentation-only closeout; do not relabel
  those runs as live execution on the closing documentation head. Interactive desktop proof is
  optional for this package; later distribution-package requirements remain unchanged.

P8-C adds no native desktop library target, Java-specific façade, provider-specific public client,
account UI, remote publication, or packaged distribution claim.

### P8-D: Cross-platform sample behavior parity

Status: `Completed`, authoritative through PR #88 and successful resulting-main CI run 40956077878. The closing PR records the exact reviewed head, local full/live proof and matching merge tree.

Activated October 29, 2026 for the requested release preparation. The authoritative
[case catalog](../../samples/parity/cases.json) binds shared observable invariants to
host-native deterministic assertions. [The verification record](../verification/p8d-sample-parity.md)
records the gate, accepted host differences, provenance, and remaining proof.

- Define one deterministic case catalog for supported non-empty discovery, supported empty,
  `.unsupported`, error, retry, cancellation, exact selection, manual fallback, credential
  clearing/redaction, and no-substitution connection sequencing.
- Run the catalog through the iOS and Android host state machines, Kotlin/JVM console controller,
  and Compose desktop controller without moving host UI or secret-storage behavior into the
  connector package.
- Reconcile error presentation, cancellation/close ownership, concurrent action handling,
  background/foreground or process lifecycle, and cleanup while keeping host-native UI patterns.
- Require the complete deterministic host matrix and each P8-A through P8-C runtime/live evidence
  record to reference exact heads and exact model identifiers before distribution work begins.

P8-D closes sample behavior only. It adds no artifact publication, new platform target, or release
claim.

### P8-E: Distribution contract and version freeze

Status: Version and libraries-first scope approved on November 2; unsigned preparation merged through PR #62 as `1732ee2d3b30ea153f075e27ae2c007d68175649`. Signing readiness, final artifact/source freeze and authoritative distribution acceptance remain pending. This is not a completed distribution freeze.

The approved preparation version is `0.1.0-alpha.0.p8.1`, targeting public Maven Central and a public GitHub-hosted SwiftPM prerelease. This replaces the earlier numeric-first proof label to preserve ordering below P9 alpha.1 across ecosystems. Exact final artifacts, signing actions, merge, upload and publication still require their applicable gates. The namespace `com.myadidi` is already verified; see the nonsecret namespace evidence and target-scoped requirements in [the distribution contract](../DISTRIBUTION.md).

- Freeze the disposable P8 proof version.
- Add canonical group/version properties and record minimum JDK, Android, Kotlin, Swift, Xcode,
  iOS, macOS, Windows, and Linux requirements from the already verified toolchain baseline.
- Freeze Maven coordinates, POM identity, Git tag and release-asset naming, desktop package IDs,
  signing identities, and required release inputs.
- Add credential-free validation that versions and distribution metadata agree.
- Record verified Central namespace ownership and separate target-scoped credential readiness.
  Library probes must not require desktop Developer ID/notarization; those remain requirements
  for the macOS desktop publication path. Real authenticated probes require the appropriate
  explicit host inputs and are separate from ordinary CI and local artifact preparation.

P8-E adds no remote publication, remote Swift manifest, desktop application, or release claim.
An existing release XCFramework build and temporary local archive/consumer may establish
version consistency during preparation; they do not complete P8-G or remote distribution.
The owner-approved libraries-first decision defers desktop publication prerequisites from the
first library release. Desktop signing/notarization and matching-host acceptance remain required
for later desktop publication and overall P8 closeout; no other verification gate is waived.

### P8-F: Reproducible Maven publication and Kotlin consumers

Status: `In progress`, with credentialed acceptance pending. Unsigned metadata/inventory/consumers merged through PR #62. Local signing and the explicit Central publisher are implemented and fixture-tested; the publisher uses USER_MANAGED staging, durable shared journals and fixed-recipient hidden token entry. No real signing, authentication, upload or Portal acceptance has run. This does not block independent unsigned Apple packaging/publication; E/F completion and Maven distribution are not claimed.

- Configure the Kotlin Multiplatform root and every referenced JVM, Android, `iosArm64`, and
  `iosSimulatorArm64` publication with complete POM, sources, Central-compatible Javadoc, Gradle
  metadata where applicable, checksums, and host-supplied signing.
- Add an isolated local publication repository and validate its artifact inventory and metadata.
- Add standalone JVM and Android consumer fixtures that resolve only the injected Maven repository
  and public coordinate.
- Prove every variant referenced by root metadata exists while rejecting any documentation or
  sample that presents a Kotlin/Native publication as the supported Apple entry point.
- Add public API compatibility validation for the supported Kotlin surface.
- Keep remote credentials optional for deterministic checks and fail closed for remote commands.

Implemented validation routes are `./scripts/check-maven-distribution.sh local` (Mac publication graph,
checksums, docs/source inventory, Kotlin ABI, standalone JVM runtime and Android compilation), and
`local --android-runtime <emulator-serial>` for separate no-network Android construction/closure
acceptance. These remain unsigned local proofs; actual signing, Portal validation and public
resolution are not completed by this package preparation.

### P8-G: Reproducible Apple binary distribution

Status: Implementation locally verified; proposed acceptance awaits exact-head full/CI/independent review, guarded merge and main verification in the library candidate. Activated November 2 for independent SwiftPM work while F's private inputs are pending. The root manifest, archive/checksum, public API baseline and standalone local/remote consumers are implemented. A forced Release rebuild reproduced the canonical archive; the extracted consumer passed one unskipped runtime case and a generic-device app linked. This preparation evidence is not hosted consumption or authoritative G completion.

- Produce the release XCFramework ZIP deterministically enough to verify its contents, slices,
  public headers, debug-symbol policy, license, and SHA-256/SwiftPM checksums.
- Add the repository-root remote manifest while preserving the local development manifest.
- Add manifest parity, archive-layout, URL/version/checksum, and Swift public-surface checks.
- Add a standalone Swift consumer fixture that can target an injected remote package URL and tag.
- Keep generated XCFrameworks, ZIPs, DerivedData, and result bundles out of Git.

### P8-H: Compose desktop distribution preparation

Status: `Not started`.

- Prepare the P8-C Compose application for matching-host packaging without changing its accepted
  deterministic or live model-discovery behavior.
- Bind packaging to the public Kotlin artifact boundary and reject internal-source, included-build,
  or local-artifact shortcuts.
- Freeze package identifiers, icons, version mapping, maintainer/license metadata, runtime image,
  deterministic launch entry point, and checksum inputs.
- Retain deterministic controller tests and launch-inspection semantics in packaged builds.

### P8-I: Matching-host desktop packages and lifecycle proof

Status: `Not started`.

- Preserve the P8-C explicit live configuration, secure-store/session-only boundary, redaction,
  ownership, cancellation, and close behavior in packaged desktop lifecycle tests.
- Build DMG, MSI, and DEB packages on matching hosts and smoke-test the packaged deterministic mode
  without network or credentials.
- Exercise the packaged opt-in discovery and exact-model connection flow on each matching host only
  through already delivered provider/Gateway gates selected by affected-path routing.
- Prepare package checksums and the required signing/notarization path without publishing an
  immutable artifact.

### P8-J: Release-candidate freeze and publication (libraries first)

Status: `In progress` for the approved November 2 Apple candidate freeze. Independent engineering is prepared; final exact source/CI/merge/tagged rebuild gates remain. Maven credentialed operations may follow from the same accepted source/version after their owner handoffs, without blocking SwiftPM. No tag, hosted asset, Central deployment or published consumer proof is asserted by this status.

- Freeze the first exact library candidate only after Maven and Apple distribution-producing
  changes are complete. The deferred desktop candidate additionally requires P8-H/P8-I and its
  separately approved version/source. Finalize the remote Swift checksum and require a rebuild from
  the tagged head to reproduce it.
- Run the complete deterministic, API, packaging, secret and affected-live gates, exact-head
  ordinary CI and live policy, and independent exact-head review. Matching-host desktop package
  proof additionally applies when desktop publication is in scope. Existing desktop code checks
  remain part of ordinary verification. Keep the candidate pull request draft. Create no tag
  or immutable remote artifact yet.
- Guardedly merge the reviewed candidate, wait for the resulting `main` CI to pass, and prove the
  resulting squash commit has the identical Git tree as the reviewed PR head. The resulting `main`
  commit becomes the publication source identity; a tree mismatch invalidates the candidate.
- From a clean checkout of that accepted `main` commit, rebuild and revalidate every artifact, then
  create the approved P8 tag and GitHub prerelease. Upload the checksummed XCFramework for the
  library release; matching-source desktop packages apply only to a later approved desktop scope.
  Use the reviewed local release path; do not add a
  write-enabled publication workflow.
- Publish the same version and accepted `main` source identity to Maven Central, verify every
  required root and target publication, Javadoc/source artifact, checksum, and signature, then
  release the deployment.
- Record artifact URLs, version, source head, commands, dates, signing/notarization results, and
  proof limits without retaining credentials or build directories.

Maven publication requires namespace ownership, Portal credentials, signing material and Central
validation. SwiftPM publication independently requires the accepted source, remote manifest,
GitHub tag/assets and checksum agreement. Both ecosystems use the approved version and accepted
source; they need not be published simultaneously. Report their outcomes separately, and never
claim the combined release complete while either destination is unverified. Missing notarization and
matching-host package proof blocks desktop publication. None is a skipped success. A
failed immutable candidate is never overwritten; fixes use a new lower-than-alpha.1 candidate
version and repeat P8-J.

### P8-K: Remote clean-consumer and distribution proof

Status: `Not started`.

- Resolve the immutable public Maven coordinate from clean Linux, Windows, and macOS consumers.
- Resolve and compile the standalone Swift consumer solely from the public repository tag and
  release asset, then re-run the iOS simulator and generic-device sample links through that remote
  package boundary.
- Download the matching-head desktop packages, verify checksums/signatures, and smoke-test their
  deterministic no-secret mode on each matching host.
- Treat any remote resolution, checksum, signature, install, launch, or deterministic smoke failure
  as a failed candidate requiring a new version; never mutate the published candidate.

### P8-L: Distribution and host acceptance

Status: `Not started`.

- Reconcile copy-paste installation and first-use documentation with executable clean consumers.
- Verify the iOS and Android applications, Kotlin/JVM console, and Compose desktop application on
  Linux, Windows, and macOS through their public distribution boundaries.
- Re-run the accepted discovery states, `.unsupported`-only manual entry, supported-empty blocking,
  exact-model connection, cancellation/lifecycle, credential handling, and no-substitution
  assertions across every current host surface.
- Run exact-head deterministic, packaging, distribution, API, secret, affected-live, and complete
  host gates; then obtain exact-head CI and independent review.
- Close P8 only after the disposable Maven and Swift distributions remain publicly resolvable,
  matching-host desktop artifacts pass their recorded smokes, and the resulting `main` workflow
  passes.

P8-L must not publish `0.1.0-alpha.1` or activate P9 in the same change.

## Verification routing

Targeted commands become authoritative as their package lands:

- iOS sample deterministic states: `./scripts/test-ios-sample.sh`;
- existing iOS package/build/link gates: `./scripts/test-swift-package.sh`,
  `./scripts/build-xcframework.sh`, `./scripts/build-sample.sh`, and
  `./scripts/build-sample-device.sh`;
- Android sample behavior and consumer: `./scripts/tests/run-android-sample-test.sh` and
  `./gradlew :samples:android:consumerCheck`;
- Kotlin/JVM console behavior and runtime: `./gradlew :samples:jvm-console:consumerCheck` and
  `./gradlew :samples:jvm-console:run`;
- cross-platform sample parity: `./scripts/check-sample-parity.sh`;
- metadata/version validation: `./scripts/check-distribution-metadata.sh`;
- local Maven inventory and standalone consumers: `./scripts/check-maven-distribution.sh local`;
- public Central resolution: `./scripts/check-maven-distribution.sh remote <version>`;
- Apple archive and local manifest parity: `./scripts/check-apple-distribution.sh local`;
- remote Swift resolution at the configured approved tag: `./scripts/check-apple-distribution.sh remote`;
- Kotlin and Swift API compatibility: `./scripts/check-api-compatibility.sh`;
- desktop deterministic behavior: `./gradlew :samples:desktop:check`;
- matching-host desktop package: `./scripts/check-desktop-distribution.sh`; and
- affected provider/Gateway behavior: the existing `./scripts/check-live.sh <target>` routes.

Command names are contracts for the packages that introduce them; they do not exist at plan time.
Credential-free supported checks join the appropriate quick/full/CI gates only after they become
stable. Remote publication remains explicit and never joins ordinary CI or a Git hook.

## Release safety and proof limits

- Ordinary CI and pull-request workflows stay read-only and secretless. Do not add
  `pull_request_target`, merge automation, a PAT, or a write-enabled publishing token.
- Central, PGP, GitHub release, Apple signing, and notarization inputs remain host-owned release
  inputs. Commands validate presence without displaying values.
- Generated archives, frameworks, packages, installers, signatures, result bundles, logs, and
  credential files remain untracked.
- A local repository proves publication layout, not remote distribution. A GitHub Actions artifact
  proves a build, not public installation. A compiled package proves integration, not device or UI
  execution. Each claim requires its matching recorded proof.
- Physical iPhone behavior is supported as a claim only for an exact signed build with recorded
  install, launch, and interaction proof; simulator/build/link evidence alone cannot make that
  claim. P8 does not promise App Store distribution, Microsoft Store distribution, automatic
  updates, native desktop library targets, Gateway administration, or OpenKeyboard integration.
- The current P8 host scope is iOS, Android, and Kotlin/JVM console/Compose desktop on Linux,
  Windows, and macOS. JavaScript, Wasm, and additional Kotlin/Native or native desktop targets
  remain demand-driven and are not implied by P8 acceptance.

## Completion boundary

P8 completes only when all P8-A through P8-L packages are authoritative, the roadmap acceptance
criteria are satisfied, exact-head Release gates pass, the closing pull request merges through the
guarded path, and the resulting `main` workflow is verified. P9 activation is a later atomic
change based on that accepted distribution baseline.
