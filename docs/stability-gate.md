# Stability gate (issue #17)

No APK to owner until all green: unit/Robolectric, emulator touch-through,
avatar hides at 20 s with no window, synthetic ES voice activates once,
silence/noise/ambient never activate, mic duty <=17%, restart storm bounded
(<=25 restarts/10 min ambient), screenshots artifact non-empty.
Canary/internal only after gate; owner failures become regressions first.
