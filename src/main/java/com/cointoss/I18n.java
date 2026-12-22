package com.cointoss;

/** Small ES/EN dictionary for every mod-owned text (menu, commands, toasts, copy format). */
public final class I18n {
	private I18n() {}

	public static boolean es() {
		return !"en".equalsIgnoreCase(Config.language);
	}

	public static String tr(String es, String en) {
		return es() ? es : en;
	}

	// Sidebar / tabs
	public static String tabCoin() { return tr("50/50", "50/50"); }
	public static String tabItems() { return tr("Drops", "Drops"); }
	public static String tabHistory() { return tr("Historial", "History"); }
	public static String tabVanguard() { return tr("Vanguard", "Vanguard"); }
	public static String tabRagnarock() { return tr("Ragnarock", "Ragnarock"); }
	public static String tabVoidgloom() { return tr("Slayer", "Slayer"); }
	public static String tabBoop() { return tr("Boop", "Boop"); }
	public static String tabInfo() { return tr("Info", "Info"); }
	public static String tabLanguage() { return tr("Idioma", "Language"); }

	public static String titleCoin() { return tr("Moneda 50/50", "50/50 Coin"); }
	public static String titleItems() { return tr("Drops del 50/50", "50/50 Drops"); }
	public static String titleHistory() { return tr("Historial", "History"); }
	public static String titleVanguard() { return tr("Vanguard Party", "Vanguard Party"); }
	public static String titleRagnarock() { return tr("Ragnarock", "Ragnarock"); }
	public static String titleVoidgloom() { return tr("Slayer Boss", "Slayer Boss"); }
	public static String titleBoop() { return tr("Boop", "Boop"); }
	public static String titleInfo() { return tr("Info", "Info"); }
	public static String titleLanguage() { return tr("Idioma", "Language"); }

	public static String subCoin() { return tr("Opciones de la moneda 50/50", "50/50 coin options"); }
	public static String subItems() { return tr("Elige qué drops activan la animación", "Choose which drops trigger the animation"); }
	public static String subHistory() { return tr("Duplicados y borrados por item", "Duplicated and deleted per item"); }
	public static String subVanguard() { return tr("Detecta la entrada al mineshaft con FAIR_1 en la scoreboard e invita a los que dicen 'inv' o 'yo'", "Detects mineshaft entry with FAIR_1 on the scoreboard and invites those who say 'inv' or 'me'"); }
	public static String subRagnarock() { return tr("HUD y textos de la habilidad Ragnarock", "Ragnarock ability HUD and texts"); }
	public static String subVoidgloom() { return tr("HUD con la vida y los golpes de tu Slayer Boss (todos los slayers)", "HUD with your Slayer Boss HP and hits (all slayers)"); }
	public static String subBoop() { return tr("Tarjeta y sonido de boop", "Boop card and sound"); }
	public static String subInfo() { return tr("Comandos y archivos", "Commands and files"); }
	public static String subLanguage() { return tr("Cambia el idioma de todo el mod", "Change the language of the whole mod"); }

	// Coin tab
	public static String modEnabled() { return tr("Mod activado", "Mod enabled"); }
	public static String modEnabledDesc() { return tr("Activa o desactiva el mod", "Enable or disable the mod"); }
	public static String partyAnnounce() { return tr("Anunciar en party", "Announce in party"); }
	public static String partyAnnounceDesc() { return tr("Envía /pc con el resultado del 50/50", "Sends /pc with the 50/50 result"); }
	public static String guildAnnounce() { return tr("Anunciar en guild", "Announce in guild"); }
	public static String guildAnnounceDesc() { return tr("Envía /gc 1s después del /pc", "Sends /gc 1s after /pc"); }
	public static String coinVolume() { return tr("Volumen Moneda", "Coin volume"); }
	public static String coinVolumeDesc() { return tr("Volumen propio, separado de Minecraft", "Own volume, separate from Minecraft"); }

