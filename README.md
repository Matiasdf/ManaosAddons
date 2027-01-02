# ManaosAddons

**Client-side** mod for Hypixel SkyBlock (Minecraft **26.2 / 26.3 / Fabric**) that replaces the 50/50 gambler chat result with an on-screen coin flip animation.

- `WOMP WOMP! You just DELETED a ...` → the coin spins and lands on a red **X**.
- `JACKPOT! You just DOUBLED a ...` → the coin spins and lands on a green **$**.

The original result messages are hidden **only on your client** while the coin is spinning. When the coin lands and the result is shown, the **original message is posted back to chat**. The mod can also send optional `/pc` and `/gc` announcements, the Mineshaft/Vanguard guild notice and party invites, and Boop sounds; everything else stays local.

If Hypixel sends **multiple results at once**, they are queued and animated **one by one** in the order received. Each one is posted back to chat when it lands. Stopping the animation or a render error returns hidden/queued messages to chat instead of swallowing them.

## Requirements

- Minecraft **26.2** or **26.3**
- **Fabric Loader 0.20.1 or higher**
- **Fabric API**: `0.161.1+26.2` (or newer 26.2 build) for Minecraft 26.2, or `0.161.0+26.3` for Minecraft 26.3

## Installation

1. Install Fabric for your Minecraft version (26.2 or 26.3) from the launcher.
2. Copy `ManaosAddons-1.2.jar` and the matching Fabric API jar into `%APPDATA%\.minecraft\mods`.
3. Launch the game with the Fabric 26.2 or 26.3 profile.

## Features

