# Install Tactile

You need:

- Minecraft: Java Edition in one of the versions below
- [Fabric Loader](https://fabricmc.net/use/installer/) 0.20 or newer, or NeoForge
- [Fabric API](https://modrinth.com/mod/fabric-api) for your Minecraft version, if you use Fabric
- The Tactile jar file for your Minecraft version and loader

| Loader | Minecraft versions |
|---|---|
| Fabric | 26.4.1, 26.4, 26.3, 26.2, 26.1.2, 1.21.11, 1.21.1 |
| NeoForge 21.1.22 or newer | 1.21.1 |

The steps below use Fabric. For NeoForge on 1.21.1, pick **NeoForge** wherever they say Fabric and skip Fabric API. With the official launcher, use the [NeoForge installer](https://neoforged.net/) instead of the Fabric one.

Quilt doesn't work at the moment. Its newest loader is too old for Fabric API on 26.4.

## What has been tested

- **Mac:** Tactile has been used with a real controller, but only with the game started from Terminal. It hasn't been tried from any launcher on this page.
- **Linux:** the game starts with Tactile in a normal mods folder. No real controller has been tried.
- **Windows:** not tested.
- **Launchers:** the steps below come from each launcher's own documentation or source code, read on 24 December 2026. Nobody has followed them with Tactile yet.

## Before you play

1. Quit Steam. Closing its window isn't enough, because Steam keeps running and can take over the controller.
   - Windows and Linux: open the **Steam** menu and choose **Exit**.
   - Mac: open the **Steam** menu and choose **Quit Steam**.
2. Do the extra step for [Mac](#mac-allow-input-monitoring) or [Linux](#linux-allow-access-to-the-controller).
3. Connect the controller with the puck, a USB cable or Bluetooth.

If you need Steam open, you can try turning off Steam Input for Minecraft. This only works if you added Minecraft to your Steam library, and it hasn't been tested with Tactile.

1. Right-click Minecraft in your library and choose **Properties**, then **Controller**.
2. Under **Override for Minecraft**, choose **Disable Steam Input**.
3. Start the game again.

## Modrinth App

Works on Mac, Windows and Linux. [Download](https://modrinth.com/app)

1. Choose **Create new instance**, then **Custom setup**.
2. Pick **Fabric** as the loader and your Minecraft version. Choose **Create instance**.
3. Open the instance's **Content** tab and choose **Add content**. Find Fabric API and choose **Install**.
4. Go back to **Content**. Open the arrow next to **Add content**, choose **Upload files**, and pick the Tactile jar.
5. If the app asks you to confirm, choose **Install anyway**. **Sandbox and install** may stop Tactile from reaching the controller.
6. Start the instance.

Mac: allow Input Monitoring for **Modrinth App**.

Linux: use the AppImage, DEB or RPM, under **Show other packages** on the download page. The Flatpak [gives games access to standard input devices only](https://github.com/flathub/com.modrinth.ModrinthApp/blob/master/com.modrinth.ModrinthApp.yml), and Tactile needs more than that.

Source: [the app's button names](https://github.com/modrinth/code/blob/main/packages/ui/src/locales/en-US/index.json)

## Prism Launcher

Works on Mac, Windows and Linux. [Download](https://prismlauncher.org/download/)

1. Choose **Add Instance...**, then **Custom**.
2. Pick your Minecraft version. Under **Mod Loader**, choose **Fabric**, then **OK**.
3. Select the instance and choose **Edit...**, then **Mods**.
4. Choose **Download Mods**, find Fabric API, select it and confirm.
5. Choose **Add File** and pick the Tactile jar. You can also drag the jar into the window.
6. Start the instance.

Mac: allow Input Monitoring for **Prism Launcher**.

Linux: the Flatpak [has access to all devices](https://github.com/flathub/org.prismlauncher.PrismLauncher/blob/master/org.prismlauncher.PrismLauncher.yml), so you don't need to change its permissions. You still need the udev rules below.

Source: [adding mods in Prism Launcher](https://prismlauncher.org/wiki/help-pages/loader-mods/)

## Official Minecraft Launcher

Works on Mac, Windows and Linux. [Download](https://www.minecraft.net/en-us/download)

1. Start your Minecraft version once, then close the game and the launcher.
2. Download the [Fabric installer](https://fabricmc.net/use/installer/).
   - Windows: use the .exe. It doesn't need Java.
   - Mac and Linux: use the .jar. You may have to [install Java](https://docs.fabricmc.net/players/installing-java/) to open it.
   - Mac: if macOS blocks it, open **System Settings**, **Privacy & Security**, and choose **Open Anyway**.
3. Open the installer and pick your Minecraft version. Leave **Create Profile** checked and choose **Install**.
4. Put the Fabric API jar and the Tactile jar in your mods folder. Make the folder if it isn't there.
   - Windows: `%appdata%\.minecraft\mods`
   - Mac: `~/Library/Application Support/minecraft/mods`
   - Linux: `~/.minecraft/mods`
5. Open the launcher, pick the Fabric profile next to **Play**, and choose **Play**.

Mac: allow Input Monitoring for the Minecraft launcher.

Linux: Mojang offers a .deb, a .tar.gz and a link to the Arch package. The Flatpak on Flathub isn't listed on Mojang's download page.

Sources: [installing Fabric](https://docs.fabricmc.net/players/installing-fabric/windows), [installing mods](https://docs.fabricmc.net/players/installing-mods)

## CurseForge App

Works on Windows 10 and 11, macOS 13 or newer, and Ubuntu. [Download](https://www.curseforge.com/download/app)

1. Open the Minecraft section and choose **Create**.
2. Give the profile a name, pick your Minecraft version, and choose **Fabric**.
3. Open the profile and choose **Add More Content**. Find Fabric API and install it.
4. Open the three-dot menu, choose **Open Folder**, and put the Tactile jar in the `mods` folder. **Import** doesn't take single mods.
5. Start the profile.

Mac: the CurseForge App opens the official Minecraft Launcher unless you changed that in its settings. Allow Input Monitoring for the app that macOS names. If it doesn't ask, start with the Minecraft launcher, then try CurseForge.

Sources: [creating a profile](https://support.curseforge.com/support/solutions/articles/9000196904-creating-a-custom-profile-modpack), [getting started](https://support.curseforge.com/support/solutions/articles/9000218572-getting-started)

## Mac: allow Input Monitoring

macOS blocks the controller until you allow Input Monitoring for the app that started Minecraft. That's normally the launcher, or Terminal if you started the game from there. This hasn't been checked for each launcher, so if macOS names a different app, allow that one.

1. Start the game. If Tactile says macOS is stopping Minecraft from reading the controller, choose **Ask macOS**.
2. Open **System Settings**, **Privacy & Security**, **Input Monitoring**.
3. Turn on the app that started Minecraft.
4. Quit both Minecraft and the launcher fully, then start them again. Closing the window isn't enough.

Source: [Apple's Input Monitoring page](https://support.apple.com/guide/mac-help/control-access-to-input-monitoring-on-mac-mchl4cedafb6/mac)

## Linux: allow access to the controller

Linux only lets you open the controller if a udev rule says so. If the rule is missing, Tactile's settings say **The system is blocking the controller**.

1. Install the `steam-devices` package. It has Valve's rules, which cover every Valve controller.
   - Debian and Ubuntu: `sudo apt install steam-devices`
   - Fedora: `sudo dnf install steam-devices`
   - Arch, with multilib turned on: `sudo pacman -S steam-devices`
   - Others: copy [60-steam-input.rules](https://github.com/ValveSoftware/steam-devices/blob/master/60-steam-input.rules) to `/etc/udev/rules.d/`
2. Load the rules: `sudo udevadm control --reload-rules && sudo udevadm trigger`
3. Unplug the puck or cable and plug it back in. For Bluetooth, turn the controller off and on.

### Flatpak launchers

- Install the udev rules on your system. A Flatpak can't add them for you.
- The launcher needs permission for all devices. The narrower `input` permission [covers `/dev/input` only](https://docs.flatpak.org/en/latest/sandbox-permissions.html), and Tactile uses `/dev/hidraw`.
- To give it: `flatpak override --user --device=all APP_ID`. To take it back: `flatpak override --user --reset APP_ID`, which also clears any other changes you made for that app.
- This hasn't been tested with Tactile.

## If the game doesn't start

- **"requires version ... or later of fabric-api"**: add the newest Fabric API for your Minecraft version to the same mods folder, and remove the old one if there is one.
- **"only the wrong version is present"**: check that the Tactile jar is the one for your Minecraft version and loader.

## Check that it works

Open **Options**, **Controls**, **Tactile controller**. When the controller connects, a notice in the corner says how it's connected.

If it doesn't connect, see [No controller found](help.md#no-controller-found).
