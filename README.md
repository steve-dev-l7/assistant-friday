<div align="center">

# 🎙️ FRIDAY

### A fully offline, on-device AI voice assistant for Android

*No cloud. No API keys. No data leaving your phone. Fully offline after a one-time setup.*

![Platform](https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white)
![Offline](https://img.shields.io/badge/mode-Offline-blueviolet)
![LLM](https://img.shields.io/badge/LLM-Gemma%204%20E4B-4285F4?logo=google&logoColor=white)
![Status](https://img.shields.io/badge/status-active-brightgreen)

</div>

---

## ✨ What is Friday?

Friday is a voice assistant that lives entirely on your Android device. You speak, it understands, it acts on your phone, and it talks back, all without an internet connection.

It has a personality too: sharp, witty, and a little sarcastic.

> **You:** Hello Friday!
> **Friday:** Well, hello there. Ready to assist, Captain. Just make sure your inquiries are sharp, because I find slow thinking deeply inefficient.

---

## 🚀 Features

- 🔒 **Fully offline**: after the one-time setup, everything runs on-device and nothing is sent to a server
- 🤖 **On-device LLM with tool calling**: Gemma 4 E2B (`.litertlm`, about 3.6 GB) runs locally through LiteRT-LM. The model decides which phone action to run, so there is no separate intent classifier
- 📞 **Phone control**: call contacts, send SMS, open apps, set reminders and timers, ask the time
- 🎵 **Built-in music player**: shuffles music from your phone, with notification and lock screen controls. Voice notes and call recordings are filtered out
- 🪟 **Visual overlay panel**: a panel that pops open from a screen corner and shows
  - your words live while you speak
  - flowcharts when you ask Friday to explain something
  - a saved to-do list you can tick off
  - a code viewer when you ask for code
  - a mission card when one sentence triggers several actions
- 🗣️ **Speech-to-Text (STT)**: talk to Friday naturally
- 🔊 **Text-to-Speech (TTS)**: Friday talks back in voice, sentence by sentence while the model is still generating
- 😎 **Character**: a witty personality that makes every reply feel alive
- ⚡ **Fast and lightweight**: no network latency. The app itself is small, because there is no extra classifier model to ship

---

## 🏗️ How it works

```
 🎤 Voice ──► Wake word (Vosk) ──► STT (Google, offline) ──► Gemma 4 + tools ──► Action
                                                                  │                 │
                                          music / stop commands ──┘                 ▼
                                          handled instantly                 Overlay panel
                                                                                   │
 🔊 Speaker ◄── TTS ◄─────────────── streamed reply ◄──────────────────────────────┘
```

1. **Wake**: Vosk listens for the wake word on-device
2. **Listen**: your command is converted to text with the offline speech recogniser
3. **Understand and act**: Gemma 4 reads the command and calls the right tool (call, message, open app, reminder, music, to-do, flowchart). The model can call several tools for one sentence
4. **Show**: the overlay panel displays what you said and any visual result
5. **Respond**: the reply is spoken back in Friday's style

Simple music and stop commands skip the model and run instantly.

---

## 🛠️ Tech stack

| Layer | Technology |
|---|---|
| Platform | Android (minSdk 28) |
| Language | Kotlin |
| LLM | Gemma 4 E2B (`.litertlm`, about 2.6 GB) via LiteRT-LM |
| Phone actions | LiteRT-LM tool calling (`ToolSet`) |
| Overlay UI | Jetpack Compose in a system overlay window |
| Music | Android `MediaPlayer` + `MediaSession` |
| Wake word | Vosk (offline) |
| Speech-to-Text | Google SpeechRecognizer (offline language pack) |
| Text-to-Speech | Android system speech synthesis (offline voice data) |

---

## 📦 Getting started

### Download the app
Grab the latest APK from the [**Releases**](https://github.com/steve-dev-l7/assistant-friday/releases) page.

### Build from source

Prerequisites:
- Android Studio (latest stable) with the Android 37.1 SDK platform installed
- An Android device (a high-end phone is recommended for the LLM)
- Android 9 (API 28) or higher

```bash
# 1. Clone the repo
git clone https://github.com/steve-dev-l7/assistant-friday.git

# 2. Open in Android Studio
#    File → Open → select the project folder

# 3. Let Gradle sync, then run on your device
```

### Permissions

| Permission | Why |
|---|---|
| Microphone | So Friday can hear you |
| Notifications | Foreground service and music player controls |
| Display over other apps | The overlay panel |
| Contacts | Find who to call or message |
| Phone | Place calls |
| SMS | Send messages |
| Music and audio | Find songs on your phone for the built-in player |
| Internet | Used only once, to download the AI model |

---

## ⚙️ First-time setup (internet needed once)

Friday is fully offline, but three things must be downloaded the first time.

### 1. Download the AI model (automatic)
- On the **first app launch**, Friday downloads its Gemma 4 model (about **2.6 GB**).
- Connect to **Wi-Fi** and keep at least **3 GB of free storage**.
- Wait until the download finishes. This happens only once, and the model is stored on your phone.

### 2. Install the offline voice for speech (manual)
Friday speaks using your phone's built-in speech synthesis. For it to work **without internet**, download the offline voice data:

1. Open your phone's **Settings**
2. Go to **Language & input** (on some phones: **System** or **Additional settings**) → **Text-to-speech output**
3. Open the settings of your preferred engine (for example, **Speech Recognition & Synthesis by Google**)
4. Tap **Install voice data** (or **Voice**)
5. Select **English (India)** and download it

> 💡 Menu names differ slightly between phone brands. If you cannot find it, search for "text-to-speech" or "voice" in your Settings search bar.

### 3. Download offline speech recognition (manual)
Friday listens to your commands using Google's speech recognizer. Without the offline language pack, it may send your audio to Google's servers, so download it:

1. Open your phone's **Settings** and search for **Offline speech recognition**
   (or open the **Google** app → **Settings** → **Voice** → **Offline speech recognition**)
2. Download **English (India)**

After all three steps, turn off your internet and Friday will keep working. ✈️

---

## 💬 Example commands

| You say | What happens |
|---|---|
| `"Call mom"` / `"dial mom"` | Looks up the contact and places the call |
| `"Tell Steve I'll be late"` | Sends an SMS to Steve |
| `"Open YouTube"` | Launches the app |
| `"Remind me to drink water in 10 minutes"` | Sets a reminder |
| `"What time is it?"` | Reads the real current time |
| `"Play music"` / `"next song"` / `"pause"` | Shuffles your music, controls playback |
| `"Add buy milk to my list"` | Saves a to-do and shows the list |
| `"Explain how Java multithreading works"` | Draws a flowchart and explains each step aloud |
| `"Write a Kotlin function to reverse a string"` | Shows the code in the viewer and explains it briefly |
| `"Open gallery and play music"` | Runs both actions (experimental) |
| `"Tell me a joke"` | Normal conversation |

---

## ⚠️ Known limitations

- **A small model makes mistakes.** Gemma 4 E4B sometimes talks about an action instead of calling the tool, or picks the wrong one. Single commands work best. Multi-action sentences are experimental.
- **SMS is sent without a confirmation step**, so check what Friday heard before relying on it.
- **Wake word can trigger on media.** If a video or reel says the wake word, Friday may wake up. Speaker verification is on the roadmap.
- **Contact matching is fuzzy.** Nicknames work only if they match what is saved in your contacts.
- **Phones differ.** GPU acceleration, overlay behaviour and lock screen controls can vary between phone brands.

---


## 📁 Project structure

```
assistant-friday/
├── app/
│   ├── src/main/
│   │   ├── java/com/example/friday/
│   │   │   ├── FridayService.kt          # Foreground service: wake word, STT, TTS, overlay glue
│   │   │   ├── FridayBrain.kt            # Gemma engine, system prompt, streaming
│   │   │   ├── FridayTools.kt            # Tools the model can call
│   │   │   ├── UserCommandExecutor.kt    # Calls, SMS, apps, reminders, music actions
│   │   │   ├── MusicLibrary.kt           # Finds songs, filters voice notes and call recordings
│   │   │   ├── MusicPlayer.kt            # Player with notification and lock screen controls
│   │   │   ├── MusicRouter.kt            # Instant music commands without the model
│   │   │   ├── FridayPanel.kt            # Overlay window and panel controller
│   │   │   ├── PanelCards.kt             # Compose cards: to-do, code, mission, flowchart
│   │   │   ├── PanelModels.kt            # Panel state classes
│   │   │   ├── FlowChart.kt              # Animated flowchart drawing
│   │   │   ├── FenceSplitter.kt          # Splits replies into speech and code blocks
│   │   │   ├── TodoStore.kt              # Saved to-do list
│   │   │   ├── ModelAssetManager.kt      # Resumable parallel model download
│   │   │   ├── WakeWordManager.kt        # Vosk wake word
│   │   │   └── CommandListenerManager.kt # Speech recogniser for commands
│   │   └── res/                          # UI resources
│   └── build.gradle.kts
├── README.md
└── ...
```

---

## 🗺️ Roadmap

- [x] On-device STT and TTS
- [x] On-device LLM with tool calling (replaced the old TFLite intent classifier)
- [x] Character personality
- [x] Overlay panel with flowcharts, to-do and code viewer
- [x] Built-in music player with notification and lock screen controls
- [ ] Speaker verification, so only the owner can wake Friday
- [ ] Music folder picker
- [ ] Confirmation step before sending messages
- [ ] Better multi-action reliability

---

⚠️ **Play Protect warning:** Google Play Protect may show "unrecognized app" because Friday is not distributed through the Play Store. Tap **More details → Install anyway**. The app is open source, so you can read every line of code in this repo.

🔐 **Display over other apps is greyed out?** Android restricts sensitive permissions for apps installed from outside the Play Store. Go to **Settings → Apps → Friday → ⋮ (top right) → Allow restricted settings**, then enable **Display over other apps**.

## 📄 License

The source code is released under the [MIT License](LICENSE).

### Third-party components
- The AI model (Gemma) is **not** part of this repository. The app downloads it on first launch, and it is covered by Google's Gemma license: https://ai.google.dev/gemma/terms
- Vosk, LiteRT-LM, Jetpack Compose and other libraries keep their own licenses.

## 🤝 Contributing

Suggestions and pull requests are welcome. Open an issue first to discuss big changes.

---

## 👨‍💻 Author

**Sakthivel B (Steve)**
MCA student, B.S. Abdur Rahman Crescent Institute of Science and Technology, Chennai

🔗 GitHub: [@steve-dev-l7](https://github.com/steve-dev-l7)

---

<div align="center">

*Built with ❤️ and a lot of late nights*

⭐ Star this repo if you like it!

</div>