- Coin flip animation for your own 50/50 results.
- Burst handling: results arriving in the same instant/tick are grouped and played in order.
- Own follow-up messages are hidden: `Miraculously, this item was DOUBLED by their High Class Archfiend Helmet!` and `Tragically, this item was DELETED by their High Class Archfiend Helmet!` (and any other `Miraculously...DOUBLED` / `Tragically...DELETED` variant that starts with the marker). Follow-ups from other players are shown in chat after a tiny delay (~0.2 s).
- Corpse profit filter: hides `[Skyblocker] Corpse Profit: ...` and `[SkyHanni] Profit for Lapis/Umber/Tungsten/Vanguard Corpse: ...` while a coin flip is rolling so the result is not spoiled; those lines are replayed to chat if no animation triggers, and are not replayed when they would spoil the result.
- Drop names always use their real rarity colour while the coin spins and when the result lands (dragon fragments are Epic, stacked drops such as slayer drops keep their rarity colour).
- Local result history (session/total), showing up to 5 items at once and scrollable, with search, a clickable star under each count to favorite items (favorites are saved and sorted above everything else), click-to-copy and delete-all.
- Femme Soule Mode (50/50 tab): on a win, a larger animated character spawns at the same fixed spot directly left of the coin, picks a random GIF animation/direction, and plays its audio; on a loss, everything freezes for 2 seconds, switches to the loss GIF with a serious face, then explodes character by character with a creeper explosion sound.
- Selectable drops screen: choose which 50/50 items trigger the animation (saved across restarts), with a search box to find any drop and toggle it.
- Optional party/guild announce (`/pc`, and `/gc` 1 second after `/pc` when both are enabled). Ender Dragon announcements and result messages keep their rarity (`EPIC` / `LEGENDARY`).
- Mineshaft / Vanguard helper (Mineshaft tab): detects Vanguard mineshaft entry lines, checks the sidebar scoreboard for the Mineshaft lobby (optional confirmation, not required), sends the guild notice once with a 15-second duplicate cooldown, and during the next 50 seconds automatically party-invites players who write **exactly** `!inv` in Guild chat (1 second after the message, then a 2-second cooldown between invites), up to a configurable 1, 2 or 3 people. The bridge bot name is configurable (default `Kalihmortime`). If a party join, another miner's mineshaft entry in the last 30 chat lines/30 seconds (own name ignored), or a `Party Leader, [rank] user, summoned you to their server.` message in the previous minute was seen, the mechanic is skipped; queued invitations are cleared on disconnect. A movable/resizable 30-second cooldown HUD starts after the `[rank] (user) entered Glacite Mineshafts` chat line.
- Ragnarock HUD: detects the action bar (and chat copies) `CASTING IN 3s/2s/1s` followed by the wolf howl sound, with three mutually exclusive casting countdown modes: start from `CASTING IN 3s` (shows whole seconds `3`, `2` and then tenths from `1`: `1`, `0.9`, `0.8`, ...), start from `CASTING IN 1s` (1s millisecond countdown), or reset a 1s countdown on every second while keeping the server number (`3`, `2`, `1`) ticking down with tenths (re-anchored by the lever-click sound, with lever-click fallback if the action bar is hidden). The movable damage/cooldown HUD shows the casting countdown, fixed 10s damage countdown and 20s cooldown countdown, and shows `CANCELLED` when the server reports `Ragnarock was cancelled due to taking damage!`. A separate big movable cast text has configurable text, duration (supports milliseconds) and size. Both can be dragged independently and resized with the mouse wheel or `+`/`-`. Includes a Ragnarock volume slider, a selector with Minecraft sounds (`block.amethyst.break1`, `sounds.note.bell`, `sounds.note.bit`, `sounds.note.harp`, `sounds.note.iron_xylophone`, `entity.wolf.hurt1`, `entity.cat.meow3`, `entity.cat.meow4`, `block.bell.bell_use01`, `sounds.random.successful_hit`, `entity.endermen.hit1`, `entity.enderdragon.hit1`, `item.trident.ground_impact1`, `item.trident.thunder1`, `item.trident.return1`, `block.end_portal.eyeplace1`, `land_death`), a Play button, and an option to mute the default wolf howl.
- Curated drops catalog with Slayer fragments (`Revenant`, `Tarantula`, `Sven`, `Voidgloom`, `Inferno`), `Kuudra/Nether` drops and the End category, and no external price list.
- Boop notifier: shows the `boop.png` image with a pink `Boop!` caption when someone boops you, and plays its own local boop sound.
- Hud tab: optional held item in F5 (third person), drawn as in first person, using Minecraft's own first-person hand/item renderer.
- Waypoints tab (`/mawp`): organize waypoints into categories (create, rename, delete, enable/disable). Each category has a Create button that adds a waypoint at your current position; waypoint coordinates are shown in the editor and can be edited manually as X/Y/Z. The menu remembers the expanded category, the expanded waypoint and the scroll position. Each waypoint can be enabled/disabled, renamed and deleted (with a confirmation popup), and renders in the world with a ground circle whose fill reaches the exact border (toggleable), configurable circle borders (toggleable), a solid vertical pillar in the waypoint color around the whole circle going upward (toggleable, up to 100 blocks high) and a name label above the waypoint (toggleable). The area radius is configurable in 0.5-block steps up to 500 blocks. Color is chosen with an HSV picker (saturation/brightness square plus hue bar) or by typing a hex code (`#RRGGBB`), with an opacity slider. Entry activation uses the circle radius horizontally and extends from the base up to the pillar height vertically. With a per-waypoint cooldown (minimum 5 seconds) it can send an editable `/pc` party message and/or show a separate editable on-screen note (plain text, no background or border) while you remain inside; the note position and size are edited in a full-screen drag HUD screen (mouse wheel or `+`/`-` to resize). Waypoints are saved in `config/cointoss/waypoints.txt`.
- Block Changer tab (`/mabc`, `/mablock`, `/mablockchange`, slot directly below Waypoints): purely **visual client-side** block replacement. Organize rules into categories (create, rename, delete, enable/disable). Each category can hold block type rules (a searchable block picker with icons chooses the original block and the replacement block, including water and lava; the replacement applies to every loaded block of that type; the category header lists every generally replaced block separated by commas) and hand-picked position overrides (press **Aim block** while looking at a block—including water or lava—to capture its exact X/Y/Z; the override always renders its replacement at that position, regardless of what block is really there, and has the highest priority over every type rule). Next to **Aim block** every category has its own configurable keybind: pressing it in-game aims and captures the looked-at block without opening the menu, using the last replacement block selected in that category; the keybind shows red when it is already used by another category or by a Minecraft control. Below the category name, chat message rules can enable the category, disable it, or enable it only for a configurable number of seconds/minutes; messages are matched by the visible chat line exactly as seen. Coordinates can also be edited as X/Y/Z, each rule/position can be enabled/disabled and deleted (with a confirmation popup), and `Air (hide)` can be chosen as a replacement. The original block is rendered as the chosen replacement block (even if the original is a slab, stairs, fence, water or lava), using only the client-side chunk mesh (works with the vanilla renderer and with Sodium, which builds meshes from its own `LevelSlice`; both paths are hooked); the real world, collisions, raycasts and inventory are never touched, no packets are sent, and the menu remembers the expanded category/editors/scroll position. Rules are saved in `config/cointoss/blockchanger.txt`.
- Chat emojis: `:shortcode:` text in chat messages is drawn as a small color emoji (2933 Discord-style shortcodes, including flags, skin tones, ZWJ sequences and newer Unicode emojis, rendered from Twemoji v17.0.3 sprites). In the chat input, typing `:plea` shows matching shortcode suggestions and Tab completes/cycles them (for example `:pleading_face:`), using vanilla Minecraft's suggestion list.
- In-game menu with Spanish/English language switch; remembers the last tab and menu location across restarts.
- Coin and Boop volume sliders separate from Minecraft's volume.

