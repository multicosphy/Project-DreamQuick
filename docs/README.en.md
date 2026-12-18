<h1 align="center">DreamQuick</h1>
<p align="center">A bilingual dream journal for Android. Record a few words on waking and come back to them later.</p>
<p align="center"><a href="../README.md">简体中文</a> · <a href="BUILD.md">Build guide</a> · <a href="ARCHITECTURE.md">Architecture</a> · <a href="../tools/eval/README.md">Retrieval experiments</a></p>

![From voice capture to side-by-side reading. Design preview with fictional entries.](images/morning.png)

> I was back at that station. I couldn't see the end of the platform in either direction.

**Before the dream fades.** Tap the moon to record, tap again to save, or write in silence. The home screen keeps old entries out of sight. Transcription can finish after you leave the page.

**When you return.** Replay a recording and add details. The original transcript remains available. New recordings use word timings, quiet intervals and phrasing to suggest punctuation. The app never automatically rewrites your story.

**Across nights and languages.** Search for a phrase or try a clue like “I couldn't make it stop.” Compare the original passages, link two entries, or hide a match. A shared location can outweigh an entirely different outcome. Our [tests](../tools/eval/mmarco/README.md) include an example where a larger reranker made that problem worse.

## Run the preview

Use a JDK 17 installation, Android SDK 36 and an ARM64 phone running Android 8.0 or newer. The first build downloads its dependencies. From the repository root on macOS or Linux, choose one build.

```sh
./gradlew -PphonePreview=true -PlightPreview=true :app:assembleDebug
./gradlew -PphonePreview=true :app:assembleDebug
```

On Windows, use `.\gradlew.bat`. Both builds write to `app/build/outputs/apk/debug/app-debug.apk`. The enhanced preview upgrades Lite in place with the same signing key. Do not uninstall the app to switch versions.

Recording, playback, writing, text search and manual links work without model downloads. To add offline transcription (243 MB) or semantic search (127 MB), run the following with Python 3.9+ and import the desired ZIP under **Settings → Offline models and storage** in the enhanced preview.

```sh
python tools/fetch_models.py all
python tools/build_offline_packs.py build/offline
```

Audio, notes and the search index stay in app-private storage. The optional journal lock uses the phone's credentials. There is no cloud backup or separate encryption key for journal files. Uninstalling can erase your entries. This preview uses a debug signature and is intended for testing with fictional content.

The interface previews show fictional entries. [Font and model notices](BUILD.md#来源与许可) are included in the repository.