	// Items/drops tab
	public static String selectAll() { return tr("Activar todo", "Enable all"); }
	public static String deselectAll() { return tr("Desactivar todo", "Disable all"); }
	public static String enabledCount(int on, int total) { return tr("Activos: " + on + "/" + total, "Enabled: " + on + "/" + total); }
	public static String clickToToggle() { return tr("Click para activar/desactivar", "Click to toggle"); }
	public static String searchHint() { return tr("Buscar drop...", "Search drop..."); }
	public static String searchResults(int from, int to, int total) { return (total <= 0 ? "0/0" : (from + 1) + "-" + to + "/" + total); }
	public static String noSearchResults() { return tr("Sin resultados", "No results"); }

	// Boop
	public static String boopNotifier() { return tr("Boop notifier", "Boop notifier"); }
	public static String boopNotifierDesc() { return tr("Muestra imagen y sonido al recibir /boop", "Shows image and sound when receiving /boop"); }
	public static String boopVolume() { return tr("Volumen Boop", "Boop volume"); }
	public static String boopVolumeDesc() { return tr("Volumen propio del sonido de boop", "Own volume for the boop sound"); }

	// Vanguard
	public static String vanguardEnabled() { return tr("Vanguard Party", "Vanguard Party"); }
	public static String vanguardEnabledDesc() { return tr("Aviso en guild e invitaciones automáticas", "Guild announcement and automatic invites"); }
	public static String vanguardMessage() {
		return tr("gc ¡UN VANGUARD! Para que te invite escribe 'inv' o 'yo' :D",
				"gc ¡UN VANGUARD! To get invited type 'inv' or 'me' :D");
	}
	public static String vanguardPlayers() { return tr("Jugadores a invitar", "Players to invite"); }
	public static String vanguardPlayersDesc() { return tr("Cantidad máxima de personas invitadas por vanguard (1-3)", "Max people invited per vanguard (1-3)"); }

	// Ragnarock
	public static String ragEnabled() { return tr("Ragnarock", "Ragnarock"); }
	public static String ragEnabledDesc() { return tr("Muestra el HUD de daño/cooldown y el texto al lanzar la habilidad (sonido de lobo)", "Shows the damage/cooldown HUD and text when the ability is cast (wolf sound)"); }
	public static String ragText() { return tr("Texto", "Text"); }
	public static String ragColorHint() {
		return es() ? "(puedes usar &&cC&6O&eL&aO&bR&dE&5S&e!&r)" : "(you can use &&cC&6O&eL&aO&bR&dS&e!&r)";
	}
	public static String ragTextDuration() { return tr("Duración texto (s)", "Text duration (s)"); }
	public static String ragMageEnabled() { return tr("Mage en Dungeons", "Mage in Dungeons"); }
	public static String ragMageEnabledDesc() { return tr("Reduce el cooldown según tu nivel de Mage", "Reduces the cooldown based on your Mage level"); }
	public static String ragMageLevel() { return tr("Nivel de Mage", "Mage Level"); }
	public static String ragMageLevelDesc() { return tr("Nivel 1-50 (solo aplica con Mage activado)", "Level 1-50 (only applies when Mage is enabled)"); }
	public static String ragVolume() { return tr("Volumen Ragnarock", "Ragnarock volume"); }
	public static String ragVolumeDesc() { return tr("Volumen propio para el sonido de Ragnarock", "Own volume for the Ragnarock sound"); }
	public static String ragSound() { return tr("Sonido", "Sound"); }
	public static String ragPlay() { return tr("Play", "Play"); }
	public static String ragShowBuff() { return tr("Conteo de daño (10s)", "Damage countdown (10s)"); }
	public static String ragShowBuffDesc() { return tr("Muestra cuánto queda de daño incrementado (10s fijos)", "Shows remaining increased damage time (fixed 10s)"); }
	public static String ragShowCooldown() { return tr("Mostrar cooldown", "Show cooldown"); }
	public static String ragCooldownDesc() { return tr("Muestra el cooldown restante (20s, o menos con Mage)", "Shows remaining cooldown (20s, or less with Mage)"); }
	public static String ragDragHud() { return tr("Arrastrar HUD", "Drag HUD"); }
	public static String ragDragText() { return tr("Arrastrar texto", "Drag text"); }
	public static String ragDragTitle() { return tr("Arrastrar HUD de Ragnarock", "Drag Ragnarock HUD"); }
	public static String ragDragTextTitle() { return tr("Arrastrar texto de Ragnarock", "Drag Ragnarock text"); }
	public static String ragDragHint() { return tr("Arrastra el HUD. Rueda del mouse o +/-: tamaño", "Drag the HUD. Mouse wheel or +/-: size"); }
	public static String ragDragTextHint() { return tr("Arrastra el texto. Rueda del mouse o +/-: tamaño", "Drag the text. Mouse wheel or +/-: size"); }
	public static String ragDragSize(double scale) { return tr("Tamaño: ", "Size: ") + Math.round(scale * 100.0) + "%"; }
	public static String ragDragSave() { return tr("Guardar posición", "Save position"); }
	public static String ragBuff(double seconds) { return tr("Daño: ", "Damage: ") + String.format(java.util.Locale.ROOT, "%.1fs", Math.max(0.0, seconds)); }
	public static String ragCooldown(double seconds) { return tr("Cooldown: ", "Cooldown: ") + String.format(java.util.Locale.ROOT, "%.1fs", Math.max(0.0, seconds)); }

