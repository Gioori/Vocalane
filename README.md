<p align="center"><img src="docs/images/banner.png" alt="Vocalane: your voice on WhatsApp, from your car display. Pick a chat, speak after the beep, say yes."></p>

<p align="center">
  <a href="../../releases"><b>Download</b></a> ·
  <a href="#install"><b>Install</b></a> ·
  <a href="../../issues/new?template=feedback.yml"><b>Tell us how it went</b></a> ·
  <a href="docs/PRIVACY.md"><b>Privacy</b></a>
</p>

<p align="center">
  <a href="../../releases"><img src="https://img.shields.io/github/downloads/Gioori/Vocalane/total?label=downloads&color=brightgreen" alt="Total downloads"></a>
</p>

<p align="center">
  <img src="docs/images/welcome.png" width="240" alt="Welcome screen with the terms to accept">
  <img src="docs/images/home.png" width="240" alt="Home screen, ready for Android Auto">
  <img src="docs/images/settings.png" width="240" alt="Settings with privacy, the Smart Lock guide and version history">
</p>

> [!WARNING]
> **Independent project.** Vocalane is not affiliated with, endorsed by or sponsored by WhatsApp, Meta or Google.
> It presses WhatsApp's Send button through Android's accessibility service. WhatsApp's terms restrict automated use and
> **your account could be limited or banned**. Read the [terms of use](docs/TERMS.md) ([it](docs/it/TERMS.md), [es](docs/es/TERMS.md), [de](docs/de/TERMS.md), [fr](docs/fr/TERMS.md), [pt](docs/pt/TERMS.md)) first.

## Hello!

Typing while driving is dangerous, and a voice message is often all you need. Vocalane puts your recent WhatsApp chats on
the Android Auto display and lets you answer with a voice message in your own voice.

Vocalane is new and **experimental**. It has been tried in a real car with a Samsung
phone, and now it needs yours: every car, phone and language is different. If you try it,
[tell us how it went](#tell-us-how-it-went). It takes a minute.

## What it does

- Lists recent chats and your favorites on the car display.
- Records with the phone's microphone and stops when you go quiet.
- Follows the phone's language: English, Italian, Spanish, German, French or Portuguese. In any other language it uses English.
- Asks before sending. Answer "yes" or "no" by voice (Android 13 or later), or use the buttons.
- With Smart Lock it can send from a locked phone and locks it again. It never asks for your PIN.
  See [below](#sending-with-the-phone-locked).

## Your privacy

- Vocalane has no account, server, ads or analytics.
- It doesn't have Android's internet permission, so it cannot send your data anywhere by itself.
- The text of your messages is never saved. Chat names stay on your phone.
- "Delete all data" erases everything.

Details in the [privacy notice](docs/PRIVACY.md) ([it](docs/it/PRIVACY.md), [es](docs/es/PRIVACY.md), [de](docs/de/PRIVACY.md), [fr](docs/fr/PRIVACY.md), [pt](docs/pt/PRIVACY.md)). See also [third parties and trademarks](docs/THIRD_PARTIES.md).

## Install

You need Android 10 or later, WhatsApp or WhatsApp Business in one of those languages, and Android Auto.

Sending has been tried on a Samsung phone with WhatsApp in Italian. If it stops halfway with WhatsApp in another language, please open an issue: it is usually one button name to add.
Vocalane is not on Google Play. **Do this while parked.**

1. Download the APK from [Releases](../../releases) and install it.
2. Open Vocalane, read the terms and accept them.
3. Turn on microphone, notification access, accessibility and unrestricted battery from the card at the top.
   If Android says "Restricted setting": App info → ⋮ → Allow restricted settings.
4. In Android Auto settings tap **Version** 10 times, then ⋮ → Developer settings → **Unknown sources**.
5. Before each drive tap **Get microphone ready**.

## Sending with the phone locked

If your phone is locked with a PIN, pattern or password, Vocalane can only send when Android's **Smart Lock** (now called
**Extend Unlock**) trusts your car. If you keep the phone unlocked with the screen on, you can skip this.

1. While parked, connect the phone to the car over Bluetooth.
2. Open Extend Unlock:
   - Samsung: Settings → Lock screen and AOD → Extend Unlock
   - Pixel and others: Settings → Security and privacy → More security and privacy → Extend Unlock
3. **Trusted devices** → **Add trusted device** → your car.
4. At every trip, **unlock the phone once** after the car connects: it keeps the phone unlocked, it doesn't unlock it the
   first time.

While the car is connected, someone who takes the phone may be able to open it without the PIN. Read the
[full guide and its risks](docs/SMART_LOCK.md) before you turn it on.

## Tell us how it went

Your feedback decides what gets fixed first. Even "it worked in my car" is useful.

- **[Tell us about your car and phone](../../issues/new?template=feedback.yml)**: what worked, what didn't, what is missing.
- **From the app**: Settings → Send feedback, on GitHub or by email.
- **[Report a problem](../../issues/new?template=bug.yml)**: what you did and what happened.
- **[Suggest an idea](../../issues/new?template=idea.yml)**.

We'd especially like to know:

1. Which car, phone and Android version do you use?
2. Did the voice message arrive, and could the other person play it?
3. Did it understand your spoken "yes" and "no"?

> [!IMPORTANT]
> Never post names, phone numbers, chats or voice messages. Cover them in screenshots. For anything private, such as a
> security problem, write to vocalane@proton.me.

## Build it yourself

JDK 17 and the Android SDK 37:

    ./gradlew testDebugUnitTest assembleDebug

- Legal texts: `app/src/main/res/values/legal.xml`, then `python scripts/legal_docs.py`.
- Changes: [CHANGELOG.md](CHANGELOG.md).

## License

Copyright © 2026 Vocalane Project.

Vocalane is free software under the [GNU General Public License, version 3](LICENSE) (GPL-3.0-only). You can use, study,
change and share it. If you distribute it, changed or not, you must do so under the same license and make the source
available. It comes with no warranty. The license doesn't cover the Vocalane name
and logo as brands: please give a modified app a different name.
