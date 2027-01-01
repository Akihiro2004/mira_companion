# Mira

![Mira](windows/small.png)

Mira lives on your Windows desktop. She walks along your windows, climbs the edges, eats your snacks, dances and plays with you: throw her a ball, keep a balloon in the air, fly a paper plane, or try one of eight games. What you do together changes her mood, and her mood changes what she does. She gets sleepy at night and opens an umbrella when it rains. When you need to focus she keeps away from your mouse and from the part of the screen you are working on.

## Install

Download `Mira-Setup` from the [latest release](../../releases/latest) and run it. It needs no administrator rights. When there is a new version Mira tells you, and updates herself if you say yes.

Right-click her for everything she can do. Her icon near the clock has the same for when she is out of reach.

## Advanced mode

Right-click her and choose "Advanced mode", and Mira gets a brain. Type into the small bar at the top of the screen or press the microphone and talk. She answers over her head, and she can do things on your PC: click, type, scroll, drag, move windows, open programs and websites. She does it herself, in person. She runs over and presses the button.

You need an API key from one of these: Gemini, ChatGPT, Claude, DeepSeek, OpenRouter, Grok, Mistral or Groq. Any other service with an OpenAI-compatible address works too, and so does Ollama, which runs on your own PC and needs no key. Enter it under Settings, Advanced mode. What it costs is between you and that service.

She can't hear you? Settings, Sound: choose the microphone there, or press "Find mine" and talk, and she picks the one that hears you best.

She asks before she deletes, sends or buys something (or not, if you choose "Always allow"), never types passwords, and does not look at password managers or private browser windows. Move the mouse and it is yours again. Press Esc and she stops.

An AI can be wrong. Keep an eye on her when it matters.

Nothing of this is loaded until you switch it on.

## Privacy

Without advanced mode nothing about you or your screen leaves your PC. Mira uses the internet for two things then, and you can turn both off in the settings:

- **Weather:** she sends the name of your city and its rough position to [Open-Meteo](https://open-meteo.com). Without a city of your own she goes by the region set in Windows.
- **Updates:** she looks for a new version on this page.

In advanced mode, when you ask her something:

- **The AI you chose** gets your words, the last few things you both said, what she remembers about you, the titles of your open windows, the names of the programs on your PC (so she knows what to open) and, when she needs to look, a picture of the screen and the names of the buttons in the window in front. Nothing goes to anybody else, and nothing is sent while you do not ask.
- **Your voice** stays on your PC. It is turned into text there, by [TinyASR](https://github.com/dkaraush/tinyasr). The first time, its voice file (about 40 MB) comes from Hugging Face.
- **Your API keys** are kept on your PC, encrypted by Windows for your account.

## Build

On Windows, in Git Bash, with a JDK, Clang, the Windows SDK, Inno Setup 6 and a Java 8 runtime (64 bit) unpacked in `app/jre`:

    sh build.sh          # app/Mira.exe
    sh build.sh setup    # build/Mira-Setup-<version>.exe

## Release

1. Raise `version` in `source/resources/app.properties`.
2. Run `sh build.sh setup`.
3. Make a GitHub release with the tag `v<version>` and attach the `Mira-Setup` file.

Every installed Mira finds it within six hours.

## License

GPL-3.0, see [LICENSE](LICENSE) and [app/licenses](app/licenses).
