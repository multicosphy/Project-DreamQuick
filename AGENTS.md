# DreamQuick Agent Guide

## Start Here
- This is a multi-module Android/Kotlin project for the DreamQuick local-first dream journal app.
- Before changing code, read `README.md`, `工程prd/NEXT_CHAT_BOOTSTRAP.md`, and `工程prd/IMPLEMENTATION_STATUS.md`.
- For architecture-sensitive work, also read `工程prd/Doc 01-android_项目模块依赖图与模块职责清单_v_0.md` and the task-specific contract under `工程prd/`.
- Inspect `git status --short` before editing. The worktree may contain user changes; do not revert unrelated files.

## Repo Layout
- `app/`: application entry point, dependency wiring, navigation, global assembly.
- `core/audio/`: recording, playback, Sherpa-ONNX ASR, transcript text post-processing.
- `core/common/`: shared result/error/time/text utilities.
- `core/database/`: Room database, DAO, entities, mappers, repository implementations.
- `core/datastore/`: DataStore-backed settings.
- `core/domain/`: repository contracts, use cases, domain interfaces.
- `core/model/`: shared model and enum types.
- `core/ui/`: shared Compose UI primitives and theme.
- `feature/*/`: feature screens and ViewModels; features call use cases and must not depend on DAO or platform implementation details.
- `工程prd/`: PRD, architecture contracts, status handoff notes, and diagnostics.

## Environment
- Use Windows PowerShell commands by default.
- Android SDK and JDK 17 are required. `gradle.properties` currently pins `org.gradle.java.home` to `C:\\Program Files\\Microsoft\\jdk-17.0.18.8-hotspot`.
- Gradle wrapper version is defined in `gradle/wrapper/gradle-wrapper.properties` as Gradle 8.7.
- Git LFS is required for `*.onnx` model assets. `.gitattributes` stores ONNX files through LFS.

## Commands
- Build debug APK: `.\gradlew.bat :app:assembleDebug`
- Compile selected modules quickly: `.\gradlew.bat :feature:home:compileDebugKotlin :feature:record:compileDebugKotlin :feature:history:compileDebugKotlin :feature:detail:compileDebugKotlin`
- Run all unit tests exposed by Gradle: `.\gradlew.bat test`
- Run focused unit tests used by recent work: `.\gradlew.bat :core:common:test :core:domain:test :feature:home:testDebugUnitTest :feature:history:testDebugUnitTest`
- Run Android lint: `.\gradlew.bat lint`
- Inspect available tasks: `.\gradlew.bat tasks --all --console=plain`
- There is no separate formatter or typecheck plugin in this repo. Formatting follows `.editorconfig`; type checking is covered by Kotlin/Android compile tasks.

## Engineering Constraints
- Keep the main record flow reliable: record -> save `dream_entry + dream_audio_asset` -> visible in history.
- Transcript, AI, and review failures must not corrupt or block the saved dream record.
- `feature-*` modules must not directly access Room DAO, filesystem implementation classes, platform recording/playback/ASR classes, or AI engine implementations.
- Keep ASR implementation details in `core/audio`; do not move text post-processing or punctuation rules into UI screens.
- Keep repository interfaces and use cases in `core/domain`; data-layer transactions belong in `core/database` repository implementations.
- Preserve both raw transcript text and normalized/processed transcript text.
- Do not expand into RAG, cloud sync, background job queues, or knowledge-base interpretation unless a task document explicitly authorizes it.
- Do not treat `工程prd/P1_codex_stream_url_connection_diagnostics.md` as an app runtime bug; it documents a Codex/compact/network issue.

## Generated And Local Files
- Do not edit generated build outputs under `.gradle/`, `build/`, or any `**/build/` directory.
- Do not commit `local.properties`, IDE state, APK/AAB outputs, native build outputs, or local Codex/editor state covered by `.gitignore`.
- Do not replace or re-download Sherpa model assets unless the task explicitly targets ASR asset management.
- If deleting files, move them to the system recycle bin only; do not permanently remove files.

## Verification Expectations
- For documentation-only changes, run `git diff --check` at minimum.
- For Kotlin or Gradle changes, run the narrowest relevant compile/test command, then broaden when the touched area is shared or app-level.
- For UI text or Compose behavior changes, compile the affected feature module. Use a real phone only when behavior genuinely depends on device audio, JNI, permissions, or runtime rendering.
- If Gradle needs network access for wrapper or dependencies and sandboxing blocks it, report the blocker or request escalation instead of silently skipping verification.

## Done When
- The implementation matches the user request and the relevant `工程prd/` contract.
- Module boundaries above are preserved.
- Relevant build/test/lint checks have been run, or blockers are explicitly listed.
- The final response names changed files, verification commands, results, remaining blockers, and useful follow-up.

