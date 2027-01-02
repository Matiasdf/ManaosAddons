package com.cointoss;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Client-only mod. It never sends a packet: it only reads the chat message that
 * the server already sent, cancels it locally and draws a HUD animation.
 */
public final class CoinTossClient implements ClientModInitializer {
	public static final String MOD_ID = "cointoss";

	@Override
	public void onInitializeClient() {
		Config.init();
		EmojiRegistry.init();
		Waypoints.init();
		BlockChanger.init();
		CoinHistory.init();
		DragonProfitTracker.init();
		ChatFilter.register();
		ClientTickEvents.END_CLIENT_TICK.register(DragonProfitTracker::onClientTick);
		ClientTickEvents.END_CLIENT_TICK.register(Waypoints::onClientTick);
		ClientTickEvents.END_CLIENT_TICK.register(BlockChanger::onClientTick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> Waypoints.resetRuntime());
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> Waypoints.renderWorld());
		GummyPolarBear.register();
		VanguardParty.register();
		RagnarockHud.register();
		BoopNotifier.register();
		DragonProfitHud.register();
		WaypointHud.register();

		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				Identifier.fromNamespaceAndPath(MOD_ID, "coin_flip"),
				CoinFlipOverlay.INSTANCE
		);
		FemmeSoule.register();

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			dispatcher.register(ClientCommands.literal("coinstop").executes(context -> {
				ChatFilter.clearPending();
				CoinFlipOverlay.INSTANCE.stopAll();
				context.getSource().sendFeedback(Component.literal(I18n.stopped()));
				return 1;
			}));

			dispatcher.register(ClientCommands.literal("ma").executes(context -> openMenu(context.getSource().getClient())));
			dispatcher.register(ClientCommands.literal("manaosaddons").executes(context -> openMenu(context.getSource().getClient())));
			dispatcher.register(ClientCommands.literal("coinhistorial").executes(context -> openHistory(context.getSource().getClient())));
			dispatcher.register(ClientCommands.literal("mawp").executes(context -> openMenuTab(context.getSource().getClient(), 11)));
			dispatcher.register(ClientCommands.literal("mabc").executes(context -> openMenuTab(context.getSource().getClient(), 12)));
			dispatcher.register(ClientCommands.literal("mablock").executes(context -> openMenuTab(context.getSource().getClient(), 12)));
			dispatcher.register(ClientCommands.literal("mablockchange").executes(context -> openMenuTab(context.getSource().getClient(), 12)));
		});
	}

	private static int openMenu(Minecraft client) {
		return openMenuTab(client, -1);
	}

	private static int openMenuTab(Minecraft client, int tab) {
		if (client == null) return 0;
		client.execute(() -> client.setScreenAndShow(tab < 0
				? new ManaosMenuScreen(null)
				: new ManaosMenuScreen(null, tab)));
		return 1;
	}

	private static int openHistory(Minecraft client) {
		return openMenuTab(client, 2);
	}
}