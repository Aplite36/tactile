# Helping with Tactile

Thank you for wanting to help.

- **Found a problem or have an idea?** [Fill in a form](https://github.com/Aplite36/tactile/issues/new/choose).
- **Tested on Windows or Linux with a real controller?** Tell us how it went, even if everything worked.
- **Want to change the code?** For anything bigger than a small fix, open an issue first, so you don't spend time on something that won't fit.

## Changing the code

1. Fork the repository and make a branch.
2. Start the game with `./dev run`. The [readme](README.md#building-it-yourself) lists the other commands.
3. Add a test for what you change. In-game tests are in `fabric/src/gametest` and use a simulated controller.
4. Run `./dev test` and `./dev gametest`, then open a pull request.

The code is written for Minecraft 26.4, and the other versions are built from it. Notes such as `//? if >=1.21.9` choose the lines for each version.

Tactile doesn't take features that play for you, such as auto-click, turbo or aim assist. Don't copy code from other controller mods.

Your changes are shared under the same licence as Tactile, the [MPL 2.0](LICENSE).