<!-- BEGIN AUTO-MANAGED: repo-agents-maintainer -->
## Local Verification Constraints
- Current setup supersedes the historical environment and handoff notes above. Use `JAVA_HOME` for JDK 17. The project no longer pins a workstation path. The legacy `工程prd/` archive is local-only. In a clean checkout read `README.md`, `docs/BUILD.md`, `docs/ARCHITECTURE.md` and `docs/DEVICE_CHECKS.md` for setup, contracts and acceptance checks.
- A fresh checkout builds preview APKs without Git LFS or weights. For store bundles or local packs only, run `python tools/fetch_models.py all` and `:app:verifyModelInputs`. Keep pinned revisions, byte counts and SHA-256 checks in sync between the fetcher, pack builder, Gradle verifier and Android model importer. Keep model inputs, phone captures, personal notes and signing files out of Git.
- Preserve word order, raw transcripts and manual edits. Use silence evidence only when token offsets align. Legacy formatting is a reading copy and must not write on read. Test text and pause handling in `:core:audio:testDebugUnitTest` and the display and queue paths in `:core:domain:test`.
- Keep sentence-level retrieval experiments reproducible in `tools/eval/`. A temporary clue may retrieve passages but cannot be quoted as journal text. Keep linked and hidden pairs separate from the three suggestions. Changes to ranking require tests against same-setting counterexamples and no-match cases.
- Build versions are authoritative in `gradle/libs.versions.toml` and `gradle/wrapper/gradle-wrapper.properties`: API 36, AGP 8.10.1 and Gradle 8.11.1 replace the earlier Gradle 8.7 environment note; JDK 17 remains required.
- Sherpa is resolved only from its official versioned release through the restricted Ivy repository; `:core:audio:verifySherpaArchive` checks its SHA-256 before compilation. Update the version and audited checksum together, never mix JNI libraries from different releases.
- Check packaged 64-bit ELF LOAD and RELRO alignment with `python tools/check_native_alignment.py <archive>`; add `--zipalign <SDK zipalign executable>` for APK ZIP alignment. LOAD alignment alone is insufficient. Run the verifier tests with `python -m unittest discover -s tools -p test_native_alignment.py`. These checks do not replace 16 KB device execution.
- Release gates include `:app:assembleRelease :app:bundleRelease :app:lintRelease`. Unsigned release artifacts are not publishable releases; never substitute a debug signing key for the owner's release signing setup.
- Store Release targets arm64-v8a. Default Debug retains arm64-v8a, armeabi-v7a and x86_64. The x86 Sherpa binary conflicts with the embedding runtime. Never use pickFirst to mask that conflict. Use `-PphonePreview=true :app:assembleDebug` for an arm64 side-by-side trial with an isolated application ID.
- For the Lite debug preview add `-PlightPreview=true` to the phone preview command. Lite omits native inference and model installation. Preserve capture, playback, writing, keyword search and removal of retained model files. Both previews share their signing identity and application ID. Upgrade Lite to the higher-code enhanced preview in place. Never uninstall to switch builds on a user's phone.
- Base APKs exclude weights. `dream_speech` and `dream_semantics` contain on-demand Play AI packs. Check local ZIPs and packaged assets via `python tools/build_offline_packs.py <output> --check <apk> <aab>`. Keep size, tokenizer, hash, license and model/embedding versions consistent.
- `core/embedding` loads a verified local model. Run `:core:embedding:verifyOrtArchive :core:embedding:testDebugUnitTest` and consult its README for real-model host evaluation. Similarity is a retrieval aid, never an automatic interpretation.
- DataStore upgrades must pass the legacy fixture read test in `:core:datastore:testDebugUnitTest`. The full update/reopen test belongs to `:core:datastore:connectedDebugAndroidTest`: Android JVM stubs report SDK_INT=0 and take the legacy rename path, which is not representative of the app's API 26+ storage path. Compilation alone does not pass the persistence test.
- ASR PCM conversion must stay bounded and cancellation-aware. Synchronous JNI resources remain owned until native calls return. Readiness checks do not initialize recognizers. Recognition, embedding and model replacement use the shared InferenceGate mutex. Check packaged 64-bit native libraries in each release artifact.
- Capture is the public start destination. Protect existing entries, recovery controls, restored drafts and settings with the privacy session. Keep new capture accessible without displaying private content. Maintain both Chinese and English UI text independently of the entry language.
- Post-save transcription uses Room plus JobScheduler. Scheduling and inference failure must preserve recordings. Validate queued, canceled and interrupted work, including notification stop and retry, independently of any open detail screen.
- Wake preference writes, broadcast replans, and delivered reminders must share the application-scoped WakeReminderCoordinator; do not schedule from an independently read stale preference snapshot.
- The recording foreground service owns microphone commands; feature ViewModels observe shared session state through the domain controller. Page disposal must not stop or discard an active recording.
- Persist the prepared recording ID, time and audio path before acquiring the microphone. Recovery tickets must remain backward-readable; do not treat an unsealed or missing file as a completed recording. Process interruption preserves the ticket/audio, while explicit user discard is a separate operation.
- Recovery tests must cover a new store instance after completion-index failure, not only the in-memory retry buffer. Native media inspection still requires Android runtime verification; it is not M4A repair or proof that every encoded frame is intact.
- Settings read failures must propagate instead of emitting empty defaults. Do not schedule/cancel reminders from an unreadable settings snapshot or allow saving default UI fields before a successful load.
- Do not install or run an Android emulator on this workstation. Use local compilation, JVM tests, static checks, and AndroidTest compilation first; batch necessary Android runtime checks into an explicit real-device session with the user.
- AndroidTest compilation is not migration or device-test execution. Report these separately.
- Preserve explicit Room migrations, including 9 to 10, and the `userBody > edited > normalized > raw` text priority. Journal queries must include text-only entries. Removing source audio retains user text and deleting a dream must clear its derived vectors and associations.
- Prefer one Gradle worker and in-process Kotlin compilation for local validation when memory is constrained. Do not launch concurrent Gradle builds.
- Do not commit, push, or delete real user data without an explicit request.
<!-- END AUTO-MANAGED: repo-agents-maintainer -->
