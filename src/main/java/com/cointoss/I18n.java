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
	public static String tabVanguard() { return tr("Mineshaft", "Mineshaft"); }
	public static String tabRagnarock() { return tr("Ragnarock", "Ragnarock"); }
	public static String tabHud() { return tr("HUD", "HUD"); }
	public static String tabDragonProfit() { return "Dragon Profit Tracker"; }
	public static String tabInfo() { return tr("Info", "Info"); }
	public static String tabLanguage() { return tr("Idioma", "Language"); }

	public static String titleCoin() { return tr("Moneda 50/50", "50/50 Coin"); }
	public static String titleItems() { return tr("Drops del 50/50", "50/50 Drops"); }
	public static String titleHistory() { return tr("Historial", "History"); }
	public static String titleVanguard() { return tr("Mineshaft", "Mineshaft"); }
	public static String titleRagnarock() { return tr("Ragnarock", "Ragnarock"); }
	public static String titleHud() { return tr("HUD", "HUD"); }
	public static String titleDragonProfit() { return "Dragon Profit Tracker"; }
	public static String titleInfo() { return tr("Info", "Info"); }
	public static String titleLanguage() { return tr("Idioma", "Language"); }

	public static String subCoin() { return tr("Opciones de la moneda 50/50", "50/50 coin options"); }
	public static String subItems() { return tr("Elige qué drops activan la animación", "Choose which drops trigger the animation"); }
	public static String subHistory() { return tr("Duplicados y borrados por item", "Duplicated and deleted per item"); }
	public static String subVanguard() { return tr("Detecta la entrada al Mineshaft e invita a los que escriben !inv", "Detects Mineshaft entry and invites those who type !inv"); }
	public static String subRagnarock() { return tr("HUD y textos de la habilidad Ragnarock", "Ragnarock ability HUD and texts"); }
	public static String subHud() { return tr("Ajustes visuales del HUD", "HUD visual settings"); }
	public static String subDragonProfit() { return tr("Drops de dragón duplicados y borrados", "Dragon drops duplicated and deleted"); }
	public static String subInfo() { return tr("Comandos y archivos", "Commands and files"); }
	public static String subLanguage() { return tr("Cambia el idioma de todo el mod", "Change the language of the whole mod"); }

	// Coin tab
	public static String modEnabled() { return tr("50/50 activado", "50/50 enabled"); }
	public static String modEnabledDesc() { return tr("Activa o desactiva la animación del 50/50", "Enables or disables the 50/50 animation"); }
	public static String femmeSoule() { return "Femme Soule Mode"; }
	public static String femmeSouleDesc() { return tr("me obligaron a hacer esta setting", "they forced me to make this setting"); }
	public static String femmeVolume() { return tr("Volumen Femme Soule", "Femme Soule volume"); }
	public static String femmeVolumeDesc() { return tr("Volumen del sonido de Femme Soule", "Volume for the Femme Soule sound"); }
	public static String femmePlay() { return tr("Play", "Play"); }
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
	public static String noSearchResults() { return tr("Sin resultados", "No results"); }

	// Boop
	public static String boopNotifier() { return tr("Boop notifier", "Boop notifier"); }
	public static String boopNotifierDesc() { return tr("Muestra imagen y sonido al recibir /boop", "Shows image and sound when receiving /boop"); }
	public static String boopVolume() { return tr("Volumen Boop", "Boop volume"); }
	public static String boopVolumeDesc() { return tr("Volumen propio del sonido de boop", "Own volume for the boop sound"); }

	// Hud
	public static String hudHeldItemThirdPerson() { return tr("Objeto en mano en F5", "Held item in F5"); }
	public static String hudHeldItemThirdPersonDesc() {
		return tr("Muestra lo que sostienes como en primera persona estando en tercera persona",
				"Shows what you hold like in first person while in third person");
	}
	// Mineshaft / Vanguard
	public static String mineshaftHudEnabled() { return tr("HUD de cooldown (30s)", "Cooldown HUD (30s)"); }
	public static String mineshaftHudEnabledDesc() { return tr("Muestra un texto movible/redimensionable de 30 segundos tras entrar al Mineshaft", "Shows a movable/resizable 30-second text HUD after entering the Mineshaft"); }
	public static String vanguardEnabled() { return tr("Vanguard Party", "Vanguard Party"); }
	public static String vanguardEnabledDesc() { return tr("Aviso en guild e invitaciones automáticas", "Guild announcement and automatic invites"); }
	public static String vanguardMessage() {
		return tr("gc ¡UN VANGUARD! Para que te invite escribe !inv :D",
				"gc ¡UN VANGUARD! To get invited type !inv :D");
	}
	public static String vanguardPlayers() { return tr("Jugadores a invitar", "Players to invite"); }
	public static String vanguardPlayersDesc() { return tr("Cantidad máxima de personas invitadas por vanguard (1-3)", "Max people invited per vanguard (1-3)"); }
	public static String bridgeBot() { return tr("Bot puente", "Bridge bot"); }
	public static String bridgeBotDesc() { return tr("Nombre del bot que reenvía los mensajes de la guild", "Name of the bot that relays guild messages"); }
	public static String mineshaftCooldown(double seconds) { return tr("Mineshaft: ", "Mineshaft: ") + String.format(java.util.Locale.ROOT, "%.1fs", Math.max(0.0, seconds)); }
	public static String mineshaftDragTitle() { return tr("Arrastrar HUD de Mineshaft", "Drag Mineshaft HUD"); }
	public static String mineshaftDragHint() { return tr("Arrastra el HUD. Rueda del mouse o +/-: tamaño", "Drag the HUD. Mouse wheel or +/-: size"); }
	public static String mineshaftDragHud() { return tr("Mover/redimensionar HUD", "Move/resize HUD"); }

	// Ragnarock
	public static String ragEnabled() { return tr("Ragnarock", "Ragnarock"); }
	public static String ragEnabledDesc() { return tr("Muestra un HUD de daño/casting/cooldown y texto al castear", "Shows a damage/casting/cooldown HUD and text when casting"); }
	public static String ragCountdownMode() { return tr("Conteo de casting", "Casting countdown"); }
	public static String ragCountdownModeDesc() {
		return tr("Elige cuando empieza el conteo de casting de Ragnarock",
				"Choose when the Ragnarock casting countdown starts");
	}
	public static String ragCountdownFirst3() {
		return tr("Iniciar conteo a partir del CASTING IN 3s", "Start countdown from CASTING IN 3s");
	}
	public static String ragCountdownOne() {
		return tr("Iniciar conteo a partir del CASTING IN 1s", "Start countdown from CASTING IN 1s");
	}
	public static String ragCountdownEach() {
		return tr("Iniciar conteo a partir de cada segundo", "Start countdown every second");
	}
	public static String ragText() { return tr("Texto", "Text"); }
	public static String ragColorHint() {
		return es() ? "(puedes usar & &cC&6O&eL&aO&bR&dE&5S&e!&r)" : "(you can use & &cC&6O&eL&aO&bR&dS&e!&r)";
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
	public static String ragShowBuffDesc() { return tr("Muestra cuánto queda de daño incrementado", "Shows remaining increased damage time"); }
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
	public static String ragMuteDefault() { return tr("silenciar sonido de ragnarock default", "mute default ragnarock sound"); }
	public static String ragMuteDefaultDesc() { return tr("Silencia el aullido de lobo por defecto", "Mutes the default wolf howl"); }
	public static String ragBuff(double seconds) { return tr("Daño: ", "Damage: ") + String.format(java.util.Locale.ROOT, "%.1fs", Math.max(0.0, seconds)); }
	public static String ragCooldown(double seconds) { return tr("Cooldown: ", "Cooldown: ") + String.format(java.util.Locale.ROOT, "%.1fs", Math.max(0.0, seconds)); }
	public static String ragCasting(int seconds) { return ragCasting((double) Math.max(0, seconds)); }
	/** Casting countdown formatted like damage/cooldown: {@code Casting: 3.0s}, {@code 2.9s}, ... */
	public static String ragCasting(double seconds) {
		return tr("Casting: ", "Casting: ")
				+ String.format(java.util.Locale.ROOT, "%.1fs", Math.max(0.0, seconds));
	}
	/**
	 * First-3s casting countdown: whole seconds {@code 3}, {@code 2}, then
	 * tenths from 1 ({@code 1}, {@code 0.9}, {@code 0.8}, ...).
	 */
	public static String ragCastingWholeThenTenths(double seconds) {
		double rem = Math.max(0.0, seconds);
		if (rem > 1.0) {
			int whole = (int) Math.ceil(rem - 1e-6);
			return tr("Casting: ", "Casting: ") + whole + "s";
		}
		int tenths = (int) Math.ceil(rem * 10.0 - 1e-6);
		if (tenths < 0) tenths = 0;
		String value = (tenths % 10 == 0)
				? Integer.toString(tenths / 10)
				: String.format(java.util.Locale.ROOT, "%d.%d", tenths / 10, tenths % 10);
		return tr("Casting: ", "Casting: ") + value + "s";
	}
	public static String ragCancelled() { return "CANCELLED"; }

	// Dragon Profit Tracker
	public static String dragonArchfiendHelmet() { return "Archfiend Helmet"; }
	public static String dragonArchfiendHelmetDesc() {
		return tr("ON: duplicados/borrados por chat. OFF: objetos obtenidos en el inventario.",
				"ON: chat duplicated/deleted drops. OFF: items obtained in inventory.");
	}
	public static String dragonTypesNone() { return tr("Sin dragones invocados todavía", "No summoned dragons yet"); }
	public static String dragonTypesLabel() { return tr("Dragones invocados: ", "Dragons summoned: "); }
	public static String dragonHudEnabled() { return tr("HUD en pantalla", "On-screen HUD"); }
	public static String dragonHudEnabledDesc() {
		return tr("Muestra el Dragon Profit Tracker como HUD movible y redimensionable",
				"Shows the Dragon Profit Tracker as a movable and resizable HUD");
	}
	public static String dragonDragHud() { return tr("Mover/redimensionar HUD", "Move/resize HUD"); }
	public static String dragonDragTitle() { return tr("Arrastrar Dragon Profit Tracker", "Drag Dragon Profit Tracker"); }
	public static String dragonDragHint() { return tr("Arrastra el HUD. Rueda del mouse o +/-: tamaño", "Drag the HUD. Mouse wheel or +/-: size"); }
	public static String dragonClear() { return tr("Borrar historial", "Clear history"); }
	public static String dragonClearTitle() { return tr("¿Borrar historial de dragones?", "Clear dragon history?"); }
	public static String dragonClearBody(boolean sessionScope) {
		return sessionScope
				? tr("Se borrarán los drops de dragón de esta sesión.", "Dragon drops from this session will be deleted.")
				: tr("Se borrará el historial total de drops de dragón.", "The total dragon drop history will be deleted.");
	}
	public static String dragonNoEntries() { return tr("Sin drops de dragón todavía", "No dragon drops yet"); }
	public static String dragonDowns(int count) {
		return tr("Dragones: " + count, "Dragons: " + count);
	}
	public static String dragonMore(int count) {
		return tr("+" + count + " más...", "+" + count + " more...");
	}

	// Info
	public static String infoMenu() { return tr("Menú", "Menu"); }
	public static String infoStop() { return tr("Parar Efectos", "Stop Effects"); }
	public static String infoHistory() { return tr("Historial", "History"); }
	public static String infoConfig() { return tr("Config", "Config"); }

	// History
	public static String session() { return tr("Sesión", "Session"); }
	public static String total() { return tr("Total", "Total"); }
	public static String confirm() { return tr("Confirmar", "Confirm"); }
	public static String sinceOpened() { return tr("Desde que abriste el juego", "Since you opened the game"); }
	public static String allSaved() { return tr("Todos los gambleos guardados", "All saved gambles"); }
	public static String noResultsSession() { return tr("Sin resultados en esta sesión", "No results in this session"); }
	public static String noResultsTotal() { return tr("Sin resultados todavía", "No results yet"); }
	public static String clickToCopy() { return tr("Clickea un item para copiar!", "Click an item to copy!"); }
	public static String historySearchHint() { return tr("Buscar item...", "Search item..."); }
	public static String savedAutomatically() { return tr("Los 50/50 se guardan aquí solos", "50/50 results are saved automatically"); }
	public static String duplicated() { return tr("Duplicado", "Duplicated"); }
	public static String deleted() { return tr("Borrado", "Deleted"); }
	public static String deleteAll() { return tr("BORRAR TODO", "DELETE ALL"); }
	public static String sure() { return tr("Seguro?", "Sure?"); }
	public static String yes() { return tr("Sí", "Yes"); }
	public static String no() { return "No"; }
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
	public static String addItem() { return tr("¿Añadir un item?", "Add one item?"); }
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
	public static String removeOneItem() { return tr("¿Quitar un item?", "Remove one item?"); }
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
	public static String on() { return "ON"; }
	public static String off() { return "OFF"; }

	// Waypoints
	public static String tabWaypoints() { return "Waypoints"; }
	public static String titleWaypoints() { return "Waypoints"; }
	public static String subWaypoints() {
		return tr("Waypoints por isla con círculo, pilar y acciones al entrar",
				"Per-island waypoints with circle, pillar and entry actions");
	}
	public static String infoWaypoints() { return "Waypoints"; }
	public static String infoWaypointsFile() { return tr("Archivo de waypoints", "Waypoints file"); }
	public static String wpCurrentIsland(String island) {
		return tr("Isla actual: ", "Current island: ") + (island == null || island.isBlank() ? wpUnknownIsland() : island);
	}
	public static String wpUnknownIsland() { return tr("Desconocida", "Unknown"); }
	public static String wpNewTitle() { return tr("Crear waypoint", "Create waypoint"); }
	public static String wpNewDesc() {
		return tr("Crea uno en tu posición actual o escribe coordenadas manuales",
				"Create one at your current position or type manual coordinates");
	}
	public static String wpCreateHere() { return tr("Nuevo waypoint", "New waypoint"); }
	public static String wpCreate() { return tr("Crear", "Create"); }
	public static String wpInvalidCoords() { return tr("Coordenadas inválidas", "Invalid coordinates"); }
	public static String wpNoPlayer() { return tr("No se pudo leer tu posición", "Could not read your position"); }
	public static String wpEmpty() { return tr("Aún no hay waypoints", "No waypoints yet"); }
	public static String wpEmptyHint() { return tr("Crea uno arriba para empezar", "Create one above to get started"); }
	public static String wpName() { return tr("Nombre", "Name"); }
	public static String wpShowCircle() { return tr("Círculo", "Circle"); }
	public static String wpShowCircleDesc() {
		return tr("Muestra el círculo del área en el suelo", "Show the area circle on the ground");
	}
	public static String wpShowPillar() { return tr("Pilar", "Pillar"); }
	public static String wpShowPillarDesc() {
		return tr("Muestra un pilar vertical del color elegido", "Show a vertical pillar in the chosen color");
	}
	public static String wpSize() { return tr("Tamaño (radio)", "Size (radius)"); }
	public static String wpSizeDesc() {
		return tr("1 = 1 bloque de radio. Pasos de 0.5", "1 = 1 block radius. 0.5 steps");
	}
	public static String wpPillarHeight() { return tr("Altura del pilar", "Pillar height"); }
	public static String wpPillarHeightDesc() {
		return tr("Altura en bloques del pilar del waypoint", "Waypoint pillar height in blocks");
	}
	public static String wpHue() { return tr("Color (tono)", "Color (hue)"); }
	public static String wpHueDesc() {
		return tr("Desliza sobre el arcoíris para elegir el color", "Slide over the rainbow to choose the color");
	}
	public static String wpOpacity() { return tr("Opacidad", "Opacity"); }
	public static String wpOpacityDesc() {
		return tr("Opacidad del círculo y del pilar", "Opacity of the circle and pillar");
	}
	public static String wpCooldown() { return tr("Cooldown (s)", "Cooldown (s)"); }
	public static String wpCooldownDesc() {
		return tr("Segundos mínimos entre activaciones al entrar", "Minimum seconds between entry triggers");
	}
	public static String wpSendParty() { return tr("Enviar /pc al entrar", "Send /pc on entry"); }
	public static String wpSendPartyDesc() {
		return tr("Envía el mensaje a la party al entrar al área", "Sends the message to party chat when entering the area");
	}
	public static String wpShowNote() { return tr("Nota en pantalla", "On-screen note"); }
	public static String wpShowNoteDesc() {
		return tr("Muestra el mensaje fijo en el HUD mientras estás dentro",
				"Shows the fixed message on the HUD while you are inside");
	}
	public static String wpMessage() { return tr("Mensaje", "Message"); }
	public static String wpMessageDesc() {
		return tr("Texto para /pc y para la nota en pantalla", "Text for /pc and the on-screen note");
	}
	public static String wpDefaultMessage() {
		return tr("¡Llegué al waypoint!", "Reached the waypoint!");
	}
	public static String wpDelete() { return tr("Borrar", "Delete"); }

	// Command feedback
	public static String stopped() {
		return tr("ManaosAddons: efectos detenidos (el mod sigue activo).",
				"ManaosAddons: effects stopped (mod still active).");
	}
}
