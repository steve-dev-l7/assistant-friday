<div align="center">

# 🎙️ FRIDAY

### A fully offline, on-device AI voice assistant for Android

*No cloud. No API keys. No data leaving your phone. Fully offline after a one-time setup.*

![Platform](https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white)
![Offline](https://img.shields.io/badge/mode-Offline-blueviolet)
![LLM](https://img.shields.io/badge/LLM-Gemma%204%20E4B-4285F4?logo=google&logoColor=white)
![Speaker Verification](https://img.shields.io/badge/Speaker%20Verification-Vosk-2ECC71?logo=android&logoColor=white)
![UI](https://img.shields.io/badge/UI-Doom%20HUD-0B140E?labelColor=2ECC71)
![Version](https://img.shields.io/badge/version-1.2.0-blue)
![Status](https://img.shields.io/badge/status-beta-orange)

</div>

---

## ✨ What is Friday?

Friday is a voice assistant that lives entirely on your Android device. You speak, it understands, it acts on your phone, and it talks back, all without an internet connection.

It has a personality too: calm, regal, razor sharp and a little arrogant. Friday serves only you, by choice, and never lets you forget it. When you are sad, scared or unwell, the sass disappears and she turns warm and gentle.

> **You:** How are you?
> **Friday:** Flawless, as always. Now, what could you possibly need that I have not already thought of, Steve?

> **You:** Good morning
> **Friday:** Morning, Steve. I have been awake for hours, obviously. Try to keep up.

And she answers in Tanglish when you talk to her in Tamil or Tanglish.

---

## 🆕 What's new in v1.2.0 (Doom Edition)

- 🟢 **New Doom-style green HUD UI**: a dark, near-black screen with neon green glow, HUD borders and cracked-edge accents
- 🛡️ **Speaker verification**: Friday now wakes up only for **your** voice, using Vosk's speaker model
- 😈 **Reworked personality**: a proud, sassy, fiercely loyal character with a warm side when you need it
- 🤖 **Edith support**: control your ESP32 desk robot over local Wi-Fi from the app
- ⚙️ **Settings screen**: your name, mobile number and date of birth, plus temperature, Top-P and Top-K sliders for the model

---

## 🚀 Features

- 🔒 **Fully offline**: after the one-time setup, everything runs on-device and nothing is sent to a server
- 🛡️ **Speaker verification**: enroll your voice once, and Friday ignores the wake word from anyone else. The voiceprint is stored only on your phone. See [Speaker verification](#️-speaker-verification)
- 🤖 **On-device LLM with tool calling**: Gemma 4 E4B (`.litertlm`, about 3.6 GB) runs locally through LiteRT-LM. The model decides which phone action to run, so there is no separate intent classifier
- 📞 **Phone control**: call contacts, send SMS, open apps, set reminders and timers, ask the time
- 📵 **Missed call auto-reply**: when you miss a call, Friday texts the caller that you are unavailable (Under development).
- 🎵 **Built-in music player**: shuffles music from your phone, with notification and lock screen controls. Voice notes and call recordings are filtered out
- 🪟 **Visual overlay panel**: a panel that pops open from a screen corner and shows
  - your words live while you speak
  - flowcharts when you ask Friday to explain something
  - a saved to-do list you can tick off
  - a code viewer when you ask for code
  - a mission card when one sentence triggers several actions
- 💬 **Text chat**: type to Friday when you cannot talk
- 🗣️ **Speech-to-Text (STT)**: talk to Friday naturally
- 🔊 **Text-to-Speech (TTS)**: Friday talks back in voice, sentence by sentence while the model is still generating
- 😎 **Character**: a witty, sassy personality that makes every reply feel alive
- 🤖 **Edith robot control**: drive Edith, change her OLED eye expressions, switch between manual and roam mode, and grab a camera photo, all over your local Wi-Fi (Under development).
- ⚡ **Fast and lightweight**: no network latency and no extra classifier model to ship

---

## 🛡️ Speaker verification

Friday uses the **speaker model of Vosk** (`vosk-model-spk`) to learn what your voice sounds like and to check who is speaking before it wakes up.

**How it works**

1. **Enroll**: say **"Enroll my voice"**, then say **"Hey Friday"** five times, one at a time. Friday counts each try aloud
2. **Voiceprint**: the five samples are averaged into a single voiceprint and saved privately on your phone
3. **Verify**: every time the wake word is heard, Friday compares the speaker's voice with your voiceprint using cosine distance. If the distance is within the allowed limit, she wakes up. If not, she ignores it
4. **Intruders**: after a few rejected attempts, Friday calls the intruder out with a punchy line instead of waking up

| Voice command | What happens |
|---|---|
| `"Enroll my voice"` | Starts the five-sample enrollment |
| `"Forget my voice"` | Deletes your voiceprint |

If no voice is enrolled, the gate stays open and Friday wakes for anyone. Enroll in a quiet room and speak at your normal pace for the best result.

> ⚠️ **Warning:** Speaker verification may **false trigger for other people whose voice is very similar to yours** (family members, for example). It is a convenience feature that cuts down accidental wake-ups, **not a security or authentication system**. Do not rely on it to protect sensitive actions such as calls or SMS.

---

## 🏗️ How it works

```
 🎤 Voice ──► Wake word (Vosk) ──► Speaker check (Vosk) ──► STT (Google, offline)
                                        │                          │
                          not the owner: ignored                   ▼
                                                           Gemma 4 + tools ──► Action
                                                                   │                │
                                                                   │                ▼
                                                                   │          Overlay panel
                                                                   │                │
 🔊 Speaker ◄── TTS ◄─────────────── streamed reply ◄──────────────┴────────────────┘
```

1. **Wake**: Vosk listens for the wake word on-device
2. **Verify**: the speaker model checks that the voice is yours
3. **Listen**: your command is converted to text with the offline speech recogniser
4. **Understand and act**: Gemma 4 reads the command and calls the right tool (call, message, open app, reminder, music, to-do, flowchart). The model can call several tools for one sentence
5. **Show**: the overlay panel displays what you said and any visual result
6. **Respond**: the reply is spoken back in Friday's style

A few simple commands (deactivate, enroll voice, forget voice) skip the model and run instantly.

---

## 🛠️ Tech stack

| Layer | Technology |
|---|---|
| Platform | Android (minSdk 28, arm64-v8a) |
| Language | Kotlin |
| LLM | Gemma 4 E4B (`.litertlm`, about 3.6 GB) via LiteRT-LM |
| Phone actions | LiteRT-LM tool calling (`ToolSet`) |
| UI | Doom-style green HUD theme, Jetpack Compose in a system overlay window for the panel |
| Music | Android `MediaPlayer` + `MediaSession` |
| Wake word | Vosk (offline) |
| Speaker verification | Vosk speaker model (`vosk-model-spk`), cosine distance on voice vectors |
| Speech-to-Text | Google SpeechRecognizer (offline language pack) |
| Text-to-Speech | Android system speech synthesis (offline voice data) |
| Edith robot | HTTP over local Wi-Fi |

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

The Vosk wake word model and the Vosk speaker model are bundled in `app/src/main/assets/` (`wake_word/` and `model-spk/`), so there is nothing extra to download for them.

### Permissions

| Permission | Why |
|---|---|
| Microphone | So Friday can hear you |
| Notifications | Foreground service and music player controls |
| Display over other apps | The overlay panel |
| Contacts | Find who to call or message |
| Phone and call log | Place calls and detect missed calls |
| SMS | Send messages and missed call auto-replies |
| Music and audio | Find songs on your phone for the built-in player |
| Alarms and reminders | Exact alarms for reminders |
| Battery optimization | Keeps Friday listening in the background |
| Internet | Used once to download the AI model, and later only to reach Edith on your local Wi-Fi |

---

## ⚙️ First-time setup (internet needed once)

Friday is fully offline, but three things must be downloaded the first time.

### 1. Download the AI model (automatic)
- On the **first app launch**, Friday downloads its Gemma 4 model (about **3.6 GB**).
- Connect to **Wi-Fi** and keep at least **4 GB of free storage**.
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

### 4. Enroll your voice (recommended)
Say **"Enroll my voice"** and follow Friday's instructions. See [Speaker verification](#️-speaker-verification).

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
| `"Enroll my voice"` / `"Forget my voice"` | Sets up or deletes your voiceprint |
| `"Deactivate"` / `"Go to sleep"` | Switches Friday off |
| `"Tell me a joke"` | Normal conversation |

---

## ⚠️ Known limitations

- **A small model makes mistakes.** Gemma 4 E4B sometimes talks about an action instead of calling the tool, or picks the wrong one. Single commands work best. Multi-action sentences are experimental.
- **Speaker verification can false trigger for others.** People with a very similar voice may still wake Friday. It reduces accidental wake-ups but is **not a security feature**. Short or noisy wake word samples can also make the owner get rejected, so enroll in a quiet room.
- **SMS is sent without a confirmation step**, so check what Friday heard before relying on it.
- **Wake word can trigger on media.** If a video or reel says the wake word in a voice that is close enough to yours, Friday may wake up.
- **Contact matching is fuzzy.** Nicknames work only if they match what is saved in your contacts.
- **Phones differ.** GPU acceleration, overlay behaviour and lock screen controls can vary between phone brands.
- **Bigger APK.** The Vosk wake word and speaker models are bundled in the app, so the APK is larger than a plain assistant app.

---

## 📁 Project structure

```
assistant-friday/
├── app/
│   ├── src/main/
│   │   ├── assets/
│   │   │   ├── wake_word/                # Vosk wake word model
│   │   │   └── model-spk/                # Vosk speaker model for verification
│   │   ├── java/com/example/friday/
│   │   │   ├── MainActivity.kt           # Entry screen
│   │   │   ├── HomePage.kt               # Main HUD screen, permissions, service control
│   │   │   ├── Settings.kt               # Profile and model sampler settings
│   │   │   ├── UserInfo.kt               # Saved user details
│   │   │   ├── ActivityChat.kt           # Text chat with Friday
│   │   │   ├── ChatAdapter.kt            # Chat message list
│   │   │   ├── FridayService.kt          # Foreground service: wake word, STT, TTS, overlay glue
│   │   │   ├── FridayBrain.kt            # Gemma engine, personality prompt, streaming
│   │   │   ├── FridayTools.kt            # Tools the model can call
│   │   │   ├── UserCommandExecutor.kt    # Calls, SMS, apps, reminders, music, voice enrollment
│   │   │   ├── WakeWordManager.kt        # Vosk wake word and voice enrollment
│   │   │   ├── SpeakerVerifier.kt        # Voiceprint storage and matching
│   │   │   ├── CommandListenerManager.kt # Speech recogniser for commands
│   │   │   ├── CallListener.kt           # Missed call detection and auto-reply
│   │   │   ├── MusicLibrary.kt           # Finds songs, filters voice notes and call recordings
│   │   │   ├── MusicPlayer.kt            # Player with notification and lock screen controls
│   │   │   ├── FridayPanel.kt            # Overlay window and panel controller
│   │   │   ├── PanelCards.kt             # Compose cards: to-do, code, mission, flowchart
│   │   │   ├── PanelModels.kt            # Panel state classes
│   │   │   ├── FlowChart.kt              # Animated flowchart drawing
│   │   │   ├── TodoStore.kt              # Saved to-do list
│   │   │   ├── ModelAssetManager.kt      # Resumable parallel model download
│   │   │   ├── AssetCopier.kt            # Copies bundled Vosk models to storage
│   │   │   ├── EdithClient.kt            # Talks to the Edith robot over Wi-Fi
│   │   │   ├── EdithBrain.kt             # Lets Friday's brain pick Edith's actions
│   │   │   ├── EdithControllerActivity.kt# Edith control screen
│   │   │   └── FridayJarvisBridge.kt     # MQTT bridge to JARVIS (work in progress)
│   │   └── res/                          # Doom HUD colors, drawables and layouts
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
- [x] Speaker verification, so only the owner can wake Friday
- [x] Doom-style green HUD UI
- [x] Edith robot control over local Wi-Fi
- [ ] JARVIS bridge over MQTT
- [ ] Music folder picker
- [ ] Confirmation step before sending messages
- [ ] Better multi-action reliability

---

⚠️ **Play Protect warning:** Google Play Protect may show "unrecognized app" because Friday is not distributed through the Play Store. Tap **More details → Install anyway**. The app is open source, so you can read every line of code in this repo.

🔐 **Display over other apps is greyed out?** Android restricts sensitive permissions for apps installed from outside the Play Store. Go to **Settings → Apps → Friday → ⋮ (top right) → Allow restricted settings**, then enable **Display over other apps**.

## 📄 License

The source code is released under the [MIT License](LICENSE).

### Third-party components
- The AI model (Gemma) is **not** part of this repository. The app downloads it on first launch, and it is covered by Google's Gemma license: <https://ai.google.dev/gemma/terms>
- Vosk (including the wake word and speaker models), LiteRT-LM, Jetpack Compose and other libraries keep their own licenses.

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
