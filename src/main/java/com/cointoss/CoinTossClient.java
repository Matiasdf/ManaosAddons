package com.cointoss;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.ChatFormatting;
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
		CoinHistory.init();
		ChatFilter.register();
		VanguardParty.register();
		RagnarockHud.register();
		// Slayer HUD (VoidgloomHud) is disabled: not registered on purpose.
		BoopNotifier.register();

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

			dispatcher.register(ClientCommands.literal("cointest")
					.executes(context -> {
						context.getSource().sendFeedback(Component.literal(
								"§eUso: §f/cointest edrag epic [win|loss] §7| §f/cointest edrag legendary [win|loss] §7| §f/cointest win"));
						return 1;
					})
					.then(ClientCommands.literal("win")
							.executes(context -> {
								Component msg = ChatFilter.buildTestMessage(true, "Necron's Handle", ChatFormatting.GOLD, false);
								ChatFilter.sendTestMessage(msg);
								context.getSource().sendFeedback(Component.literal("§a[Test] Enviado win de prueba (Necron's Handle)."));
								return 1;
							}))
					.then(ClientCommands.literal("edrag")
							.then(ClientCommands.literal("epic")
									.executes(context -> triggerEdragTest(context.getSource(), true, true))
									.then(ClientCommands.literal("win")
											.executes(context -> triggerEdragTest(context.getSource(), true, true)))
									.then(ClientCommands.literal("loss")
											.executes(context -> triggerEdragTest(context.getSource(), true, false))))
							.then(ClientCommands.literal("legendary")
									.executes(context -> triggerEdragTest(context.getSource(), false, true))
									.then(ClientCommands.literal("win")
											.executes(context -> triggerEdragTest(context.getSource(), false, true)))
									.then(ClientCommands.literal("loss")
											.executes(context -> triggerEdragTest(context.getSource(), false, false))))));
		});
	}

	private static int triggerEdragTest(net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource source, boolean epic, boolean win) {
		ChatFormatting color = epic ? ChatFormatting.DARK_PURPLE : ChatFormatting.GOLD;
		String label = epic ? "Epic Ender Dragon" : "Legendary Ender Dragon";
		Component msg = ChatFilter.buildTestMessage(win, "Ender Dragon", color, true);
		String detected = ChatFilter.extractItemName(msg.getString(), win ? "JACKPOT!" : "WOMP WOMP!", msg);
		source.sendFeedback(Component.literal("§7[Test] Esperado: ")
				.append(Component.literal(label).withStyle(color))
				.append(Component.literal(" §7| Detectado: "))
				.append(Component.literal(detected).withStyle(color)));
		ChatFilter.sendTestMessage(msg);
		return 1;
	}

	private static int openMenu(Minecraft client) {
		if (client == null) return 0;
		client.execute(() -> client.setScreenAndShow(new ManaosMenuScreen(null)));
		return 1;
	}

	private static int openHistory(Minecraft client) {
		if (client == null) return 0;
		client.execute(() -> client.setScreenAndShow(new ManaosMenuScreen(null, 2)));
		return 1;
	}
}