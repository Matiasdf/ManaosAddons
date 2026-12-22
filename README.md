# ManaosAddons

**Client-side** mod for Hypixel SkyBlock (Minecraft **26.2 / 26.3 / Fabric**) that replaces the 50/50 gambler chat result with an on-screen coin flip animation.

- `WOMP WOMP! You just DELETED a ...` → the coin spins and lands on a red **X**.
- `JACKPOT! You just DOUBLED a ...` → the coin spins and lands on a green **$**.

The original result messages are hidden **only on your client** while the coin is spinning. When the coin lands and the result is shown, the **original message is posted back to chat**. Apart from the optional `/pc` and `/gc` announcements, the Vanguard guild notice/party invites, and the Boop notifier, the mod does not send commands or automate gameplay.

If Hypixel sends **multiple results at once**, they are queued and animated **one by one** in the order received. Each one is posted back to chat when it lands.

## Requirements

- Minecraft **26.2** or **26.3**
- **Fabric Loader 0.20.1 or higher**
- **Fabric API**: `0.161.1+26.2` for Minecraft 26.2, or `0.161.0+26.3` for Minecraft 26.3

## Installation

1. Install Fabric for your Minecraft version (26.2 or 26.3) from the launcher.
2. Copy `ManaosAddons-1.1.4.jar` and the matching Fabric API jar into `%APPDATA%\.minecraft\mods`.
3. Launch the game with the Fabric 26.2 or 26.3 profile.

## Features

- Coin flip animation for your own 50/50 results.
- Burst handling: results detected within a 2-second window are grouped and played in order.
- Own follow-up messages are hidden: `Miraculously, this item was DOUBLED by their High Class Archfiend Helmet!` and `Tragically, this item was DELETED by their High Class Archfiend Helmet!` (and any other `Miraculously...DOUBLED` / `Tragically...DELETED` variant). They are held briefly and only hidden when a matching own `JACKPOT!` / `WOMP WOMP!` was detected; **follow-ups from other players are shown in chat** after a tiny delay (~0.2 s).
- Drop names always use their real rarity colour while the coin spins and when the result lands (dragon fragments are Epic, stacked drops such as slayer drops keep their rarity colour).
- Local result history (session/total), showing up to 5 items at once and scrollable.
- Selectable drops screen: choose which 50/50 items trigger the animation (saved across restarts), with a search box to find any drop and toggle it.
- Optional party/guild announce (`/pc`, and `/gc` 1 second after `/pc` when both are enabled). Ender Dragon announcements and result messages keep their rarity (`EPIC` / `LEGENDARY`).
- Vanguard helper: detects the mineshaft entry line (`⛏ <name> entered the mineshaft!`), checks the sidebar scoreboard for the `FAIR_1` Vanguard lobby and only then sends the guild notice once. During the next 50 seconds it automatically party-invites (1 second after the message) players asking in Guild chat with `inv`/`invite`/`invita...`/`invitación` (any variant), `yo...`, or `me`, up to a configurable 1, 2 or 3 people. If a `Party Leader, [rank] user, summoned you to their server.` message was seen in the previous minute, the Vanguard mechanic is skipped.
- Ragnarock HUD: detects the action bar `CASTING IN 3s/2s/1s` followed by the wolf howl sound. On cast, at the exact same instant, it shows the movable damage/cooldown HUD (only the fixed 10s damage countdown and 20s cooldown countdown) and a separate big movable cast text with configurable text, duration (supports milliseconds) and size. Both can be dragged independently and resized with the mouse wheel or `+`/`-`. Includes a Ragnarock volume slider, a selector with Minecraft sounds (`block.amethyst.break1`, `sounds.note.bell`, `sounds.note.bit`, `sounds.note.harp`, `sounds.note.iron_xylophone`, `entity.wolf.hurt1`, `entity.cat.meow3`, `entity.cat.meow4`, `block.bell.bell_use01`) and a small Play button to test the sound and volume from the menu.
- Curated drops catalog with Slayer fragments (`Revenant`, `Tarantula`, `Sven`, `Voidgloom`, `Inferno`) and no external price list.
- Boop notifier: shows the `boop.png` image with a pink `Boop!` caption when someone boops you, and plays its own local boop sound.
- In-game menu with Spanish/English language switch; remembers the last tab and menu location across restarts.
- Coin and Boop volume sliders separate from Minecraft's volume.

## Commands

| Command | Description |
| --- | --- |
| `/ma` or `/manaosaddons` | Opens the mod menu. |
| `/coinhistorial` | Opens the history tab. |
| `/coinstop` | Stops the current animation and clears the queue. |

