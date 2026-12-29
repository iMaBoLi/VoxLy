# Web test version

Intent: try VoxLy and find bugs while no phone build is possible, on Railway, with the same look and features.

Approaches: (a) tinyasr compiled to WebAssembly, recognition in the browser, Railway only serves files (chosen: same engine, audio stays on the device, no server cost); (b) recognition on the server (audio leaves the device, pays per use); (c) Compose for Web (the app uses Android APIs throughout, so it would be a rewrite anyway).

Limits: the UI and app logic are a JavaScript port, so Kotlin-only bugs do not show here; the floating microphone works only in the built-in test chat; recognition runs on one thread.
