# AndroidAssistant (Linodx)

> An **on-device AI coding agent for Android** — chat with an LLM that can actually read & edit your files, run real shell commands through Termux, browse/unpack APKs, and manage a coding environment, all from your phone.

Bring your own API key (Gemini / DeepSeek / MiniMax / OpenAI-compatible providers), pick an access mode, and let the agent do real work on the device — not just talk.

![license](https://img.shields.io/badge/license-MIT-blue) ![platform](https://img.shields.io/badge/platform-Android%206.0%2B-green) ![ui](https://img.shields.io/badge/UI-Jetpack%20Compose-orange)

> Note: the in-app UI is in Chinese. This README is in English for international readers.

---

## ✨ What it does

- 🤖 **Agentic loop** — the model plans and calls tools over multiple rounds (up to 20 tool calls per turn) to complete a task, instead of one-shot answers.
- 🧰 **33+ real tools** — read / write / search files, run shell commands, extract archives, browse & analyze APK contents, probe & install coding tools, navigate a file manager, run background tasks, and more.
- 🖥️ **Real shell via Termux** — commands run through Termux's `RUN_COMMAND`, with live output streamed back into the chat (a real terminal, not a fake one).
- 🔐 **Three access modes** — `PLANNING` (read-only thinking), `READ_ONLY` (read & search, no writes), `FULL_ACCESS` (edit + execute). You decide how much the agent can do.
- 🔑 **Bring your own key** — configure API keys for multiple OpenAI-compatible providers in **Settings** (or in `local.properties` for dev builds). No key is bundled.
- 📁 **Workspace via SAF** — point the agent at a folder, a single file, an APK, or an installed app; all file access goes through Android's Storage Access Framework.
- 📝 **Built-in code editor** — a CodeMirror 6 editor module (`:editor`) in a WebView for viewing/editing source.
- 🧩 **MCP-ready** — a Model Context Protocol transport/service skeleton for connecting external tool servers.

## 📸 Screenshots

> Add phone/emulator screenshots to `docs/screenshots/` and reference them here.

---

## 🧱 Tech Stack

| Component | Purpose |
|-----------|---------|
| Kotlin + Jetpack Compose (Material 3) | UI, MVVM with `StateFlow` |
| OkHttp + kotlinx.serialization | OpenAI-compatible chat + tool-call protocol |
| DataStore | Settings & API keys persistence |
| DocumentFile (SAF) | Safe, path-free file access |
| Termux `RUN_COMMAND` | Real on-device shell execution |
| CodeMirror 6 (WebView) | Code editor (`:editor` module) |

Build: AGP 8.5.2, Kotlin 1.9.24, `compileSdk 35`, `minSdk 23`, JVM 17. Output: ~23 MB debug APK.

## 📂 Modules

```
app/      # main application (UI, ViewModel, agent runtime, tools, services)
editor/   # CodeMirror 6 code editor (WebView)
```

Key packages under `app/src/main/java/com/linbo/androidassistant/`:
`ui/` (Compose screens), `MainViewModel.kt` (agent orchestration & state),
`tools/` (tool catalog + registry/execution), `data/` (Termux bridge, workspace, services), `model/` (settings, conversation & terminal models).

---

## 🚀 Build & Run

### Prerequisites
- Android Studio + Android SDK (`compileSdk 35`, build-tools 35)
- JDK 17+
- An Android 6.0+ device **or** an emulator

### Steps
```bash
# 1. Create local.properties from the template, set your SDK path (keys optional)
cp local.properties.example local.properties

# 2. Build
./gradlew assembleDebug          # -> app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug           # install on a connected device / emulator
```

### Configure a model
Open **Settings** in the app, choose a provider preset (Gemini / Yunwu-GPT / DeepSeek / MiniMax …), and paste your API key. Keys are stored on-device via DataStore.

### To use the shell/agent tools on a real device
Install **Termux**, grant it `RUN_COMMAND`, and run the one-time init from the app's environment page. (Termux-based tools do not work on a stock emulator.)

---

## 🔐 Security

- `local.properties` (which holds your SDK path and any API keys) is **git-ignored** and must never be committed.
- No API key is bundled in the source; users supply their own.
- The agent honors the selected access mode — write/execute tools are blocked unless `FULL_ACCESS` is enabled.

## ⚠️ Disclaimer

For personal study and research. The agent can run shell commands and modify files when you grant `FULL_ACCESS` — review actions and use it on data you control. Provided "as is", without warranty.

## 📄 License

[MIT](LICENSE)