## Commands

| Command | Description |
| --- | --- |
| `/ma` or `/manaosaddons` | Opens the mod menu. |
| `/coinhistorial` | Opens the history tab. |
| `/mawp` | Opens the Waypoints tab. |
| `/mabc`, `/mablock`, `/mablockchange` | Opens the Block Changer tab. |
| `/coinstop` | Stops the current animation, returns queued messages to chat, and clears the queue. |

## How it works

| Part | File | Description |
| --- | --- | --- |
| Mod entrypoint | `src/main/java/com/cointoss/CoinTossClient.java` | Registers chat filter, HUD overlays, commands, and config loading. |
| Detection | `src/main/java/com/cointoss/ChatFilter.java` | Listens to server messages, detects `WOMP WOMP!` / `JACKPOT!`, extracts the item name, hides the message, groups bursts, and replays it to chat on landing. Also filters corpse profit results and follow-ups. |
| Item names | `src/main/java/com/cointoss/ItemNames.java` | Normalizes and cleans item names (glyphs, enchanted-book wrappers). |
| History | `src/main/java/com/cointoss/CoinHistory.java` | Session/total history, favorites, sorting, and atomic saving with damaged-file backup. |
| Mineshaft / Vanguard | `src/main/java/com/cointoss/VanguardParty.java` / `MineshaftHud.java` / `MineshaftHudPositionScreen.java` | Mineshaft entry detection, party summon suppression, guild notice, delayed `!inv` party invites, and the 30-second cooldown HUD. |
| Femme Soule | `src/main/java/com/cointoss/FemmeSoule.java` | Femme Soule spawn, loss, and explosion animation on coin results. |
| Ragnarock | `src/main/java/com/cointoss/RagnarockHud.java` / `RagnarockCountdownMode.java` / `RagnarockHudPositionScreen.java` / `RagnarockSound.java` | Action bar + wolf/lever sound detection, three casting countdown modes, casting/cancelled state, separate movable damage/cooldown HUD and big cast text, configurable cast sound/volume. |
| Dragon Profit Tracker | `src/main/java/com/cointoss/DragonProfitTracker.java` / `DragonProfitHud.java` / `DragonProfitHudPositionScreen.java` | Tracks dragon drops (session/total) from landed 50/50 results and a +1 dragon counter from `(name) DRAGON DOWN!` chat lines, fixed priority order (Pearlescent Dye, Legendary/Epic Ender Dragon, Power VII, Dragon Claw, rest), movable HUD and menu tab. Unanimated `JACKPOT!`/`WOMP WOMP!` results (items not enabled in Drops) still update the 50/50 history and dragon tracker. |
| Waypoints | `src/main/java/com/cointoss/Waypoints.java` / `WaypointHud.java` / `WaypointHudPositionScreen.java` | Category waypoints (no island detection), gizmo world rendering (filled ground circle matching the border + borders + solid perimeter pillar + label), HSV/hex color picker, separate party and on-screen messages, draggable/resizable note editor, pillar-height-based vertical activation, entry actions with per-waypoint and global safety cooldowns, remembered menu state, and persistent `waypoints.txt` storage. |
| Block Changer | `src/main/java/com/cointoss/BlockChanger.java` / `BlockCatalog.java` / `mixin/RenderSectionRegionMixin.java` / `mixin/SodiumLevelSliceMixin.java` | Client-only category folders with block type rules and hand-picked X/Y/Z overrides, per-category in-game aim keybinds (with Minecraft-control/category conflict detection) using the last picked replacement block, chat-message triggers (enable, disable and timed enable), searchable block catalog, immutable render snapshot, a `RenderSectionRegion` hook for vanilla chunk meshes and an optional `LevelSlice` hook for Sodium chunk meshes (plus a Sodium rebuild refresh), and `blockchanger.txt` storage. Purely visual: no packets, no effect on gameplay. |
| Chat emojis | `src/main/java/com/cointoss/EmojiRegistry.java` / `mixin/ChatComponentMixin.java` / `mixin/CommandSuggestionsMixin.java` / `assets/cointoss/emoji/shortcodes.tsv` / `assets/cointoss/textures/font/emoji.png` / `assets/minecraft/font/default.json` | Maps each unique Twemoji sprite (Twemoji v17.0.3, CC-BY 4.0, see `assets/cointoss/emoji/LICENSE-TWEMOJI.txt`) to a Private Use Area codepoint drawn by a custom bitmap font provider; rewrites `:shortcode:` text in chat components (preserving styles, siblings and translation args) and adds prefix-matched shortcode suggestions with Tab completion in the chat input. |
| Animation | `src/main/java/com/cointoss/CoinFlipOverlay.java` | Result queue, coin drawing, spin/landing animation, effects, and result labels. |
| Drawing | `src/main/java/com/cointoss/Paint.java` | Color, shape, and text helpers. |
| Sound | `src/main/java/com/cointoss/Sfx.java` / `DirectAudio.java` | Local slot-like ticks and win/loss sounds, played with mod-controlled volume off the render thread. |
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

