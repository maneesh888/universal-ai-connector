# P10 local image proof of concept

Date: 2026-11-09 (experiment); rebased onto merged P10-A (`8e98557`) on 2026-12-19.

## Scope and status

This is an experimental, internal-only image path layered on the merged P10-A foundation. It does
not complete P10-B, activate production image support, complete P10, or activate the P11 native/mobile
runtime track. Normal Kotlin and Swift clients continue to report media unsupported and reject it
before credentials or network dispatch.

The experiment extends the internal engine seam and the existing OpenAI-compatible adapter with
one non-streaming image request path. Its opt-in JVM harness supplies independently checked
model/endpoint evidence and exercises the same public typed request and canonical response
boundaries. The harness is not a supported public configuration or application integration API.
There is no new provider registration, automatic model discovery heuristic, upload, URL fetching,
model download, remote fallback, credential loading, or paid API use.

## Exact proposed live intersection

- Provider: existing `openai-compatible` adapter, local Ollama HTTP server.
- API: `POST http://127.0.0.1:11434/v1/chat/completions`.
- Runtime: Ollama `0.40.11`.
- Model: installed `gemma4:e2b`, digest
  `7fbdbf8f5e45a75bb122155ed546e765b4d9c53a1285f62fd9f506baa1c5a47e`.
- Input: caller-prepared PNG bytes, sent as ordered `image_url` data-URL content parts.
- Output: a canonical text answer, not image generation, OCR, segmentation or object detection.
- Host: JVM on this Mac. This is server inference on the same machine, not a native on-device
  adapter for Android or iOS.

Read-only `/api/version`, `/api/tags`, and `/api/show` inspection confirmed the runtime, installed
model digest and size, and advertised `vision` and `audio` capabilities. Advertisement alone is
not successful inference. A changed version, model, digest, missing vision evidence, remote-model
route, or insufficient disk readiness fails the live harness before generation.

## Translation and safety limits

The internal image translator preserves message/part order, generation parameters and exact model
selection. It accepts only canonical PNG/JPEG prepared inputs with matching magic bytes, and a
plain-text answer format. Signature checks reject obvious MIME spoofing, not every malformed
image. Hosts still own decoding, size/dimension truth, metadata removal and preprocessing. The
P10-A per-part 256 KiB, total 512 KiB, part-count and encoded-envelope limits remain unchanged.

Audio, media streaming, request extensions and other unsupported shapes fail without credential
or transport dispatch. Generated responses retain the existing canonical validation, model-match
check and sanitized error mapping. The experiment adds no retry or caching. Managed-runtime
buffers are request-scoped; secure erasure of every temporary/base64 copy is not claimed.

The live test disables redirects and has no alternative endpoint. It generates PNG fixtures in
memory and retains only SHA-256, byte counts, latency, token usage and success booleans. It does
not retain media, prompts, response text, model paths, raw provider payloads or credentials.

## Verification routes

Deterministic behavior and regressions:

```sh
./gradlew :bridge:jvmTest
./scripts/check.sh --quick
```

Explicit local inference only, never run by normal JVM, quick/full or provider-live gates:

```sh
./gradlew :bridge:localImagePocTest
```

The live rubric is fixed before generation: three different 256-pixel synthetic images contain a
large red, blue or green square on white. The identical neutral question asks the color, without
naming the expected answer. Every response must stop normally, match the exact target, contain the
correct color and none of the other fixture colors, and report token usage. The run makes at most
three generation requests, with no retry, a 512-output-token request budget and bounded timeouts. Both preflight and inference use
cancellable transport; file-metadata checks remain local synchronous operations.
One success cannot establish a broad vision quality claim.

Deterministic tests cover ordered text/image translation, PNG/JPEG data URLs, unchanged text wire
shape, audio/spoofed-signature rejection, public-client fail-closed behavior, stale or missing model
evidence, model substitution, cancellation, close, repeated/concurrent requests, redaction and no
redirect. Existing contract tests continue to own size, role and aggregate bounds.

## Observed results

Historical record: the live run below used a local Ollama runtime and model that are not installed on
the current development machine, and it has not been repeated since the rebase. Deterministic tests
run on every change; the live proof is not re-established by this document.

On 2026-11-09 the explicit local task passed all three image assertions through the connector,
with no retry. Runtime/model/digest checks passed before each request and after the run. The JVM
suite passed 400 tests, including 13 new deterministic image cases. Repository hygiene passed.
This dated live-run record does not assert later checks. The final task report records any
subsequent quick-gate, review and commit evidence.

| Synthetic fixture SHA-256 | PNG bytes | Latency | Input/output tokens | Result |
|---|---:|---:|---:|---|
| `ccd9098901c023a477340ce4d6f3b3b957ff48be6437f723cf1d50d532d5dac1` | 1476 | 6897 ms | 118 / 113 | Pass |
| `654e40cf9c48f9a99d506cb4491d26ca70d7a1820aba23c5366caae28da77c5f` | 1478 | 1319 ms | 118 / 113 | Pass |
| `897a4f55dca80a36f64b099b10f1aa1cd93f0ff53e3251f7972f44f97b065081` | 1909 | 1784 ms | 118 / 157 | Pass |

This proves only the pinned local PNG/color-question intersection and canonical response mapping.
JPEG has deterministic translation evidence, not a live model quality result. No Swift application,
iOS/Android device media inference, cloud media, audio, streaming media, full release/CI or merge
acceptance is established. The local proof used the working candidate tree, not a committed
exact-head release gate.

The system volume had approximately 6.1 GiB free before model loading and 2.7 GiB afterward; the
actual VM mount showed three 1 GiB swapfiles modified during inference, while no model files
changed. Swap growth is the supported explanation; exclusive attribution to this model versus
concurrent processes cannot be established without a pre-run swap baseline. Every preflight retained at least 2 GiB free. Builds use
existing external-SSD caches. No model download, filesystem cleanup or service setting was changed.
Free space subsequently recovered to 3.7 GiB without cleanup. The quick gate was deliberately
interrupted before memory-heavy stages while the model remained resident. No manual unload, kill
or deletion was performed. Read-only inspection later confirmed the model expired naturally and
no models remained loaded; system free space was then 3.7 GiB. Further inference should recheck
resource headroom rather than extrapolating from this run.

## Audio and cloud follow-up

The installed model advertises audio, and the version-pinned Ollama compatibility implementation
accepts `input_audio` with base64 `data`; its upstream integration test uses WAV. No connector audio
translation or audio inference is delivered by this image experiment. A future bounded experiment
must select transcription versus audio-grounded understanding and define its own rubric before
running. A transcript alone does not establish audio understanding.

OpenAI Responses, Anthropic, OpenRouter and remote generic endpoints are not proved by this local
run. A provider/media route requires its own exact endpoint/model evidence, deterministic mapping,
credential/payment authorization where applicable, and targeted live proof.

## Sources

- [Ollama OpenAI compatibility](https://docs.ollama.com/api/openai-compatibility)
- [Ollama 0.40.11 image/audio conversion](https://github.com/ollama/ollama/blob/v0.40.11/openai/openai.go#L651-L682)
- [Ollama 0.40.11 audio integration fixture](https://github.com/ollama/ollama/blob/v0.40.11/integration/audio_test.go#L181-L205)
- [P10 source plan](../plans/multimodal-inputs.md)
- [P10-A compatibility and ownership decisions](../adr/0010-multimodal-request-foundation.md)
