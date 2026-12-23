# Contributing to Scoreline

Thank you for helping. There is something to do with and without programming:

| You want to… | Do this |
| --- | --- |
| Ask a question | Ask in the [Q&A discussions](https://github.com/4Source/scoreline-minecraft-mod/discussions/categories/q-a) |
| Report a bug or a wrong text | Fill in the [bug report](https://github.com/4Source/scoreline-minecraft-mod/issues/new?template=bug.yml) |
| Report a security problem | Report it privately, see the [security policy](SECURITY.md) |
| Suggest a feature | Fill in the [feature request](https://github.com/4Source/scoreline-minecraft-mod/issues/new?template=feature.yml) |
| Translate Scoreline | See [Translations](#translations) |
| Improve the documentation | Change the page in [`docs/`](../docs) and open a pull request |
| Show your own mod's stats in Scoreline | Use the API in your mod; nothing in Scoreline has to change. See [Getting started](../docs/developers/getting-started.md) |
| Fix a bug | Open a pull request; for a larger fix, say in the issue that you are working on it |
| Build a feature | See [Features](#features): the issue comes first |

## Translations

You need neither Java nor a build for this; GitHub's website is enough. The texts are in [`common/src/main/resources/assets/scoreline/lang/`](../common/src/main/resources/assets/scoreline/lang), one file per language.

1. For a new language, copy `en_us.json` to a file with [Minecraft's code for the language](https://minecraft.wiki/w/Language#Languages) in lower case, for example `fr_fr.json`. To improve a language, edit its file.
2. Translate the text on the right of each line. Leave the key on the left as it is.
3. Keep every placeholder such as `%s`: the game puts a value there. Where it stands in the sentence is up to you.
4. Use the words Minecraft itself uses in your language, for example for statistics and settings.
5. Open a pull request.

An incomplete translation is welcome: the game shows the English text for a missing line. Leave such a line out instead of copying the English text, so the build can list what is still missing.

To see your texts in the game, open your pull request's **Build** run once it has finished and download `jars` at the bottom of its summary page. For your first pull request, the run starts only after I approve it.

## Features

Open a [feature request](https://github.com/4Source/scoreline-minecraft-mod/issues/new?template=feature.yml) before you write code, so you don't spend time on something that doesn't fit.

1. We talk about the idea in the issue.
2. If it fits, I sum up what we agreed on (what it does, its limits and what the tests must cover) and add the label `accepted`.
3. If the feature changes the [design](../design/spec.md), I change that document first.
4. You write the code and its tests, and open a pull request that links the issue.

The files in `design/plans/` are my own working plans. You don't need to write one.

## Pull requests

[DEVELOPMENT.md](DEVELOPMENT.md) explains the setup, the code's structure and rules, and every command.

- One topic per pull request.
- Run `./gradlew build` before you open it.
- Add a test for changed behaviour. For a bug fix, the test should fail without the fix.
- If players or server admins notice the change, update the page in `docs/` too.
- Give the pull request a title such as `fix: keep the scroll position when a player joins`. It becomes a line in the changelog, because your commits are squashed into one with this title. How you name the commits is up to you.

| Title starts with | For |
| --- | --- |
| `feat:` | Something new for players, server admins or mod developers |
| `fix:` | A bug fix |
| `docs:` | Documentation |
| `refactor:`, `perf:`, `test:`, `build:`, `ci:`, `style:`, `chore:` | Everything else |

A translation is a `feat:` if the language is new, otherwise a `fix:`.

The checks run on every pull request. [What they mean](DEVELOPMENT.md#checks-on-a-pull-request) is explained in DEVELOPMENT.md. If one fails and you don't see why, ask in the pull request.

## Use of AI

AI tools are allowed, with these rules:

- You understand what you submit, have tested it and can explain it.
- If AI wrote a substantial part, say so in the pull request.
- AI output that nobody reviewed gets closed. This also goes for issues and translations.

## Licence

Scoreline is under the [MIT licence](../LICENSE). By contributing, you agree that your contribution is too. If you add code, images or other files made by someone else, their licence must allow it, and the pull request must name the source and the licence.
