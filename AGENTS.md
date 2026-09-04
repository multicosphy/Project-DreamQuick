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