	// Slayer Boss HUD (config keys keep the historical "voidgloom" prefix)
	public static String voidgloomEnabled() { return tr("HUD de Slayer", "Slayer HUD"); }
	public static String voidgloomEnabledDesc() { return tr("Detecta el spawn y las nametags de tu Slayer Boss (todos los slayers)", "Detects your Slayer Boss spawn and nametags (all slayers)"); }
	public static String voidgloomScale() { return tr("Escala del HUD", "HUD scale"); }
	public static String voidgloomScaleDesc() { return tr("Tamaño del HUD (40% - 400%)", "HUD size (40% - 400%)"); }
	public static String voidgloomDragHud() { return tr("Arrastrar HUD", "Drag HUD"); }
	public static String voidgloomDragTitle() { return tr("Arrastrar HUD de Slayer", "Drag Slayer HUD"); }
	public static String voidgloomDragHint() { return tr("Arrastra el HUD. Rueda del mouse o +/-: tamaño", "Drag the HUD. Mouse wheel or +/-: size"); }
	public static String voidgloomHp(long current, long max) {
		return "HP: " + String.format(java.util.Locale.ROOT, "%,d", Math.max(0L, current))
				+ "/" + String.format(java.util.Locale.ROOT, "%,d", Math.max(0L, max));
	}
	public static String voidgloomHits(int hits) {
		return tr("Golpes: ", "Hits: ") + Math.max(0, hits);
	}

	// Info
	public static String infoMenu() { return tr("Menú", "Menu"); }
	public static String infoStop() { return tr("Stop efectos", "Stop effects"); }
	public static String infoHistory() { return tr("Historial", "History"); }
	public static String infoConfig() { return tr("Config", "Config"); }

