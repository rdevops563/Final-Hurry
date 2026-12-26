# HURRY AI — Android + Windows source repository

HURRY is a personal AI assistant with an Android companion, Windows desktop shell, and a self-hosted Node.js backend. This repository is intended to be pushed to a new GitHub repository.

## Included working foundations

- Android chat UI (Kotlin + Jetpack Compose), Hindi/English speech input via Android speech recognizer, text-to-speech replies.
- Android foreground wake-phrase service using Sherpa-ONNX keyword spotting. It can keep listening after the app is backgrounded while the required persistent microphone notification is active. The Android app also supports local speaker-embedding enrollment (10 recordings) and voice verification before wake-triggered chat.
- Android quick actions through explicit Android intents: open supported apps/settings/camera, open a URL, set an alarm, and open the dialer for a user-reviewed call.
- Windows desktop app (Electron) with chat, voice input, app launching through an allowlist, task workspace, and device-sync settings.
- Windows wake phrase listener using the built-in Web Speech API while the HURRY desktop window is open and microphone permission is granted. It is not a hidden background service and may require internet / supported speech services.
- User-triggered Windows screen capture with a save dialog, followed by optional Gemini screen analysis through the private backend.
- Node.js backend with authenticated chat, phone/PC conversation sync, persistent tasks, memory retrieval, a bounded Gemini tool-calling agent runner (Gemini provider required for agent tool orchestration), a PC-action approval queue, MCP server registration and explicitly confirmed MCP tool calls. Ollama local-model chat is supported.
- GitHub Actions workflows to build the Android APK and Windows NSIS installer.

## Important capability boundaries

This repository now includes functioning foundations for the main workflows, but it does not claim exact parity with every feature shown in an external demo video. The supplied MP4 in the working session could not be decoded (`moov atom not found`), so its contents could not be independently inspected.

The following are still limited or not implemented as production-ready features:
- Windows-side speaker verification. Android Voice Guardian uses local speaker embeddings from 10 enrollment recordings; it is a convenience voice gate, not liveness detection or anti-replay security.
- Completely silent Android always-on listening. Android uses the required foreground microphone notification while listening.
- Unrestricted autonomous agents that can operate arbitrary PC applications. The agent runner is bounded to task/memory tools and allowlisted PC actions that require confirmation.
- Full remote phone-call audio relay between Windows and Android. Android can open the dialer for a user-reviewed call; call audio is not streamed to the PC.
- Continuous screen recording or unattended screen awareness. Windows screen capture is user-triggered.
- Full MCP lifecycle/session transport and a sandboxed plugin marketplace.
- Production-grade vector-embedding semantic memory; current memory retrieval is a lightweight local feature-hash baseline.

Screen capture is explicit and user initiated. PC app launching is allowlisted. MCP tool calls require an explicit confirmation flag. HURRY must not be treated as a replacement for user review of consequential actions.

## Build from GitHub

1. Create a new GitHub repository and upload/push the contents of this folder (the `.github` folder must be included).
2. Push to the `main` branch.
3. Open **Actions** in GitHub.
4. Run **Build HURRY Android APK** and **Build HURRY Windows Desktop**.
5. Download the artifacts from the completed workflow run:
   - `HURRY-Android-APK`
   - `HURRY-Windows-Installer`

The Android workflow has no APK-size ceiling.

## Backend deployment

1. Deploy the `backend/` folder to a Node.js 20+ host with persistent disk. The included Dockerfile stores data under `/data` (mount a persistent volume).
2. Copy `.env.example` to `.env` and set `HURRY_SYNC_TOKEN` to a long random secret.
3. Set `HURRY_DATA_DIR` to a persistent writable directory.
4. For local AI, install Ollama on the backend host, pull a model such as `qwen2.5:7b`, and set `AI_PROVIDER=ollama`, `OLLAMA_BASE_URL`, and `OLLAMA_MODEL` (for Docker Desktop, use `http://host.docker.internal:11434` if Ollama runs on the host). For cloud AI, use `AI_PROVIDER=gemini` and `GEMINI_API_KEY`; optionally set `GEMINI_MODEL` and `GEMINI_VISION_MODEL`. Screen analysis currently uses Gemini.
5. Start with `npm install` then `npm start` from `backend/`.

The backend exposes `/health`. All personal endpoints require `Authorization: Bearer <HURRY_SYNC_TOKEN>`.

## Connect Android and Windows

- Build Android with GitHub repository Actions secrets `HURRY_BACKEND_URL` and `HURRY_SYNC_TOKEN`.
- In Windows HURRY, open Settings and enter the same backend URL and sync token.
- Deploy the backend over HTTPS. Do not expose it without a strong token.
- Never commit API keys or sync tokens to GitHub.

## Local validation

- Desktop JavaScript: `cd desktop && npm run check`
- Backend JavaScript syntax: `node --check backend/server.js && node --check backend/hurry-core.js`
- Android APK and Windows installer are built by GitHub Actions; they have not been compiled on this machine in this session.

## HURRY workspace capabilities and safety

The Windows workspace includes a dashboard, task workspace, saved-memory search, MCP server registration/tool invocation, screen capture with explicit user action, and a Gemini agent runner. Agent PC actions are queued by the backend and require a local confirmation before the desktop allowlist executes them. The desktop UI is responsive and uses the configured HURRY backend by default; enter the personal `HURRY_SYNC_TOKEN` in Settings before using authenticated endpoints.

The Android build uses the same backend URL by default. For authenticated chat and sync, configure the GitHub Actions repository secret `HURRY_SYNC_TOKEN`; `HURRY_BACKEND_URL` may be overridden if the backend host changes. Never put the token or Gemini API key in source control.

This release is a larger working foundation, not a claim of complete Maya parity. It does not provide arbitrary unattended PC control, browser DOM automation, full file-system agent operations, continuous screen observation, or background Windows wake-word listening. Those require additional platform-specific implementation and explicit permission/approval design.

## HURRY Windows workspace: start and daily use

1. Install the Windows build (or run `npm install` then `npm start` inside `desktop/`).
2. On first launch, choose **Configure connection** and enter the Render backend URL plus the private `HURRY_SYNC_TOKEN` value. Do not put the Gemini API key in the desktop app or GitHub repository.
3. Choose **Check & start HURRY**. The app calls `/health`; a successful check updates the top status to the cloud provider.
4. Use **Talk to HURRY** or the Agent Chat panel for normal Gemini conversations. Use **Agents → Run agent** for a goal-oriented run. Any supported PC action is shown for explicit approval before execution.
5. Use **Tasks** to create and complete work items, **Files** for user-triggered screen capture and analysis, **Memory** for saved context, and **Connectivity → Sync now** to sync conversation data with the Android companion.
6. The HURRY wake phrase is available only while the Windows app is open and microphone permission is granted. It is not an always-on Windows background service.

### Current safe action boundary

The Windows desktop currently supports the explicit allowlisted actions in `desktop/main.cjs` (open Notepad, Calculator, Paint, Explorer, and HTTP/HTTPS URLs) plus user-triggered screen capture. Unsupported PC operations are not silently executed. Browser automation, unrestricted file editing, always-on background workers, and full Android/Windows device control still require further implementation.
