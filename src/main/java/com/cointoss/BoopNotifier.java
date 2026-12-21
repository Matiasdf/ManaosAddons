package com.cointoss;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Shows the Boop! image when another player sends a Hypixel /boop.
 * The mod also plays its own local boop sound, controlled by its own volume slider.
 */
public final class BoopNotifier {
    private static final Identifier BOOP_IMAGE =
            Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "textures/gui/boop.png");

    private static final long DISPLAY_TIME_MS = 4000L;
    private static final long FADE_TIME_MS = 1000L;

    // Actual texture size of boop.png; keeps the real aspect ratio on screen.
    private static final int TEXTURE_WIDTH = 426;
    private static final int TEXTURE_HEIGHT = 412;
    private static final int IMAGE_WIDTH = 170;
    private static final int IMAGE_HEIGHT = Math.round(IMAGE_WIDTH * (TEXTURE_HEIGHT / (float) TEXTURE_WIDTH));
    private static final int SCREEN_MARGIN = 8;

    private static final Random RANDOM = new Random();
    private static final List<BoopPopup> POPUPS = new ArrayList<>();
    private static long lastTriggerMs = 0L;

    private BoopNotifier() {
    }

    public static void register() {
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, chatType, timestamp) ->
                checkMessage(message == null ? "" : message.getString()));

        ClientReceiveMessageEvents.GAME.register((message, overlay) ->
                checkMessage(message == null ? "" : message.getString()));

        // Render on the same always-visible HUD layer used by the coin overlay.
        // (Attaching before CHAT can skip drawing while chat is hidden.)
        HudElementRegistry.attachElementAfter(
                VanillaHudElements.MISC_OVERLAYS,
                Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "boop_overlay"),
                BoopNotifier::renderOverlay
        );
    }

    private static void checkMessage(String message) {
        if (!Config.boopEnabled || message == null) {
            return;
        }
        // Cheap pre-check before stripping colour codes / regexes on every chat line.
        if (!message.toLowerCase(Locale.ROOT).contains("boop")) {
            return;
        }
        String plain = stripColors(message).trim();
        if (plain.isEmpty()) return;
        if (!isBoopMessage(plain)) {
            return;
        }

        long now = Util.getMillis();
        if (now - lastTriggerMs < 250L) return; // avoid double trigger from CHAT+GAME
        lastTriggerMs = now;

        synchronized (POPUPS) {
            POPUPS.add(new BoopPopup(now));
        }
        Sfx.boop();
    }

    private static boolean isBoopMessage(String plain) {
        String lower = plain.toLowerCase(Locale.ROOT)
                .replace('\u00A0', ' ')
                .replaceAll("\\s+", " ")
                .trim();
        if (lower.isEmpty()) return false;

        // Incoming Hypixel /boop look like:
        //   "From [MVP+] Name: Boop!"
        //   "From Name: Boop!"
        // Some mods add a prefix, so accept "from " at the start or embedded.
        if (lower.startsWith("from ") || lower.contains(" from ")) {
            if (lower.matches(".*\\bbooped you!*$")) return true;
            int colon = lower.lastIndexOf(':');
            if (colon >= 0) {
                String tail = lower.substring(colon + 1).trim();
                if (tail.matches("boop!*")) return true;
            }
        }
        return false;
    }

    private static String stripColors(String s) {
        // Remove section-sign / ampersand color codes and normalize whitespace.
        String noCodes = s.replaceAll("(?i)(?:\u00A7|&)[0-9a-fk-or]", "");
        return noCodes.replaceAll("\\s+", " ").trim();
    }

    private static void renderOverlay(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        if (!Config.boopEnabled) {
            return;
        }
        long now = Util.getMillis();
        int screenWidth = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();

        synchronized (POPUPS) {
            Iterator<BoopPopup> iterator = POPUPS.iterator();
            while (iterator.hasNext()) {
                BoopPopup popup = iterator.next();
                long elapsed = now - popup.createdAt;
                if (elapsed >= DISPLAY_TIME_MS) {
                    iterator.remove();
                    continue;
                }

                float alpha = 1.0f;
                long fadeStartsAt = DISPLAY_TIME_MS - FADE_TIME_MS;
                if (elapsed > fadeStartsAt) {
                    alpha = 1.0f - (float) (elapsed - fadeStartsAt) / FADE_TIME_MS;
                }

                if (!popup.positionChosen) {
                    int maxX = Math.max(SCREEN_MARGIN, screenWidth - IMAGE_WIDTH - SCREEN_MARGIN);
                    int maxY = Math.max(SCREEN_MARGIN, screenHeight - IMAGE_HEIGHT - SCREEN_MARGIN);
                    popup.x = SCREEN_MARGIN + RANDOM.nextInt(Math.max(1, maxX - SCREEN_MARGIN + 1));
                    popup.y = SCREEN_MARGIN + RANDOM.nextInt(Math.max(1, maxY - SCREEN_MARGIN + 1));
                    popup.positionChosen = true;
                }

                RenderCompat.blit(
                        graphics,
                        BOOP_IMAGE,
                        popup.x,
                        popup.y,
                        0.0f,
                        0.0f,
                        IMAGE_WIDTH,
                        IMAGE_HEIGHT,
                        TEXTURE_WIDTH,
                        TEXTURE_HEIGHT,
                        TEXTURE_WIDTH,
                        TEXTURE_HEIGHT,
                        ARGB.white(Paint.clamp(alpha, 0f, 1f))
                );

                // Draw the "Boop!" caption on top of the image (fades with it).
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft != null && minecraft.font != null) {
                    int a = Math.round(Paint.clamp(alpha, 0f, 1f) * 255f);
                    // Pink like Hypixel's normal "Boop!" (same pink in 26.2 and 26.3).
                    int textColor = (a << 24) | 0xFF55FF;
                    int shadowColor = (Math.round(Paint.clamp(alpha * 0.75f, 0f, 1f) * 255f) << 24);
                    graphics.pose().pushMatrix();
                    graphics.pose().translate(popup.x + IMAGE_WIDTH / 2f, popup.y + IMAGE_HEIGHT - 24f);
                    graphics.pose().scale(1.6f, 1.6f);
                    Paint.centeredText(graphics, minecraft.font, "Boop!", 0, 0, textColor, true, shadowColor);
                    graphics.pose().popMatrix();
                }
            }
        }
    }

    private static class BoopPopup {
        private final long createdAt;
        private int x;
        private int y;
        private boolean positionChosen = false;

        private BoopPopup(long createdAt) {
            this.createdAt = createdAt;
        }
    }
}
