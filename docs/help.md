# Help

This page is about using Tactile with the 2026 Steam Controller.
To install the mod, see [How to install Tactile](install.md).

## First start

1. Quit Steam. Steam also reads the controller, and the two get in each other's way.
2. Turn on the controller, and plug in the puck if you use it.
3. Start Minecraft. A message in the corner says "Steam Controller connected".
4. On the title screen, Tactile asks a few questions. You can change every answer later.

You can also turn the controller on after Minecraft has started. Tactile looks for it every second.

On a Mac, Minecraft needs a permission first. See [Mac: allow Input Monitoring](#mac-allow-input-monitoring).

## The buttons

| Press | What it does |
|---|---|
| Left stick | Move. Push it forward twice quickly to sprint |
| Right stick | Look around |
| A | Jump |
| B | Drop item |
| X | Swap hands |
| Y | Inventory |
| L1 and R1 | Previous and next slot |
| L2 | Use or place |
| R2 | Attack or break |
| L3 | Sneak |
| R3 | Change the camera view |
| D-pad up | Pick block |
| D-pad down | Chat |
| Left trackpad | Slide to change slot |
| View | Player list |
| Menu | Pause |
| Steam | Quick menu |

L4, L5, R4 and R5 do nothing until you choose something for them.

## Open the settings

1. Press the Steam button.
2. Choose "All settings".

With a mouse, open Options, Controls, "Tactile controller..." instead.
With the mod Mod Menu, you can also open them from its list of mods.

## Puck, cable or Bluetooth

| | Puck | USB cable | Bluetooth |
|---|---|---|---|
| Buttons, sticks and trackpads | Yes | Yes | Yes |
| Haptics | Full | Full | Simple pulses for a few things, such as damage and explosions |

Use the puck if you can. The puck and Bluetooth have been tried on a Mac with a real controller.
The cable, Windows and Linux are supported in the mod, but nobody has confirmed them on a real controller yet.

If more than one way is connected, Tactile picks the puck first, then the cable, then Bluetooth.
It uses one controller at a time.

## No controller found

Try these in order. Look for the "Steam Controller connected" message after each one.

1. Check that the controller is on and charged.
2. Quit Steam fully. Closing its window may leave it running.
3. Close other apps that use controllers.
4. Unplug the puck or the cable and plug it in again.
5. Try another way to connect: puck, cable or Bluetooth.
6. Restart Minecraft.

To see what Tactile thinks, open the settings with the mouse. Choose "More", then "Controller". The card shows one of these:

- **No controller connected.** Your computer doesn't see the controller. Use the steps above.
- **macOS is blocking the controller.** See the next section.
- **The system is blocking the controller.** Your computer sees the controller, but Minecraft can't open it. On Linux, see [Linux: allow the controller](#linux-allow-the-controller). On Windows, close other apps that use it.
- **Controller support didn't load.** Report it. See [Report a problem](#report-a-problem).

Tactile only works with the 2026 Steam Controller. It ignores the 2015 one and other brands.

The controller also does nothing while another window is in front of Minecraft. Click the game once.

## Mac: allow Input Monitoring

macOS blocks the controller until you allow it. Tactile shows a page about this on the title screen.

1. Choose "Ask macOS". That adds the app to a list in System Settings.
2. Choose "Open System Settings". Go to Privacy & Security, then Input Monitoring.
3. Turn on the app you start Minecraft with, such as Minecraft Launcher, Modrinth App, Prism Launcher or CurseForge.
   If it isn't there, press + under the list and pick it from Applications.
4. Quit Minecraft and that app fully, then open them again. Closing the window isn't enough.

If you change to another launcher, allow that one too.

## Linux: allow the controller

Linux normally keeps apps away from the controller until a rule allows them.
Your system may already have the rule if you installed Steam from its packages.
These steps come from how Linux handles such devices. They have not been tried with a real controller yet.

1. Make a file named `/etc/udev/rules.d/70-steam-controller.rules` with these two lines:

   ```
   KERNEL=="hidraw*", ATTRS{idVendor}=="28de", MODE="0660", TAG+="uaccess"
   KERNEL=="hidraw*", KERNELS=="*28DE:*", MODE="0660", TAG+="uaccess"
   ```

   The first line is for the puck and the cable. The second is for Bluetooth.
2. Run `sudo udevadm control --reload-rules && sudo udevadm trigger`.
3. Unplug the puck or the cable and plug it in again. For Bluetooth, turn the controller off and on.

A launcher from Flatpak or Snap may need permission to use devices as well.

## Steam takes the controller

If buttons do two things, or the controller moves your mouse outside the game, Steam is probably still running.
Tactile says "Steam is running" in the corner when it finds Steam, once each time you start the game.

1. Quit Steam fully.
2. Start Minecraft from its own launcher, not from Steam.

## No haptics

1. Open the settings, choose "Haptics", and check that "How much to feel" isn't "Off".
2. Raise "Haptic strength".
3. In the settings, choose "More", then "Controller", then "Test haptics".
4. Check how you are connected. Over Bluetooth you only feel simple pulses. Use the puck for the rest.

If the test works but some things feel like nothing, that may be normal. "Light" is the default.
It leaves out mining, footsteps, blocks and items, creatures, music and rain, because they buzz all the time.
Choose "Everything" to feel them, or "Choose effects" to pick.

Most effects are made from the game's sounds.

## Typing

The on-screen keyboard opens when you press D-pad down for chat, or press A on a text box.

| Press | What it does |
|---|---|
| Trackpads | Touch to find a key, press to type it. Each one has half of the keys |
| D-pad or left stick, then A | Pick a key and type it |
| X | Delete |
| Y | Space |
| L2 | Hold for capital letters |
| L1 and R1 | Move the text cursor |
| R2 | Fill in the suggestion |
| View | Numbers and symbols |
| Menu | Send or Done, the same as the blue key |
| B | Close |

Signs and books also have a "New line" key.

You can turn it off in the settings under "Menus and typing", "On-screen keyboard".

## Change what a button does

1. Open the settings and choose "Controls".
2. Pick a button and press A. To jump to a button, press X and then press that button.
3. Choose what it should do.

Press Y to undo. "Layout" on the same page has ready-made layouts, including three for the back buttons.
The Steam button always opens the quick menu.

You can choose actions from other mods under "More actions and mods".

Another mod for controllers, such as Controlify, reads the controller too, and one press can then do two things.
Keep the one you want and remove the other.

With the mod Controlling, the D-pad can't leave the search box on Minecraft's Key Binds page. Slide on the right
trackpad and click instead.

## Go back to the defaults

- **One setting:** move to it and press X.
- **All buttons:** choose "Controls", then "Layout", then "Reset all controls".
- **Everything:** choose "More", then "Reset all settings", and press it a second time. Your saved profiles stay.

If you can't get into the settings, quit Minecraft and open the `config` folder in your Minecraft folder.
Delete `tactile_controller.json` and the folder `tactile_controller/profiles`. This deletes your saved profiles too.
With only the first one gone, Tactile brings your settings back from the profile you used last.
It does the same if the file is damaged, and shows a message to tell you.

## Report a problem

1. Open the settings, choose "More", then "Report a problem". This opens the
   [problem list on GitHub](https://github.com/Aplite36/tactile/issues). You need a free GitHub account to write there.
2. Write what you did, what happened, and what you expected.
3. Add your Minecraft version, your Tactile version, and your computer's system. The Tactile version is at the bottom of "More".
4. Say how you connect: puck, cable or Bluetooth.
5. If the game crashed, add the newest file from the `crash-reports` folder. If not, add `logs/latest.log`.

Anyone can read what you post. The log can hold your player name and your computer's user name, so check it first.
