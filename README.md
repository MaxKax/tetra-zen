# Tetra Zen

A block puzzle trainer for Android.

Every "block puzzle" I tried on Android had something that bugged me: ads, always online, odd controls or a piece order that felt wrong. So I made my own. It works offline, uses the standard 7-bag and rotation rules, and has a training mode for learning the basics and openers. You can also pick up a TETR.IO replay at any piece and play on from there.

<p align="center">
  <img src="https://github.com/MaxKax/tetra-zen/releases/download/v2.0-beta28/replay.gif" width="280" alt="A replay is rewound and played on from an earlier piece">
</p>
<p align="center">
  <img src="https://github.com/MaxKax/tetra-zen/releases/download/v2.0-beta28/2.png" width="30%" alt="Training: building an opener step by step">
  <img src="https://github.com/MaxKax/tetra-zen/releases/download/v2.0-beta28/4.png" width="30%" alt="Versus against the computer">
  <img src="https://github.com/MaxKax/tetra-zen/releases/download/v2.0-beta28/5.png" width="30%" alt="Zen mode">
</p>

- Lessons for movement, T-spins and openers. First you put each piece on its mark, then you build the opener from memory, mirrored too if you like
- Replays of your rounds that you can step through and take over at any point. `.ttr` and `.ttrm` files from TETR.IO work as well, except Quick Play
- Zen without an end, 40 Lines, Blitz, Marathon, and Versus against a bot with 10 levels
- Touch, keyboard or controller, with your own keys, DAS and ARR
- No ads, no tracking, no account. The network is only used for LAN games

## Install

Get the APK from [Releases](https://github.com/MaxKax/tetra-zen/releases). It needs Android 11 or newer. It's still a beta, so tell me if something breaks.

## Not done yet

- LAN games pass their tests, but I haven't played one between two real phones yet
- Controller support is there, but not tested with a real controller
- The TETR.IO import is checked against real league matches, for 40 Lines and Blitz I'm still missing real files
- Only a few openers so far

## Build

Plain Java, no Gradle and no libraries. You need JDK 11 or newer, Python 3 and an Android SDK with `platforms;android-36` and `build-tools;36.0.0`.

```
export ANDROID_HOME=/path/to/sdk
bash scripts/test.sh
bash scripts/build.sh    # writes app/build/tetrazen-unsigned.apk
```

With `KEYSTORE` and `KEYSTORE_PASS_FILE` set you get a signed APK.

## Contributing

Bug reports and ideas are welcome. A lesson is just a text file in `app/assets/training`, the tests play every phase of it. For a new language, translate `app/res/values/strings.xml` and the lesson texts, and add it to `LANGUAGES` in `BaseActivity.java`.

## License

[GPL-3.0](LICENSE), music, sounds and everything else I used are in [CREDITS.md](CREDITS.md). Tetra Zen isn't connected to TETR.IO, any other game or the sites mentioned there.
