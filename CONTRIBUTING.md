# Contributing to DocShelf

Thanks for helping! DocShelf is a small, one-person project, so a few simple rules keep it easy.

## Report a bug or ask for a feature
Open an [issue](https://github.com/ShanmukhPulavarthy/DocShelf/issues/new/choose) and pick the
bug or feature form. For bugs, include your phone model, Android version and DocShelf version
(Settings → About), plus the steps that cause it. Screenshots help a lot.

## Send code
1. Open an issue first so we can agree on the idea before you spend time on it.
2. Fork the repo, create a branch, and keep the change focused on one thing.
3. Build with `./gradlew assembleDebug lintDebug` (JDK 17) and test on a real phone if you can.
4. Open a pull request that explains what changed and why, with before/after screenshots for UI.

## Ground rules
- DocShelf never asks for the internet permission. Changes that need it won't be merged.
- Keep the Material 3 Expressive look and the crisp haptics style (no long buzzes).
- By contributing, you agree your work is released under the [MIT licence](LICENSE).

Please follow the [Code of Conduct](CODE_OF_CONDUCT.md).