	// History
	public static String session() { return tr("Sesión", "Session"); }
	public static String total() { return tr("Total", "Total"); }
	public static String pendingReview() { return tr("Revisar", "Review"); }
	public static String dragonPendingTitle() { return tr("Ender Dragon detectado", "Ender Dragon detected"); }
	public static String dragonPendingBody() { return tr("El mod no puede adivinar la rareza de el Ender Dragon, por favor, selecciona su rareza para que se guarde correctamente en la parte de Total.", "The mod can't detect Ender Dragon rarity. Please select its rarity so it is saved correctly in Total."); }
	public static String dragonRarityEpic() { return tr("EPICO", "EPIC"); }
	public static String dragonRarityLegendary() { return tr("LEGENDARIO", "LEGENDARY"); }
	public static String confirm() { return tr("Confirmar", "Confirm"); }
	public static String pendingCount(int n) { return tr("Pendientes: " + n, "Pending: " + n); }
	public static String dragonHow() { return tr("Elige rareza y confirma. Se guardará en Total.", "Choose rarity and confirm. It will be saved in Total."); }
	public static String sinceOpened() { return tr("Desde que abriste el juego", "Since you opened the game"); }
	public static String allSaved() { return tr("Todos los gambleos guardados", "All saved gambles"); }
	public static String noResultsSession() { return tr("Sin resultados en esta sesión", "No results in this session"); }
	public static String noResultsTotal() { return tr("Sin resultados todavía", "No results yet"); }
	public static String clickToCopy() { return tr("Click para copiar!", "Click to copy!"); }
	public static String savedAutomatically() { return tr("Los 50/50 se guardan aquí solos", "50/50 results are saved automatically"); }
	public static String duplicated() { return tr("Duplicado", "Duplicated"); }
	public static String deleted() { return tr("Borrado", "Deleted"); }
	public static String deleteAll() { return tr("BORRAR TODO", "DELETE ALL"); }
	public static String sure() { return tr("Seguro?", "Sure?"); }
	public static String yes() { return tr("Sí", "Yes"); }
	public static String no() { return tr("No", "No"); }
	public static String holdShiftIgnoreWarning() { return es() ? "Mantén Shift para ignorar la advertencia" : "Hold Shift to ignore the warning"; }
	public static String deleteItem() { return tr("Borrar este item?", "Delete this item?"); }
	public static String deleteItemBody(boolean sessionScope) {
		return sessionScope
				? tr("Se eliminará del historial de sesión.", "It will be removed from session history.")
				: tr("Se eliminará del historial total.", "It will be removed from total history.");
	}
	public static String clearHistoryTitle() { return tr("Limpiar historial?", "Clear history?"); }
	public static String clearHistoryBody(boolean sessionScope) {
		return sessionScope
				? tr("Se borrarán los items de esta sesión.", "Items from this session will be deleted.")
				: tr("Se borrarán los items de total.", "Items from total history will be deleted.");
	}
	public static String copied() { return tr("Copiado", "Copied"); }
		public static String addItem() { return tr("Añadir un item?", "Add one item?"); }
	public static String addDupBody(boolean sessionScope) {
		return sessionScope
				? tr("CUIDADO, esto va a añadir 1 DUPLICADO en la sesión.", "WARNING, this will add 1 DUPLICATED in session history.")
				: tr("CUIDADO, esto va a añadir 1 DUPLICADO al total.", "WARNING, this will add 1 DUPLICATED to total history.");
	}
	public static String addDelBody(boolean sessionScope) {
		return sessionScope
				? tr("CUIDADO, esto va a añadir 1 BORRADO en la sesión.", "WARNING, this will add 1 DELETED in session history.")
				: tr("CUIDADO, esto va a añadir 1 BORRADO al total.", "WARNING, this will add 1 DELETED to total history.");
	}
	public static String removeOneItem() { return tr("Quitar un item?", "Remove one item?"); }
	public static String removeDupBody(boolean sessionScope) {
		return sessionScope
				? tr("CUIDADO, esto va a quitar 1 DUPLICADO de la sesión.", "WARNING, this will remove 1 DUPLICATED from session history.")
				: tr("CUIDADO, esto va a quitar 1 DUPLICADO del total.", "WARNING, this will remove 1 DUPLICATED from total history.");
	}
	public static String removeDelBody(boolean sessionScope) {
		return sessionScope
				? tr("CUIDADO, esto va a quitar 1 BORRADO de la sesión.", "WARNING, this will remove 1 DELETED from session history.")
				: tr("CUIDADO, esto va a quitar 1 BORRADO del total.", "WARNING, this will remove 1 DELETED from total history.");
	}
// Language page
	public static String currentLanguage() { return tr("Idioma actual", "Current language"); }
	public static String languageHint() { return tr("Elige Español o English", "Choose Español or English"); }
	public static String spanish() { return "Español"; }
	public static String english() { return "English"; }
	public static String languageName() { return es() ? spanish() : english(); }

	// Overlay result words (the JACKPOT!/WOMP WOMP! markers stay as Hypixel sends them)
	public static String overlayWin() { return tr("DUPLICADO", "DOUBLED"); }
	public static String overlayLoss() { return tr("BORRADO", "DELETED"); }
	public static String itemFallback() { return tr("objeto", "item"); }
	public static String nextLabel() { return tr("Siguiente:", "Next:"); }

	// Common
	public static String close() { return tr("Cerrar", "Close"); }
	public static String on() { return tr("ON", "ON"); }
	public static String off() { return tr("OFF", "OFF"); }

	// Command feedback
	public static String stopped() {
		return tr("ManaosAddons: efectos detenidos (el mod sigue activo).",
				"ManaosAddons: effects stopped (mod still active).");
	}
}
