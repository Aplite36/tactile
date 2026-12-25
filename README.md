![Tactile: Steam Controller support for Minecraft Java](docs/images/banner.png)

**Play Minecraft: Java Edition with the 2026 Steam Controller.** Tactile covers the whole game, from the first menu to the last inventory slot, with the sticks, both trackpads, the back buttons and the haptics.

It isn't out yet. It's coming to Modrinth and CurseForge.

![The game with button hints on screen](docs/images/playing.jpg)

## What it does

- **Every menu works.** Move with the stick, the D-pad or the right trackpad. Hints show what each button does.
- **Fast inventories.** Take half a stack, place one, quick move, or hold R2 to spread a stack over several slots.
- **Typing with the trackpads.** An on-screen keyboard for chat, signs, books and commands.
- **Haptics from the game's own sounds.** Feel hits, explosions and low health. Choose how much you want.
- **Feel nearby sounds.** Doors, mobs and arrows, on the side they come from, for players who can't hear them.
- **Your own controls.** Give any button any action, including keys from other mods, and keep several profiles.

| Inventories | On-screen keyboard |
|---|---|
| ![Spreading a stack in the inventory](docs/images/inventory.jpg) | ![Typing in chat](docs/images/keyboard.jpg) |

| Your own controls | Haptics |
|---|---|
| ![The Controls page](docs/images/controls.jpg) | ![The haptics settings](docs/images/haptics.jpg) |

## Install

1. Install [Fabric](https://fabricmc.net/use/installer/) or NeoForge for your Minecraft version.
2. Put Tactile in your `mods` folder. On Fabric, add [Fabric API](https://modrinth.com/mod/fabric-api) too.
3. Quit Steam, connect the controller and start the game.

| Loader | Minecraft versions |
|---|---|
| Fabric | 26.4.1, 26.4, 26.3, 26.2, 26.1.2, 1.21.11, 1.21.1 |
| NeoForge | 1.21.1 |

The [install page](docs/install.md) has the steps for each launcher.

## Good to know

- **Quit Steam first.** It can take over the controller, and closing its window isn't enough.
- **On a Mac,** allow Input Monitoring for the app you start Minecraft with. Tactile shows you where.
- **Bluetooth** only gives simple haptics. Use the puck or a cable to feel everything.
- **Only you need the mod.** Servers don't.
- It has been tried with a real controller on a Mac, but not yet on Windows or Linux.

## Help

The [help page](docs/help.md) lists the buttons and fixes for common problems. Still stuck? [Report a problem](https://github.com/Aplite36/tactile/issues/new/choose).

## Building it yourself

`./dev` does everything, and downloads Java 25 the first time if you don't have it.

```
./dev run       start Minecraft with Tactile
./dev build     build the mod
./dev test      run the core tests
./dev gametest  play a test world with a simulated controller
./dev probe     show live controller input, without Minecraft
```

Add a version to use another one, such as `./dev run 26.3` or `./dev run 1.21.1-neoforge`.
`core/` talks to the controller and knows nothing about Minecraft. `fabric/` is the mod, built for each version with [Stonecutter](https://stonecutter.kikugie.dev).

## Licence and credits

Tactile is under the [Mozilla Public License 2.0](LICENSE). The software inside it is listed in [THIRD-PARTY.txt](THIRD-PARTY.txt).
What it knows about the controller comes from [SDL](https://github.com/libsdl-org/SDL), checked on a real one. Most of the code, and the drawing of the controller, were made with an AI assistant.

Tactile isn't made or endorsed by Valve, Mojang or Microsoft.
