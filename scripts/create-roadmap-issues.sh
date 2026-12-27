#!/usr/bin/env bash
# Create AEGIS roadmap labels, milestones and issues. Run once.
# Requires: gh authenticated with repo scope. See docs/roadmap.md.
set -euo pipefail
REPO="${1:-ar-engineering-dev/aegis-mobile-assistant}"

label() { gh label create "$1" --repo "$REPO" --color "$2" --description "$3" --force; }
label roadmap 5319e7 "Tracked roadmap item"
label stability d73a4a "Blocks releases until green"
label memory 0e8a16 "Local memory/search"
label android 1d76db "Android platform work"
label speech fbca04 "Wake word / STT / TTS"
label avatar c5def5 "Avatar UI"
label llm 7057ff "Local language model"
label "blocked:licence" b60205 "Waiting on licence verification"
label good-first-issue 7057ff "Small, well-scoped"

milestone() {
  gh api "repos/$REPO/milestones" -f title="$1" -f description="$2" >/dev/null 2>&1 || true
}
milestone "M0 Stability gate" "No feature work merges until green"
milestone "M1 Local data" "FTS5, WorkManager, Room"
milestone "M2 Speech" "sherpa-onnx KWS/VAD, Kokoro TTS"
milestone "M3 Presence" "TalkingHead avatar"
milestone "M4 Local intelligence" "llama.cpp + small Qwen3"

issue() { # title labels milestone body
  gh issue create --repo "$REPO" --title "$1" --label "$2" --milestone "$3" --body "$4"
}
issue "[Roadmap] Stability gate: avatar, microphone, restart storms" \
  "roadmap,stability,android" "M0 Stability gate" \
  "Avatar/bubble never blocks touches or stays full-screen; mic duty-cycle low; no recogniser restart storms. Acceptance: emulator CI green (touch-through, hide after 20s leaving no window, noise/silence never activates, synthetic ES voice activates once), screenshots artifact, canary before wider release."
issue "[Roadmap] Semantic memory search with SQLite FTS5" \
  "roadmap,memory,good-first-issue" "M1 Local data" \
  "FTS5 virtual table + migration, prefix/ranked search, unit + Robolectric tests, no heavy dependency."
issue "[Roadmap] Reliable deferred work with AndroidX WorkManager" \
  "roadmap,android" "M1 Local data" \
  "WorkManager (Apache-2.0) for deferrable tasks/retries; exact reminders stay on AlarmManager; constraint/backoff tests."
issue "[Roadmap] Migrate local data to AndroidX Room" \
  "roadmap,android,memory" "M1 Local data" \
  "Room (Apache-2.0), versioned migration from current SQLite tested with anonymised fixtures, no data loss, DAO tests."
issue "[Roadmap] Real wake word: sherpa-onnx KWS + VAD" \
  "roadmap,speech,blocked:licence" "M2 Speech" \
  "Verify Spanish model weights licence from official source before packaging. Measure AAR/model size and battery; wake activates once, noise never."
issue "[Roadmap] Natural offline voice: Kokoro-82M via sherpa-onnx" \
  "roadmap,speech" "M2 Speech" \
  "Verify exact model/voice licence; download-on-demand, latency/battery measured, platform TTS fallback, echo suppression passes."
issue "[Roadmap] Humanoid avatar with TalkingHead" \
  "roadmap,avatar,blocked:licence" "M3 Presence" \
  "TalkingHead (MIT) WebView, verified CC0 avatar, ES/JA visemes, performance budget, stability gate still green."
issue "[Roadmap] Local conversation: llama.cpp + small Qwen3" \
  "roadmap,llm" "M4 Local intelligence" \
  "llama.cpp (MIT) + Qwen3 0.6B/1.7B (Apache-2.0); deterministic parser owns actions; RAM/heat/battery measured; download-on-demand."
echo "Roadmap issues created in $REPO"
