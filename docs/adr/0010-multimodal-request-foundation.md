# ADR 0010: Versioned typed-content request foundation

- Status: Proposed in the P10-A implementation candidate
- Date: 2026-11-05
- Milestone: P10-A (MEDIA-01 / MEDIA-02)

## Context and scope

The latest November 5 request selects sequential image/audio delivery before on-device work. This candidate
implements only the media contract foundation. It preserves the released V1 text API, one Kotlin
client and one Swift façade. P8/P9 are not declared complete; the candidate roadmap records the scoped
sequential reprioritization, pausing unfinished P8 and retaining P9 acceptance. No provider media path, runtime, upload or live media request is activated.

V1 ignores unknown ordinary fields and accepts only text input. Media therefore cannot be an
optional unknown field in a V1 request: an older reader could silently discard it. Replacing V1's
required string content with an array would also break released callers and serialized requests.

## Decision

Add `UniversalAiContentRequest` alongside the unchanged `UniversalAiRequest` on the same clients.
The new request family has `contractVersion: "2"`; V1 decoders continue to reject that major.
Its ordered input items contain a role and an ordered content-part array. Parts are text, image
or audio. Unknown part/source kinds fail explicitly. Existing V1 constructors, serializers,
fixtures and outputs remain unchanged. This is an explicit request-family version boundary:
responses and stream events retain their unchanged V1 models/version, not an implicit cross-major
conversion or negotiation mechanism.

A text-only typed request delegates to the existing text pipeline. Adjacent text parts inside one
logical input item concatenate in original order with no inserted separator or normalization;
roles and item order remain unchanged. Every request containing image/audio currently fails
with the fixed `unsupported_media` validation error before engine dispatch or credential lookup.
No media is converted to text. A future provider package must replace that rejection only for a
proved provider/endpoint/model/source/task intersection.

### Prepared bytes and limits

The initial source is immutable, defensively copied caller-prepared bytes. No file path, URL,
provider upload ID, stream callback, one-shot source or connector-managed storage is supported.
The request owns its immutable snapshot; host-owned original buffers are never mutated or closed.
Accessors return snapshots. Standard descriptions redact content and encoded bytes. Explicit
serialization intentionally returns a media-bearing string owned by the caller; never log it.

Initial conservative bounds are:

- 64 input items and 64 total parts; every input contains at least one part;
- nonblank, well-formed text, at most 256 KiB per part and per logical input after concatenation;
  blank admission uses Unicode `White_Space`, including U+0085, plus U+001C–U+001F so every
  admitted value can lower through the unchanged V1 path on every target;
- nonempty image/audio data, at most 256 KiB per part;
- at most 512 KiB aggregate raw media plus UTF-8 text;
- image MIME labels `image/jpeg` and `image/png`; audio `audio/wav` and `audio/mpeg`;
- image/audio only in user-role items; text retains V1's raw-preserving role behavior;
- optional paired positive image width/height up to 4096 each, and optional positive audio
  duration up to 60 seconds; these are host-supplied hints, not decoded-content validation;
- the existing 1 MiB canonical JSON document/depth/node guard remains authoritative, including
  base64 expansion, target/options/extensions and all other envelope overhead.

MIME allowlisting validates the declared label, not the full media stream. The connector does
not decode, transcode, remove metadata or attest decoded dimensions/duration. P10-B/C must define
actual format validation and decoded-resource admission before media can become dispatchable.
Base64 length is bounded before decoding; malformed/noncanonical encodings and unsupported
references fail with fixed errors. The codec never includes offending values in diagnostics.

### Capabilities and execution

Expose distinct raw-preserving capability names for image input, audio input, transcription and
audio understanding. Current adapter paths declare media unsupported; missing/unknown model
support never upgrades a path to supported. Adding names delivers no provider capability.

The same clients expose data-only `mediaCapabilities` snapshots for the selected target and the
host's prepared-byte readiness. Each of the four distinct tasks separates model/endpoint evidence,
connector evidence and host readiness. In P10-A upstream evidence is **unknown** and every installed
media translator is **unsupported**; this says nothing about an upstream model's inherent ability.
Effective support requires all affirmative layers. An authoritative unsupported layer takes
precedence, missing evidence stays unknown, and otherwise a not-ready host stays not ready.

Snapshots are scoped to an opaque per-client identity plus the exact target and readiness.
Endpoint, API and adapter configuration cannot mutate in the current client: replacing a client
invalidates its snapshots. Hosts must refresh after selection/preparation/resource changes and
can check `isCurrent` with their latest selection/readiness. There is no capability cache,
model-generated self-discovery or network/credential lookup. A snapshot is informational and is
never accepted as dispatch authority. Requests evaluate fresh task evidence; unknown and not-ready
states fail with `media_capability_unknown` and `media_not_ready`, distinct from `unsupported_media`.
Prepared request constructors establish byte-source readiness only, not capture, codec validity or
provider readiness. Future adapter packages must supply exact model/endpoint/API/source evidence
and translator proof before any task can be reported supported.

Both response and stream entry points preserve cancellation and closed-client behavior. Streaming
preflight produces either an ordinary text snapshot or a sanitized failure before returning a
Kotlin cold Flow, so a rejected media request is not captured by its reusable closure. Swift keeps
its existing eager, single-consumer AsyncThrowingStream semantics and preflights media before
delegating only a lowered text snapshot to that implementation. Connector-owned
operation state retains no media after rejection/termination. Callers remain responsible for
retained request objects, serialized strings and host buffers; secure erasure of every managed
copy is not promised.

## Alternatives

- Unknown V1 media fields: rejected because old readers can ignore them.
- Replacing V1 constructors/wire shape: rejected because the text API is released.
- Separate media client or provider DTOs in host APIs: rejected by the product boundary.
- Detached model types without client preflight: rejected because they do not prove dispatch safety.
- URLs/uploads/streaming sources now: deferred until ownership, replay and fetching policies exist.
- New response/stream envelope major: unnecessary for this request-only foundation; no new media
  output or operation-result format is introduced.

## Required proof and limits

Retain every V1 fixture and public consumer path. Validate V2 schema/codec agreement, strict major
and discriminator handling, ordering, bounds, defensive copying and redacted diagnostics. Prove
zero engine/credential/transport dispatch for unsupported media for response and stream calls,
closed-client and cancellation behavior, and equivalent Swift/Kotlin results. Compile public
host consumers and review API baseline additions deliberately. Synthetic in-memory test data
establishes contract behavior, not valid media decoding or provider/image/audio quality.

No live provider-media, transcription, on-device, physical-device or distribution proof is claimed.