1. Messages arriving in the same instant/tick burst are grouped.
2. They are animated in a queue in arrival order.
3. When each coin lands, its original message appears in chat.
4. If there are more items in the queue, the overlay shows the next item(s) on the side.

The old `prices.txt` list and price-based sorting were removed.

## Build

You need **JDK 25 or higher** (the build targets Java 25).

```bat
gradlew.bat build
```

The jar is generated at `build/libs/ManaosAddons-1.2.jar`.

For an automatic preview (launches the client, enters a world, and simulates a
3-result burst every 20 seconds, without sending anything to the server):

```bat
gradlew.bat runClient -Pdemo -PquickWorld=worldName
```

> Note: the project uses Loom `1.19.7` + Gradle `9.8.2` (Fabric setup for 26.2/26.3). The first build downloads Minecraft and mappings (it can take a few minutes).
>
> To build explicitly for Minecraft 26.3: `gradlew.bat build -Pminecraft_version=26.3 -Pfabric_api_version=0.161.0+26.3`

## Notice

This is a client-side quality-of-life mod (similar to Skytils/NEU chat filters). It does not modify server gameplay and sends no packets for rendering, waypoints, Block Changer rules, HUD, tracking or any other client-side feature. **The only server-bound actions in the entire mod are party/guild chat messages and party invites you explicitly enable** (`/pc` and `/gc` result announcements, the optional Mineshaft/Vanguard guild notice and party invites `/p <name>`, and the optional waypoint `/pc` message with a minimum 5-second per-waypoint cooldown plus a hard 3-second global cooldown). Keep it that way.

Una versión en español de las instrucciones de instalación está disponible en `INSTALAR.txt`.
