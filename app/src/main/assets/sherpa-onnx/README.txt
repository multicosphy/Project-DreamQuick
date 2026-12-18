DreamQuick · speech model inputs

The normal APK does not include model weights. To prepare an optional transcription
pack, run these commands at the project root with Python 3.9 or newer.

    python tools/fetch_models.py speech
    python tools/build_offline_packs.py build/offline --only speech

The first command checks out missing files from a pinned Hugging Face revision.
It verifies the size and SHA-256 of model.int8.onnx and tokens.txt, and refuses
to overwrite conflicting files. The second command produces DreamQuick-speech.zip.

Use Settings → Offline models and storage in the enhanced preview to import the ZIP.
See docs/BUILD.md for the store bundle, verification steps and upstream notices.