## How it works

| Part | File | Description |
| --- | --- | --- |
| Mod entrypoint | `src/main/java/com/cointoss/CoinTossClient.java` | Registers chat filter, HUD overlay, commands, and config loading. |
| Detection | `src/main/java/com/cointoss/ChatFilter.java` | Listens to server messages, detects `WOMP WOMP!` / `JACKPOT!`, extracts the item name, hides the message, groups bursts, and replays it to chat on landing. |
| Item names | `src/main/java/com/cointoss/ItemNames.java` | Normalizes and cleans item names (glyphs, enchanted-book wrappers). |
| Vanguard | `src/main/java/com/cointoss/VanguardParty.java` | Mineshaft entry + `FAIR_1` scoreboard detection, party summon suppression, guild notice and delayed party invites. |
| Ragnarock | `src/main/java/com/cointoss/RagnarockHud.java` / `RagnarockHudPositionScreen.java` / `RagnarockSound.java` | Action bar + wolf sound detection, separate movable damage/cooldown HUD and big cast text, configurable cast sound/volume. |
| Animation | `src/main/java/com/cointoss/CoinFlipOverlay.java` | Result queue, coin drawing, spin/landing animation, effects, and result labels. |
| Drawing | `src/main/java/com/cointoss/Paint.java` | Color, shape, and text helpers. |
| Sound | `src/main/java/com/cointoss/Sfx.java` / `DirectAudio.java` | Local slot-like ticks and win/loss sounds, played with mod-controlled volume. |
| Menu/UI text | `src/main/java/com/cointoss/ManaosMenuScreen.java` / `I18n.java` | In-game menu and Spanish/English strings. |

### How the coin is drawn

It does not use textures/models for the coin face: the coin is rasterized with `fill(...)` and the spin is simulated by squashing the width with `|cos(θ)|`. This avoids missing-asset issues and does not require registering new render pipelines.

## Quick tweaks

In `CoinFlipOverlay.java`:

```java
private static final float SPIN_SECONDS  = 3.00f; // normal spin duration
private static final float TOTAL_SECONDS = 6.40f; // normal total time on screen
private static final float RADIUS        = 34.0f; // coin size
private static final float TURNS         = 6.0f;  // turns before landing
```

(Dye items use longer dedicated values.)

In `Sfx.java` you can change the sounds (for example `NOTE_BLOCK_PLING`, `PLAYER_LEVELUP`, `VILLAGER_NO`).

If Hypixel changes the message text, you only need to update the markers in `ChatFilter.java`:

```java
private static final String LOSS_MARKER = "WOMP WOMP!";
private static final String WIN_MARKER  = "JACKPOT!";
```

## Testing without Hypixel

In a world with cheats enabled, you can simulate the messages with system commands
(the same kind Hypixel uses, not player chat):

```mcfunction
/tellraw @a {"text":"JACKPOT! You just DOUBLED a Necron's Handle"}
/tellraw @a {"text":"WOMP WOMP! You just DELETED a Necron's Handle"}
```

The message should disappear from chat, the coin should appear, and when it lands the message should return to chat.

## Burst order

When Hypixel sends **multiple results at once** (several items in the same burst),
the mod hides all of them, queues them, and shows **one coin per result**, one
after another in the order they arrived.

When each coin lands, its original message is posted back to chat (at the same
moment the result is shown).

Burst rules:

1. Messages arriving within **2 seconds** (from the first detected message) are grouped.
2. They are animated in a queue in arrival order.
3. When each coin lands, its original message appears in chat.
4. If there are more items in the queue, the overlay shows the next item(s) on the side.

The old `prices.txt` list and price-based sorting were removed.

## Build

You need **JDK 25 or higher** (the build targets Java 25).

```bat
gradlew.bat build
```

The jar is generated at `build/libs/ManaosAddons-1.1.4.jar`.

For an automatic preview (launches the client, enters a world, and simulates a
3-result burst every 20 seconds, without sending anything to the server):

```bat
gradlew.bat runClient -Pdemo -PquickWorld=worldName
```

> Note: the project uses Loom `1.19-SNAPSHOT` + Gradle 9.4.1 (Fabric template setup for 26.2). The first build downloads Minecraft and mappings (it can take a few minutes).

## Notice

This is a client-side quality-of-life mod (similar to Skytils/NEU chat filters). It does not modify server gameplay, does not send packets by itself, and does not automate any action. The only optional server commands are `/pc` and `/gc` result announcements when you enable them in the menu.
