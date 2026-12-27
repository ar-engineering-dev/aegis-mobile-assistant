# AEGIS roadmap — GitHub issues (ready to publish)

Order is deliberate: stability gates every feature. Each owner-reported
failure becomes a regression test before any new APK. Reuse existing
open-source components; verify model/avatar licences before packaging.

## Labels

| Label | Colour | Meaning |
|---|---|---|
| `roadmap` | `5319e7` | Tracked roadmap item |
| `stability` | `d73a4a` | Blocks releases until green |
| `memory` | `0e8a16` | Local memory/search |
| `android` | `1d76db` | Android platform work |
| `speech` | `fbca04` | Wake word / STT / TTS |
| `avatar` | `c5def5` | Avatar UI |
| `llm` | `7057ff` | Local language model |
| `blocked:licence` | `b60205` | Waiting on licence verification |
| `good-first-issue` | `7057ff` | Small, well-scoped |

## Milestones

1. `M0 Stability gate` — no feature work merges until green.
2. `M1 Local data` — FTS5, WorkManager, Room.
3. `M2 Speech` — sherpa-onnx KWS/VAD, Kokoro TTS.
4. `M3 Presence` — TalkingHead avatar.
5. `M4 Local intelligence` — llama.cpp + small Qwen3.

## Issues

### 1. [Roadmap] Stability gate: avatar, microphone, restart storms
- Labels: `roadmap`, `stability`, `android`
- Milestone: `M0 Stability gate`
- Problem: avatar/bubble must never block touches or stay full-screen;
  microphone duty-cycle must stay low; recogniser restarts must not storm.
- Acceptance: emulator CI green incl. touch-through, avatar hides after
  20 s leaving no window, ambient noise/silence never activates the
  recogniser, synthetic Spanish voice activates exactly once per command,
  screenshots artifact present. Canary/internal before any wider release.

### 2. [Roadmap] Semantic memory search with SQLite FTS5
- Labels: `roadmap`, `memory`, `good-first-issue`
- Milestone: `M1 Local data`
- Problem: keyword search over local memories is shallow.
- Acceptance: FTS5 virtual table + migration, prefix/ranked search,
  unit + Robolectric tests, no new heavy dependency. SQLite is public domain.

### 3. [Roadmap] Reliable deferred work with AndroidX WorkManager
- Labels: `roadmap`, `android`
- Milestone: `M1 Local data`
- Problem: hand-rolled deferred scheduling vs battery/network constraints.
- Acceptance: WorkManager (Apache-2.0) for deferrable tasks/retries;
  exact-time reminders stay on AlarmManager; tests for constraints/backoff.

### 4. [Roadmap] Migrate local data to AndroidX Room
- Labels: `roadmap`, `android`, `memory`
- Milestone: `M1 Local data`
- Problem: manual SQL, no versioned migrations or compile-checked queries.
- Acceptance: Room (Apache-2.0), migration from current SQLite tested with
  anonymised fixture data, no data loss on upgrade, DAO tests green.

### 5. [Roadmap] Real wake word: sherpa-onnx KWS + VAD
- Labels: `roadmap`, `speech`, `blocked:licence`
- Milestone: `M2 Speech`
- Problem: burst-loop recognition is costlier than dedicated KWS/VAD.
- Acceptance: Spanish model weights licence verified from official source
  before packaging; AAR/model size and Pixel battery measured in CI/canary;
  wake activates recogniser once, noise never does. Code: Apache-2.0.

### 6. [Roadmap] Natural offline voice: Kokoro-82M via sherpa-onnx
- Labels: `roadmap`, `speech`
- Milestone: `M2 Speech`
- Problem: platform TTS quality for ES/JA.
- Acceptance: exact model/voice licence verified (Kokoro Apache-2.0),
  download-on-demand (not bundled), latency/battery measured, fallback to
  platform TTS, echo suppression still passes.

### 7. [Roadmap] Humanoid avatar with TalkingHead
- Labels: `roadmap`, `avatar`, `blocked:licence`
- Milestone: `M3 Presence`
- Problem: shield avatar lacks gestures/lip-sync.
- Acceptance: TalkingHead (MIT) in WebView, CC0 avatar verified,
  ES/JA viseme module, performance budget on Pixel-class emulator,
  overlay/bubble stability gate (issue 1) still green.

### 8. [Roadmap] Local conversation: llama.cpp + small Qwen3
- Labels: `roadmap`, `llm`
- Milestone: `M4 Local intelligence`
- Problem: no free-form local conversation.
- Acceptance: llama.cpp (MIT) + Qwen3 0.6B/1.7B (Apache-2.0),
  deterministic parser still owns actions, RAM/heat/battery measured,
  download-on-demand, no hallucinated actions executed.

## Avoid

Piper (GPL-3.0 engine), non-commercial openWakeWord models, copying
GPL-3.0 assistant code into this MIT repo.

## Publishing

Run `scripts/create-roadmap-issues.sh` once (requires `gh` authenticated
with repo scope). It creates labels/milestones idempotently, then one
issue per section above. Re-running creates duplicates — check first.
