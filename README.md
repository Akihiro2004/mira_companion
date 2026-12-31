# Mira

![Mira](windows/small.png)

Mira lives on your Windows desktop. She walks along your windows, climbs the edges, eats your snacks, dances and plays with you: throw her a ball, keep a balloon in the air, fly a paper plane, or try one of eight games. What you do together changes her mood, and her mood changes what she does. She gets sleepy at night and opens an umbrella when it rains. When you need to focus she keeps away from your mouse and from the part of the screen you are working on.

## Install

Download `Mira-Setup` from the [latest release](../../releases/latest) and run it. It needs no administrator rights. When there is a new version Mira tells you, and updates herself if you say yes.

Right-click her for everything she can do. Her icon near the clock has the same for when she is out of reach.

## Privacy

Nothing about you or your screen leaves your PC. Mira uses the internet for two things, and you can turn both off in the settings:

- **Weather:** she sends the name of your city and its rough position to [Open-Meteo](https://open-meteo.com). Without a city of your own she goes by the region set in Windows.
- **Updates:** she looks for a new version on this page.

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
