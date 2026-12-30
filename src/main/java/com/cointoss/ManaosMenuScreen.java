package com.cointoss;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class ManaosMenuScreen extends Screen {
	private final Screen parent;
	private final List<Rect> clicks = new ArrayList<>();
	private int tab = 0;
	private int historyPage = 0;
	private CoinHistory.Scope historyScope = CoinHistory.Scope.TOTAL;
	private boolean confirmClearHistory = false;
	private boolean confirmDragonClear = false;
	private String pendingDeleteHistoryName = null;
	private String pendingPlusDupName = null;
	private String pendingMinusDupName = null;
	private String pendingPlusDelName = null;
	private String pendingMinusDelName = null;
	private final java.util.List<String> historyRowNames = new java.util.ArrayList<>();
	private EditBox historySearchBox;
	private String historyQuery = "";
	private List<CoinHistory.Entry> cachedHistorySource;
	private String cachedHistoryQuery = null;
	private List<CoinHistory.Entry> cachedHistoryFiltered = null;
	private EditBox bridgeBotBox;
	private String copyToast = "";
	private long copyToastUntil = 0L;
	private boolean draggingCoinVolume = false;
	private boolean draggingFemmeVolume = false;
	private boolean draggingBoopVolume = false;
	private boolean draggingRagnarockVolume = false;
	private boolean draggingRagnarockMageLevel = false;
	private boolean draggingVanguardPlayers = false;
	// Scrolling
	private int sidebarScroll = 0;
	private int configScroll = 0;
	private int lastConfigMaxScroll = 0;
	private int ragContentHeight = 350;
	private int draggingBar = 0; // 0 none, 1 content, 2 sidebar
	private final ScrollGeometry contentBar = new ScrollGeometry();
	private final ScrollGeometry sidebarBar = new ScrollGeometry();
	// Drops tab
	private int dropsCat = 0;
	private int dropsGroup = 0;
	private int dropsScroll = 0;
	private EditBox dropsSearchBox;
	private String dropQuery = "";
	private final List<ItemCatalog.Item> visibleDrops = new ArrayList<>();
	private String cachedSearchQuery = null;
	private List<ItemCatalog.Item> cachedSearchResults = List.of();
	private List<ItemCatalog.Item> shownDropItems = null;
	// Ragnarock tab
	private EditBox ragTextBox;
	private EditBox ragDurationBox;
	private int ragScroll = 0;
	// Waypoints tab
	private EditBox wpXBox;
	private EditBox wpYBox;
	private EditBox wpZBox;
	private EditBox wpNameBox;
	private EditBox wpMessageBox;
	private int editingWaypointId = -1;
	private int wpBoundId = Integer.MIN_VALUE;
	private final Set<String> collapsedIslands = new HashSet<>();
	private final Map<Integer, WpAction> wpActions = new HashMap<>();
	private int nextWpAction = 2000;
	private WpAction wpDragging = null;
	private String wpError = "";

	private record WpAction(int kind, int wpId, String island) {}

	private static final int WP_COLLAPSE = 1;
	private static final int WP_CREATE_CURRENT = 2;
	private static final int WP_CREATE_MANUAL = 3;
	private static final int WP_ENABLED = 4;
	private static final int WP_EXPAND = 5;
	private static final int WP_DELETE = 6;
	private static final int WP_CIRCLE = 7;
	private static final int WP_PILLAR = 8;
	private static final int WP_PARTY = 9;
	private static final int WP_NOTE = 10;
	private static final int WP_SIZE = 11;
	private static final int WP_HEIGHT = 12;
	private static final int WP_HUE = 13;
	private static final int WP_OPACITY = 14;
	private static final int WP_COOLDOWN = 15;

	private static final int MENU_W = 580;
	private static final int MENU_H = 308;
	private static final int SIDEBAR_W = 96;
	private static final int PAD = 10;
	/** Full content width inside the main panel (header, panel border). */
	private static final int CONTENT_W = MENU_W - SIDEBAR_W - PAD * 2; // 464
	/** Right lane reserved for the content scrollbar so it never covers rows. */
	private static final int SCROLLBAR_W = 8;
	private static final int SCROLLBAR_GAP = 4;
	/** Width used by settings rows: content minus the scrollbar lane. */
	private static final int ROW_W = CONTENT_W - SCROLLBAR_W - SCROLLBAR_GAP; // 452
	private static final int SIDEBAR_SLOT_H = 24;
	private static final int SIDEBAR_SLOT_COUNT = 14; // 6 tabs + Dragon Profit Tracker + 5 reserved slots + Info + Idioma
	private static final int LINE_STEP = 11;
	private static final int KIND_NONE = 0;
	private static final int KIND_CONFIG = 1;
	private static final int KIND_DROPS = 2;
	private static final int KIND_HISTORY = 3;
	private static final int KIND_RAGNAROCK = 4;
	private static final int KIND_SIDEBAR = 5;
	private static final int RAG_MAGE_LEVEL_MIN = 1;
	private static final int RAG_MAGE_LEVEL_MAX = 50;
	private static final int ACCENT = 0xFFB06CFF;
	private static final int BG = 0xF0141417;
	private static final int BG2 = 0xFF101113;
	private static final int PANEL = 0xFF1A1C20;
	private static final int PANEL_SOFT = 0xFF17191D;
	private static final int TEXT = 0xFFEAEAEA;
	private static final int MUTED = 0xFF9A9A9A;
	private static final Identifier STAR_FULL_TEXTURE =
			Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "textures/gui/estrellallena.png");
	private static final Identifier STAR_EMPTY_TEXTURE =
			Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "textures/gui/estrellavacia.png");
	private static final int STAR_TEX_SIZE = 9;
	private static final int STAR_DRAW_SIZE = 9;
	private static final Identifier SEARCH_ICON_TEXTURE =
			Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "textures/gui/lupa.png");
	private static final int SEARCH_TEX_SIZE = 9;
	private static final int SEARCH_DRAW_SIZE = 14;

	private static final class ScrollGeometry {
		int kind = KIND_NONE;
		int x, y, w, h;
		int max;
		int value;
		int thumbY, thumbH;
		int grab;

		boolean active() {
			return kind != KIND_NONE && max > 0 && h > thumbH;
		}
	}

	public ManaosMenuScreen(Screen parent) {
		this(parent, Config.lastMenuTab);
	}

	public ManaosMenuScreen(Screen parent, int initialTab) {
		super(Component.literal("Manaos Addons"));
		this.parent = parent;
		int requestedTab = Math.max(0, Math.min(11, initialTab));
		// Tab 5 (Slayer) and tab 6 (Boop) were removed from the menu.
		this.tab = requestedTab == 5 ? 0 : (requestedTab == 6 ? 9 : requestedTab);
		this.dropsCat = Math.max(0, Config.lastDropsCat);
		this.dropsGroup = Math.max(0, Config.lastDropsGroup);
		this.dropsScroll = Math.max(0, Config.lastDropsScroll);
		if (!ItemCatalog.categories().isEmpty()) {
			this.dropsCat = Math.min(this.dropsCat, ItemCatalog.categories().size() - 1);
			List<ItemCatalog.Group> gs = ItemCatalog.categories().get(this.dropsCat).groups();
			if (!gs.isEmpty()) this.dropsGroup = Math.min(this.dropsGroup, gs.size() - 1);
			else this.dropsGroup = 0;
		}
		this.historyScope = "SESSION".equalsIgnoreCase(Config.lastHistoryScope) ? CoinHistory.Scope.SESSION : CoinHistory.Scope.TOTAL;
		this.historyPage = Math.max(0, Config.lastHistoryPage);
	}

	private void saveMenuState() {
		Config.lastMenuTab = tab;
		Config.lastDropsCat = dropsCat;
		Config.lastDropsGroup = dropsGroup;
		Config.lastDropsScroll = dropsScroll;
		Config.lastHistoryScope = (historyScope == CoinHistory.Scope.SESSION) ? "SESSION" : "TOTAL";
		Config.lastHistoryPage = historyPage;
		Config.save();
	}

	@Override
	public void removed() {
		// Save no matter how the screen is closed (ESC, button, disconnect...).
		saveMenuState();
		Waypoints.save();
		super.removed();
	}

	private record Rect(int x, int y, int w, int h, int action) {}

	private int mx() { return this.width / 2 - MENU_W / 2; }
	private int my() { return this.height / 2 - MENU_H / 2; }

	@Override
	protected void init() {
		dropsSearchBox = new EditBox(this.font, 0, 0, 156, 16, Component.literal(""));
		dropsSearchBox.setMaxLength(50);
		dropsSearchBox.setHint(Component.literal(I18n.searchHint()));
		dropsSearchBox.setResponder(value -> {
			dropQuery = value == null ? "" : value;
			dropsScroll = 0;
		});
		dropsSearchBox.setValue(dropQuery);
		dropsSearchBox.setVisible(false);
		addRenderableWidget(dropsSearchBox);

		ragTextBox = new EditBox(this.font, 0, 0, 180, 16, Component.literal(""));
		ragTextBox.setMaxLength(64);
		ragTextBox.setValue(Config.ragnarockText == null ? "" : Config.ragnarockText);
		ragTextBox.setResponder(value -> {
			Config.ragnarockText = value == null ? "" : value;
			Config.save();
		});
		ragTextBox.setVisible(false);
		addRenderableWidget(ragTextBox);

		ragDurationBox = new EditBox(this.font, 0, 0, 70, 16, Component.literal(""));
		ragDurationBox.setMaxLength(8);
		ragDurationBox.setValue(formatSeconds(Config.ragnarockTextSeconds));
		ragDurationBox.setResponder(value -> {
			double parsed = RagnarockHud.parseSeconds(value, Double.NaN);
			if (Double.isFinite(parsed) && parsed >= 0.05) {
				Config.ragnarockTextSeconds = Math.min(60.0, parsed);
				Config.save();
			}
		});
		ragDurationBox.setVisible(false);
		addRenderableWidget(ragDurationBox);

		historySearchBox = new EditBox(this.font, 0, 0, 156, 16, Component.literal(""));
		historySearchBox.setMaxLength(50);
		historySearchBox.setHint(Component.literal(I18n.historySearchHint()));
		historySearchBox.setResponder(value -> {
			historyQuery = value == null ? "" : value;
			historyPage = 0;
		});
		historySearchBox.setValue(historyQuery);
		historySearchBox.setVisible(false);
		addRenderableWidget(historySearchBox);

		bridgeBotBox = new EditBox(this.font, 0, 0, 180, 16, Component.literal(""));
		bridgeBotBox.setMaxLength(32);
		bridgeBotBox.setValue(Config.bridgeBotName == null ? "" : Config.bridgeBotName);
		bridgeBotBox.setResponder(value -> {
			Config.bridgeBotName = value == null ? "" : value.trim();
			Config.save();
		});
		bridgeBotBox.setVisible(false);
		addRenderableWidget(bridgeBotBox);

		String keepX = wpXBox != null ? wpXBox.getValue() : defaultWaypointCoord(0);
		String keepY = wpYBox != null ? wpYBox.getValue() : defaultWaypointCoord(1);
		String keepZ = wpZBox != null ? wpZBox.getValue() : defaultWaypointCoord(2);
		wpXBox = new EditBox(this.font, 0, 0, 78, 16, Component.literal("X"));
		wpXBox.setMaxLength(16);
		wpXBox.setValue(keepX);
		wpXBox.setVisible(false);
		addRenderableWidget(wpXBox);
		wpYBox = new EditBox(this.font, 0, 0, 78, 16, Component.literal("Y"));
		wpYBox.setMaxLength(16);
		wpYBox.setValue(keepY);
		wpYBox.setVisible(false);
		addRenderableWidget(wpYBox);
		wpZBox = new EditBox(this.font, 0, 0, 78, 16, Component.literal("Z"));
		wpZBox.setMaxLength(16);
		wpZBox.setValue(keepZ);
		wpZBox.setVisible(false);
		addRenderableWidget(wpZBox);

		wpNameBox = new EditBox(this.font, 0, 0, 200, 16, Component.literal(""));
		wpNameBox.setMaxLength(48);
		wpNameBox.setResponder(value -> {
			Waypoints.Waypoint w = Waypoints.byId(editingWaypointId);
			if (w != null) {
				String v = value == null ? "" : value;
				if (!v.equals(w.name)) {
					w.name = v;
					Waypoints.save();
				}
			}
		});
		wpNameBox.setVisible(false);
		addRenderableWidget(wpNameBox);

		wpMessageBox = new EditBox(this.font, 0, 0, 260, 16, Component.literal(""));
		wpMessageBox.setMaxLength(200);
		wpMessageBox.setResponder(value -> {
			Waypoints.Waypoint w = Waypoints.byId(editingWaypointId);
			if (w != null) {
				String v = value == null ? "" : value;
				if (!v.equals(w.message)) {
					w.message = v;
					Waypoints.save();
				}
			}
		});
		wpMessageBox.setVisible(false);
		addRenderableWidget(wpMessageBox);
	}

	private static String defaultWaypointCoord(int axis) {
		try {
			net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
			if (mc == null || mc.player == null) return "";
			double v = axis == 0 ? mc.player.getX() : (axis == 1 ? mc.player.getY() : mc.player.getZ());
			return formatWaypointCoord(v);
		} catch (Throwable ignored) {
			return "";
		}
	}

	private static String formatWaypointCoord(double value) {
		String s = String.format(Locale.ROOT, "%.2f", value);
		while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) {
			if (s.endsWith(".")) { s = s.substring(0, s.length() - 1); break; }
			s = s.substring(0, s.length() - 1);
		}
		return s;
	}

	private static String formatSeconds(double value) {
		String s = String.format(java.util.Locale.ROOT, "%.3f", value);
		while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) {
			if (s.endsWith(".")) { s = s.substring(0, s.length() - 1); break; }
			s = s.substring(0, s.length() - 1);
		}
		return s;
	}

	private EditBox focusedRagBox() {
		if (tab == 4 && ragTextBox != null && ragTextBox.isFocused()) return ragTextBox;
		if (tab == 4 && ragDurationBox != null && ragDurationBox.isFocused()) return ragDurationBox;
		return null;
	}

	private boolean clickEditBoxIfInside(EditBox box, MouseButtonEvent event, boolean doubled) {
		if (box == null || !box.isVisible()) return false;
		int mx = (int) event.x();
		int my = (int) event.y();
		int sx = box.getX();
		int sy = box.getY();
		if (mx >= sx && mx < sx + box.getWidth() && my >= sy && my < sy + box.getHeight()) {
			this.setFocused(box);
			box.mouseClicked(event, doubled);
			return true;
		}
		return false;
	}

	private boolean clickRagBoxIfInside(MouseButtonEvent event, boolean doubled) {
		if (tab != 4) return false;
		int mx = (int) event.x();
		int my = (int) event.y();
		for (EditBox box : new EditBox[]{ragTextBox, ragDurationBox}) {
			if (box == null || !box.isVisible()) continue;
			int sx = box.getX();
			int sy = box.getY();
			if (mx >= sx && mx < sx + box.getWidth() && my >= sy && my < sy + box.getHeight()) {
				this.setFocused(box);
				box.mouseClicked(event, doubled);
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (tab == 1 && dropsSearchBox != null && dropsSearchBox.isFocused()) {
			if (event.isEscape()) {
				if (!dropQuery.isEmpty()) {
					dropsSearchBox.setValue("");
				} else {
					this.setFocused(null);
				}
				return true;
			}
			if (dropsSearchBox.keyPressed(event)) return true;
			return true;
		}
		if (tab == 2 && historySearchBox != null && historySearchBox.isFocused()) {
			if (event.isEscape()) {
				if (!historyQuery.isEmpty()) {
					historySearchBox.setValue("");
				} else {
					this.setFocused(null);
				}
				return true;
			}
			if (historySearchBox.keyPressed(event)) return true;
			return true;
		}
		if (tab == 3 && bridgeBotBox != null && bridgeBotBox.isFocused()) {
			if (event.isEscape()) {
				this.setFocused(null);
				return true;
			}
			if (bridgeBotBox.keyPressed(event)) return true;
			return true;
		}
		if (tab == 4) {
			EditBox focused = focusedRagBox();
			if (focused != null) {
				if (event.isEscape()) {
					this.setFocused(null);
					return true;
				}
				if (focused.keyPressed(event)) return true;
				return true;
			}
		}
		if (tab == 11) {
			EditBox focused = focusedWpBox();
			if (focused != null) {
				if (event.isEscape()) {
					this.setFocused(null);
					return true;
				}
				if (focused.keyPressed(event)) return true;
				return true;
			}
		}
		return super.keyPressed(event);
	}

	private EditBox[] wpBoxes() {
		return new EditBox[]{wpXBox, wpYBox, wpZBox, wpNameBox, wpMessageBox};
	}

	private EditBox focusedWpBox() {
		if (tab != 11) return null;
		for (EditBox box : wpBoxes()) {
			if (box != null && box.isFocused()) return box;
		}
		return null;
	}

	private boolean clickWpBoxIfInside(MouseButtonEvent event, boolean doubled) {
		if (tab != 11) return false;
		int mx = (int) event.x();
		int my = (int) event.y();
		for (EditBox box : wpBoxes()) {
			if (box == null || !box.isVisible()) continue;
			int sx = box.getX();
			int sy = box.getY();
			if (mx >= sx && mx < sx + box.getWidth() && my >= sy && my < sy + box.getHeight()) {
				this.setFocused(box);
				box.mouseClicked(event, doubled);
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		int mx = (int) event.x();
		int my = (int) event.y();
		// Search field (Drops tab): click inside to focus and place the cursor.
		if (tab == 1 && dropsSearchBox != null && dropsSearchBox.isVisible()) {
			int sx = dropsSearchBox.getX();
			int sy = dropsSearchBox.getY();
			int sw = dropsSearchBox.getWidth();
			int sh = dropsSearchBox.getHeight();
			if (mx >= sx && mx < sx + sw && my >= sy && my < sy + sh) {
				this.setFocused(dropsSearchBox);
				dropsSearchBox.mouseClicked(event, doubled);
				return true;
			}
		}
		if (clickEditBoxIfInside(historySearchBox, event, doubled)) {
			return true;
		}
		if (clickEditBoxIfInside(bridgeBotBox, event, doubled)) {
			return true;
		}
		if (clickRagBoxIfInside(event, doubled)) {
			return true;
		}
		if (clickWpBoxIfInside(event, doubled)) {
			return true;
		}
		if (dropsSearchBox != null && dropsSearchBox.isFocused()) {
			this.setFocused(null);
		}
		if (historySearchBox != null && historySearchBox.isFocused()) {
			this.setFocused(null);
		}
		if (bridgeBotBox != null && bridgeBotBox.isFocused()) {
			this.setFocused(null);
		}
		if (focusedRagBox() != null) {
			this.setFocused(null);
		}
		if (focusedWpBox() != null) {
			this.setFocused(null);
		}
		boolean modal = (pendingDeleteHistoryName != null) || pendingPlusDupName != null || pendingMinusDupName != null || pendingPlusDelName != null || pendingMinusDelName != null || confirmClearHistory || confirmDragonClear;
		if (!modal) {
			if (contentBar.active() && insideBar(contentBar, mx, my)) {
				beginBarDrag(contentBar, 1, my);
				return true;
			}
			if (sidebarBar.active() && insideBar(sidebarBar, mx, my)) {
				beginBarDrag(sidebarBar, 2, my);
				return true;
			}
		}
		for (Rect r : clicks) {
			if (mx >= r.x && mx < r.x + r.w && my >= r.y && my < r.y + r.h) {
				// When a modal is open, only allow its confirm/cancel buttons.
				if (modal && !(r.action == 109 || r.action == 110 || r.action == 111 || r.action == 112
						|| r.action == 145 || r.action == 146 || r.action == 155 || r.action == 156 || r.action == 165 || r.action == 166 || r.action == 175 || r.action == 176
						|| r.action == 366 || r.action == 367)) {
					continue;
				}
				handleClick(r.action, mx);
				return true;
			}
		}
		// Click outside popup cancels it (no accidental action)
		if (modal) {
			pendingDeleteHistoryName = null;
			pendingPlusDupName = null;
			pendingMinusDupName = null;
			pendingMinusDelName = null;
			confirmClearHistory = false;
			confirmDragonClear = false;
			return true;
		}
		return super.mouseClicked(event, doubled);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (draggingBar != 0) { applyBarDrag(draggingBar, (int) event.y()); return true; }
		if (draggingCoinVolume) { setCoinVolumeFromMouse((int) event.x()); return true; }
		if (draggingFemmeVolume) { setFemmeVolumeFromMouse((int) event.x()); return true; }
		if (draggingBoopVolume) { setBoopVolumeFromMouse((int) event.x()); return true; }
		if (draggingRagnarockVolume) { setRagnarockVolumeFromMouse((int) event.x()); return true; }
		if (draggingRagnarockMageLevel) { setRagnarockMageLevelFromMouse((int) event.x()); return true; }
		if (draggingVanguardPlayers) { setVanguardPlayersFromMouse((int) event.x()); return true; }
		if (wpDragging != null) { updateWpSliderFromMouse(wpDragging, (int) event.x()); return true; }
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (draggingBar != 0) {
			if (draggingBar == 1 && (contentBar.kind == KIND_DROPS || contentBar.kind == KIND_HISTORY)) saveMenuState();
			draggingBar = 0;
		}
		boolean sliderChanged = draggingCoinVolume || draggingFemmeVolume || draggingBoopVolume || draggingRagnarockVolume
				|| draggingRagnarockMageLevel || draggingVanguardPlayers;
		draggingCoinVolume = false;
		draggingFemmeVolume = false;
		draggingBoopVolume = false;
		draggingRagnarockVolume = false;
		draggingRagnarockMageLevel = false;
		draggingVanguardPlayers = false;
		if (sliderChanged) Config.save();
		if (wpDragging != null) {
			wpDragging = null;
			Waypoints.save();
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (verticalAmount == 0) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
		int x = mx();
		int y = my();
		if (mouseX >= x && mouseX < x + SIDEBAR_W && mouseY >= y && mouseY < y + MENU_H) {
			int max = sidebarMaxScroll();
			sidebarScroll = Math.max(0, Math.min(max, sidebarScroll + (verticalAmount > 0 ? -SIDEBAR_SLOT_H : SIDEBAR_SLOT_H)));
			return true;
		}
		if (tab == 10 && confirmDragonClear) return true;
		if (tab == 2) { // History
			if (confirmClearHistory || pendingDeleteHistoryName != null || pendingPlusDupName != null || pendingMinusDupName != null || pendingPlusDelName != null || pendingMinusDelName != null) return true;
			historyPage = Math.max(0, historyPage + (verticalAmount > 0 ? -1 : 1));
			confirmClearHistory = false;
			pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null;
			saveMenuState();
			return true;
		}
		if (tab == 1) { // Drops
			dropsScroll += verticalAmount > 0 ? -1 : 1;
			if (dropsScroll < 0) dropsScroll = 0;
			saveMenuState();
			return true;
		}
		if (tab == 4) { // Ragnarock
			ragScroll += verticalAmount > 0 ? -18 : 18;
			ragScroll = Math.max(0, Math.min(ragMaxScroll(), ragScroll));
			return true;
		}
		if (isScrollableConfigTab(tab)) {
			configScroll += verticalAmount > 0 ? -24 : 24;
			configScroll = Math.max(0, Math.min(lastConfigMaxScroll, configScroll));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	private static boolean isScrollableConfigTab(int t) {
		return t == 0 || t == 3 || t == 7 || t == 9 || t == 10 || t == 11;
	}

	private static int ragViewportHeight() {
		return MENU_H - 34 - (PAD + 36);
	}

	private int ragMaxScroll() {
		return Math.max(0, ragContentHeight - ragViewportHeight());
	}

	private static int sidebarViewportTop(int y) {
		return y + 46;
	}

	private static int sidebarViewportHeight() {
		return MENU_H - 18 - 46;
	}

	private static int sidebarMaxScroll() {
		return Math.max(0, SIDEBAR_SLOT_COUNT * SIDEBAR_SLOT_H - sidebarViewportHeight());
	}

	private static boolean insideBar(ScrollGeometry bar, int px, int py) {
		return px >= bar.x && px < bar.x + bar.w && py >= bar.y && py < bar.y + bar.h;
	}

	private void setupBar(ScrollGeometry bar, int kind, int x, int y, int w, int h, int value, int max, float visibleFraction) {
		bar.kind = kind;
		bar.x = x;
		bar.y = y;
		bar.w = w;
		bar.h = h;
		bar.max = Math.max(0, max);
		bar.value = Math.max(0, Math.min(bar.max, value));
		float frac = Math.max(0f, Math.min(1f, visibleFraction));
		bar.thumbH = Math.max(14, Math.min(h, Math.round(h * frac)));
		if (bar.max <= 0 || h <= bar.thumbH) {
			bar.thumbY = y;
		} else {
			bar.thumbY = y + Math.round((h - bar.thumbH) * (bar.value / (float) bar.max));
		}
	}

	private void registerContentScrollbar(int kind, int top, int bottom, int value, int max, float visibleFraction) {
		if (max <= 0) return;
		int cx = mx() + SIDEBAR_W + PAD;
		int tx = cx + CONTENT_W - SCROLLBAR_W;
		setupBar(contentBar, kind, tx, top, SCROLLBAR_W, bottom - top, value, max, visibleFraction);
	}

	private void beginBarDrag(ScrollGeometry bar, int which, int mouseY) {
		int thumbBottom = bar.thumbY + bar.thumbH;
		bar.grab = (mouseY >= bar.thumbY && mouseY < thumbBottom) ? (mouseY - bar.thumbY) : bar.thumbH / 2;
		draggingBar = which;
		applyBarDrag(which, mouseY);
	}

	private void applyBarDrag(int which, int mouseY) {
		ScrollGeometry bar = which == 1 ? contentBar : (which == 2 ? sidebarBar : null);
		if (bar == null || !bar.active()) return;
		int travel = bar.h - bar.thumbH;
		float t = travel <= 0 ? 0f : (mouseY - bar.y - bar.grab) / (float) travel;
		t = Math.max(0f, Math.min(1f, t));
		int val = Math.round(t * bar.max);
		bar.value = val;
		bar.thumbY = bar.y + Math.round(travel * t);
		switch (bar.kind) {
			case KIND_CONFIG -> configScroll = val;
			case KIND_DROPS -> dropsScroll = val;
			case KIND_HISTORY -> historyPage = val;
			case KIND_RAGNAROCK -> ragScroll = val;
			case KIND_SIDEBAR -> sidebarScroll = val;
			default -> { }
		}
	}

	private void drawScrollbar(GuiGraphicsExtractor g, ScrollGeometry bar) {
		if (!bar.active()) return;
		drawRound(g, bar.x, bar.y, bar.w, bar.h, 0xFF1F2226);
		drawOutline(g, bar.x, bar.y, bar.w, bar.h, 0xFF2A2D31);
		drawRound(g, bar.x + 1, bar.thumbY, bar.w - 2, Math.max(6, bar.thumbH - 1), 0xFF8A63B8);
	}

	private void clipClicks(int fromIndex, int left, int top, int right, int bottom) {
		for (int i = clicks.size() - 1; i >= fromIndex; i--) {
			Rect r = clicks.get(i);
			int nx1 = Math.max(r.x(), left);
			int ny1 = Math.max(r.y(), top);
			int nx2 = Math.min(r.x() + r.w(), right);
			int ny2 = Math.min(r.y() + r.h(), bottom);
			if (nx2 <= nx1 || ny2 <= ny1) {
				clicks.remove(i);
			} else if (nx1 != r.x() || ny1 != r.y() || nx2 != r.x() + r.w() || ny2 != r.y() + r.h()) {
				clicks.set(i, new Rect(nx1, ny1, nx2 - nx1, ny2 - ny1, r.action()));
			}
		}
	}

	private void handleClick(int action, int mouseX) {
		if (wpActions.containsKey(action)) {
			handleWpAction(action, mouseX);
			return;
		}
		switch (action) {
			case 100 -> switchTab(0);
			case 116 -> switchTab(1); // Drops
			case 103 -> switchTab(2); // History
			case 117 -> switchTab(3); // Vanguard
			case 118 -> switchTab(4); // Ragnarock
			case 119 -> switchTab(9); // HUD
			case 101 -> switchTab(10); // Dragon Profit Tracker
			case 127 -> switchTab(11); // Waypoints
			case 102 -> switchTab(7); // Info
			case 115 -> switchTab(8); // Language
			case 300 -> { Config.vanguardEnabled = !Config.vanguardEnabled; Config.save(); }
			case 301 -> { Config.ragnarockEnabled = !Config.ragnarockEnabled; Config.save(); }
			case 302 -> { Config.ragnarockShowBuff = !Config.ragnarockShowBuff; Config.save(); }
			case 303 -> { Config.ragnarockShowCooldown = !Config.ragnarockShowCooldown; Config.save(); }
			case 304 -> {
				saveMenuState();
				if (this.minecraft != null) {
					this.minecraft.setScreenAndShow(new RagnarockHudPositionScreen(this));
				}
			}
			case 305 -> {
				saveMenuState();
				if (this.minecraft != null) {
					this.minecraft.setScreenAndShow(new RagnarockHudPositionScreen(this, true));
				}
			}
			case 306 -> { draggingRagnarockVolume = true; setRagnarockVolumeFromMouse(mouseX); }
			case 310 -> { Config.ragnarockSound = RagnarockSound.cycle(Config.ragnarockSound, -1).key(); Config.save(); }
			case 311 -> { Config.ragnarockSound = RagnarockSound.cycle(Config.ragnarockSound, 1).key(); Config.save(); }
			case 312 -> Sfx.playRagnarockSound(Config.ragnarockSound, Config.ragnarockVolumePercent);
			case 313 -> { draggingFemmeVolume = true; setFemmeVolumeFromMouse(mouseX); }
			case 314 -> Sfx.playFemmeSpawn(Config.femmeVolumePercent);
			case 330 -> { Config.ragnarockMageEnabled = !Config.ragnarockMageEnabled; Config.save(); }
			case 332 -> { Config.ragnarockCountdownMode = RagnarockCountdownMode.FIRST_3S.key(); Config.save(); }
			case 333 -> { Config.ragnarockCountdownMode = RagnarockCountdownMode.ONE_SECOND.key(); Config.save(); }
			case 334 -> { Config.ragnarockCountdownMode = RagnarockCountdownMode.EACH_SECOND.key(); Config.save(); }
			case 307 -> { Config.ragnarockMuteDefaultHowl = !Config.ragnarockMuteDefaultHowl; Config.save(); }
			case 331 -> { draggingRagnarockMageLevel = true; setRagnarockMageLevelFromMouse(mouseX); }
			case 340 -> { Config.mineshaftHudEnabled = !Config.mineshaftHudEnabled; Config.save(); }
			case 341 -> {
				saveMenuState();
				if (this.minecraft != null) {
					this.minecraft.setScreenAndShow(new MineshaftHudPositionScreen(this));
				}
			}
			case 320 -> { draggingVanguardPlayers = true; setVanguardPlayersFromMouse(mouseX); }
			case 104 -> { historyPage = Math.max(0, historyPage - 1); confirmClearHistory = false; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; saveMenuState(); }
			case 105 -> { historyPage++; confirmClearHistory = false; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; saveMenuState(); }
			case 200 -> { dropsCat = Math.max(0, dropsCat - 1); dropsGroup = 0; dropsScroll = 0; saveMenuState(); }
			case 201 -> { dropsCat = Math.min(ItemCatalog.categories().size() - 1, dropsCat + 1); dropsGroup = 0; dropsScroll = 0; saveMenuState(); }
			case 202 -> { dropsGroup = Math.max(0, dropsGroup - 1); dropsScroll = 0; saveMenuState(); }
			case 203 -> { int maxG = Math.max(0, ItemCatalog.categories().get(Math.min(dropsCat, ItemCatalog.categories().size()-1)).groups().size()-1); dropsGroup = Math.min(maxG, dropsGroup + 1); dropsScroll = 0; saveMenuState(); }
			case 204 -> { toggleAllDrops(true); }
			case 205 -> { toggleAllDrops(false); }
			case 106 -> { if (hasShiftDown()) { CoinHistory.clear(historyScope); historyPage = 0; confirmClearHistory = false; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; } else { confirmClearHistory = true; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; } }
			case 109 -> { CoinHistory.clear(historyScope); historyPage = 0; confirmClearHistory = false; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; }
			case 110 -> { confirmClearHistory = false; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; }
			case 107 -> { historyScope = CoinHistory.Scope.SESSION; historyPage = 0; confirmClearHistory = false; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; saveMenuState(); }
			case 108 -> { historyScope = CoinHistory.Scope.TOTAL; historyPage = 0; confirmClearHistory = false; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; saveMenuState(); }
			case 113 -> { Config.language = "es"; Config.save(); }
			case 114 -> { Config.language = "en"; Config.save(); }
			case 120,121,122,123,124,125,126 -> {
				int idx = action - 120;
				if (idx >= 0 && idx < historyRowNames.size()) {
					if (hasShiftDown()) {
						CoinHistory.remove(historyScope, historyRowNames.get(idx));
					} else {
						pendingDeleteHistoryName = historyRowNames.get(idx);
						confirmClearHistory = false; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null;
					}
				}
			}
			case 111 -> { // confirm delete one
				if (pendingDeleteHistoryName != null) {
					CoinHistory.remove(historyScope, pendingDeleteHistoryName);
					pendingDeleteHistoryName = null;
				}
			}
			case 112 -> pendingDeleteHistoryName = null;
			// + duplicated (left side)
			case 140,141,142,143,144,145,146 -> {
				int idx = action - 140;
				if (idx >= 0 && idx < historyRowNames.size()) {
					if (hasShiftDown()) { CoinHistory.addOne(historyScope, historyRowNames.get(idx), true); }
					else { pendingPlusDupName = historyRowNames.get(idx); confirmClearHistory=false; pendingDeleteHistoryName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; }
				}
			}
			// - duplicated (left side)
			case 150,151,152,153,154,155,156 -> {
				int idx = action - 150;
				if (idx >= 0 && idx < historyRowNames.size()) {
					if (hasShiftDown()) { CoinHistory.removeOne(historyScope, historyRowNames.get(idx), true); }
					else { pendingMinusDupName = historyRowNames.get(idx); confirmClearHistory=false; pendingDeleteHistoryName=null; pendingPlusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; }
				}
			}
			// + deleted (right side)
			case 160,161,162,163,164,165,166 -> {
				int idx = action - 160;
				if (idx >= 0 && idx < historyRowNames.size()) {
					if (hasShiftDown()) { CoinHistory.addOne(historyScope, historyRowNames.get(idx), false); }
					else { pendingPlusDelName = historyRowNames.get(idx); confirmClearHistory=false; pendingDeleteHistoryName=null; pendingPlusDupName=null; pendingMinusDupName=null; pendingMinusDelName=null; }
				}
			}
			// - deleted (right side)
			case 170,171,172,173,174,175,176 -> {
				int idx = action - 170;
				if (idx >= 0 && idx < historyRowNames.size()) {
					if (hasShiftDown()) { CoinHistory.removeOne(historyScope, historyRowNames.get(idx), false); }
					else { pendingMinusDelName = historyRowNames.get(idx); confirmClearHistory=false; pendingDeleteHistoryName=null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; }
				}
			}
			case 190 -> { if (pendingPlusDupName != null) { CoinHistory.addOne(historyScope, pendingPlusDupName, true); pendingPlusDupName = null; } }
			case 191 -> pendingPlusDupName = null;
			case 192 -> { if (pendingMinusDupName != null) { CoinHistory.removeOne(historyScope, pendingMinusDupName, true); pendingMinusDupName = null; } }
			case 193 -> pendingMinusDupName = null;
			case 194 -> { if (pendingPlusDelName != null) { CoinHistory.addOne(historyScope, pendingPlusDelName, false); pendingPlusDelName = null; } }
			case 195 -> pendingPlusDelName = null;
			case 196 -> { if (pendingMinusDelName != null) { CoinHistory.removeOne(historyScope, pendingMinusDelName, false); pendingMinusDelName = null; } }
			case 197 -> pendingMinusDelName = null;
			case 130,131,132,133,134,135,136 -> copyHistoryEntry(action - 130);
			case 180,181,182,183,184,185,186 -> {
				int idx = action - 180;
				if (idx >= 0 && idx < historyRowNames.size()) {
					CoinHistory.toggleFavorite(historyRowNames.get(idx));
				}
			}
			case 1 -> { Config.enabled = !Config.enabled; if (!Config.enabled) { ChatFilter.clearPending(); CoinFlipOverlay.INSTANCE.stopAll(); } Config.save(); }
			case 9 -> { Config.femmeSouleEnabled = !Config.femmeSouleEnabled; if (!Config.femmeSouleEnabled) FemmeSoule.clear(); Config.save(); }
			case 2 -> { Config.partyAnnounce = !Config.partyAnnounce; Config.save(); }
			case 8 -> { Config.guildAnnounce = !Config.guildAnnounce; Config.save(); }
			case 3, 4 -> { /* removed: sounds/effects are always on */ }
			case 5 -> { draggingCoinVolume = true; setCoinVolumeFromMouse(mouseX); }
			case 7 -> { draggingBoopVolume = true; setBoopVolumeFromMouse(mouseX); }
			case 6 -> { Config.boopEnabled = !Config.boopEnabled; Config.save(); }
			case 350 -> { Config.hudShowHeldItemThirdPerson = !Config.hudShowHeldItemThirdPerson; Config.save(); }
			case 368 -> {
				Config.archfiendHelmetEnabled = !Config.archfiendHelmetEnabled;
				DragonProfitTracker.resetInventoryBaseline();
				Config.save();
			}
			case 361 -> { Config.dragonProfitHudEnabled = !Config.dragonProfitHudEnabled; Config.save(); }
			case 362 -> {
				saveMenuState();
				if (this.minecraft != null) {
					this.minecraft.setScreenAndShow(new DragonProfitHudPositionScreen(this));
				}
			}
			case 363 -> { confirmDragonClear = true; }
			case 364 -> { Config.lastDragonProfitScope = "SESSION"; Config.save(); }
			case 365 -> { Config.lastDragonProfitScope = "TOTAL"; Config.save(); }
			case 366 -> {
				DragonProfitTracker.clear(DragonProfitTracker.activeScope());
				confirmDragonClear = false;
			}
			case 367 -> { confirmDragonClear = false; }
			case 11 -> onClose();
			default -> {
				if (action >= 400 && action < 1000) {
					toggleDropByIndex(action - 400);
				}
			}
		}
	}

	private void switchTab(int newTab) {
		tab = newTab;
		configScroll = 0;
		wpError = "";
		wpDragging = null;
		confirmClearHistory = false;
		confirmDragonClear = false;
		pendingDeleteHistoryName = null;
		pendingPlusDupName = null;
		pendingMinusDupName = null;
		pendingPlusDelName = null;
		pendingMinusDelName = null;
		saveMenuState();
	}

	private void setCoinVolumeFromMouse(int mouseX) {
		Config.coinVolumePercent = sliderValueFromMouse(mouseX);
	}

	private void setFemmeVolumeFromMouse(int mouseX) {
		Config.femmeVolumePercent = sliderValueFromMouse(mouseX);
	}

	private void setBoopVolumeFromMouse(int mouseX) {
		Config.boopVolumePercent = sliderValueFromMouse(mouseX);
	}

	private void setRagnarockVolumeFromMouse(int mouseX) {
		Config.ragnarockVolumePercent = sliderValueFromMouse(mouseX);
	}

	private void setRagnarockMageLevelFromMouse(int mouseX) {
		int level = rangeSliderValueFromMouse(mouseX, RAG_MAGE_LEVEL_MIN, RAG_MAGE_LEVEL_MAX);
		if (Config.ragnarockMageLevel != level) {
			Config.ragnarockMageLevel = level;
		}
	}

	private int rangeSliderValueFromMouse(int mouseX, int min, int max) {
		int x = mx() + SIDEBAR_W + PAD;
		int trackX = x + 10;
		int trackW = ROW_W - 20;
		float t = (mouseX - trackX) / (float) trackW;
		t = Math.max(0f, Math.min(1f, t));
		int v = min + Math.round(t * (max - min));
		return Math.max(min, Math.min(max, v));
	}

	private void setVanguardPlayersFromMouse(int mouseX) {
		int x = mx() + SIDEBAR_W + PAD;
		int trackX = x + 10;
		int trackW = ROW_W - 20;
		float t = (mouseX - trackX) / (float) trackW;
		t = Math.max(0f, Math.min(1f, t));
		int v = 1 + Math.round(t * 2f);
		v = Math.max(1, Math.min(3, v));
		if (Config.vanguardMaxInvites != v) {
			Config.vanguardMaxInvites = v;
		}
	}

	private int sliderValueFromMouse(int mouseX) {
		int x = mx() + SIDEBAR_W + PAD;
		int trackX = x + 10;
		int trackW = ROW_W - 20;
		float t = (mouseX - trackX) / (float) trackW;
		t = Math.max(0f, Math.min(1f, t));
		int v = Math.round(t * 100f);
		v = Math.round(v / 5f) * 5;
		return Math.max(0, Math.min(100, v));
	}

	@Override
	public void onClose() {
		saveMenuState();
		if (this.minecraft != null) {
			this.minecraft.setScreenAndShow(this.parent);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		clicks.clear();
		wpActions.clear();
		nextWpAction = 2000;
		if (dropsSearchBox != null) {
			dropsSearchBox.setVisible(tab == 1);
			if (tab != 1 && dropsSearchBox.isFocused()) this.setFocused(null);
		}
		if (historySearchBox != null) {
			boolean historyTab = tab == 2;
			historySearchBox.setVisible(historyTab);
			if (!historyTab && historySearchBox.isFocused()) this.setFocused(null);
		}
		if (bridgeBotBox != null) {
			boolean mineshaftTab = tab == 3;
			bridgeBotBox.setVisible(mineshaftTab);
			if (!mineshaftTab && bridgeBotBox.isFocused()) this.setFocused(null);
		}
		boolean ragTab = tab == 4;
		if (ragTextBox != null) ragTextBox.setVisible(ragTab);
		if (ragDurationBox != null) ragDurationBox.setVisible(ragTab);
		if (!ragTab && focusedRagBox() != null) this.setFocused(null);
		if (tab != 11) {
			for (EditBox box : wpBoxes()) {
				if (box == null) continue;
				box.setVisible(false);
				if (box.isFocused()) this.setFocused(null);
			}
		}
		int x = mx();
		int y = my();

		graphics.fill(0, 0, this.width, this.height, 0x90101010);
		drawRound(graphics, x - 2, y - 2, MENU_W + 4, MENU_H + 4, 0xFF090909);
		drawRound(graphics, x, y, MENU_W, MENU_H, BG);
		drawOutline(graphics, x, y, MENU_W, MENU_H, 0xFF2B2B2B);

		// Sidebar
		drawRound(graphics, x, y, SIDEBAR_W, MENU_H, BG2);
		// Fill full sidebar edge (no gray gaps)
		graphics.fill(x + 1, y + 1, x + SIDEBAR_W, y + MENU_H - 1, BG2);
		graphics.fill(x + SIDEBAR_W - 1, y + 1, x + SIDEBAR_W, y + MENU_H - 1, 0xFF2A2A2A);
		Paint.text(graphics, this.font, "Manaos", x + 12, y + 12, ACCENT, true, 0xAA000000);
		Paint.text(graphics, this.font, "Addons", x + 12, y + 22, 0xFFBFC7C1, false, 0);
		graphics.fill(x + 12, y + 36, x + SIDEBAR_W - 12, y + 37, 0xFF3A2D45);

		int sidebarTop = sidebarViewportTop(y);
		int sidebarBottom = y + MENU_H - 18;
		int sideMax = sidebarMaxScroll();
		sidebarScroll = Math.max(0, Math.min(sideMax, sidebarScroll));
		int sideViewportH = sidebarViewportHeight();
		int sideContentH = SIDEBAR_SLOT_COUNT * SIDEBAR_SLOT_H;
		setupBar(sidebarBar, KIND_SIDEBAR, x + SIDEBAR_W - 6, sidebarTop, 5, sideViewportH,
				sidebarScroll, sideMax, sideViewportH / (float) sideContentH);
		int sideClickStart = clicks.size();
		graphics.enableScissor(x + 1, sidebarTop, x + SIDEBAR_W - 1, sidebarBottom);
		int tabBaseY = y + 48 - sidebarScroll;
		drawTab(graphics, x + 8, tabBaseY + 0 * SIDEBAR_SLOT_H, SIDEBAR_W - 16, 20, I18n.tabCoin(), tab == 0, 100);
		drawTab(graphics, x + 8, tabBaseY + 1 * SIDEBAR_SLOT_H, SIDEBAR_W - 16, 20, I18n.tabItems(), tab == 1, 116);
		drawTab(graphics, x + 8, tabBaseY + 2 * SIDEBAR_SLOT_H, SIDEBAR_W - 16, 20, I18n.tabHistory(), tab == 2, 103);
		drawTab(graphics, x + 8, tabBaseY + 3 * SIDEBAR_SLOT_H, SIDEBAR_W - 16, 20, I18n.tabVanguard(), tab == 3, 117);
		drawTab(graphics, x + 8, tabBaseY + 4 * SIDEBAR_SLOT_H, SIDEBAR_W - 16, 20, I18n.tabRagnarock(), tab == 4, 118);
		drawTab(graphics, x + 8, tabBaseY + 5 * SIDEBAR_SLOT_H, SIDEBAR_W - 16, 20, I18n.tabHud(), tab == 9, 119);
		drawTab(graphics, x + 8, tabBaseY + 6 * SIDEBAR_SLOT_H, SIDEBAR_W - 16, 20, I18n.tabDragonProfit(), tab == 10, 101);
		drawTab(graphics, x + 8, tabBaseY + 7 * SIDEBAR_SLOT_H, SIDEBAR_W - 16, 20, I18n.tabWaypoints(), tab == 11, 127);
		// Slots 8..11 are intentionally left empty: space reserved for future buttons.
		drawTab(graphics, x + 8, tabBaseY + 12 * SIDEBAR_SLOT_H, SIDEBAR_W - 16, 20, I18n.tabInfo(), tab == 7, 102);
		drawTab(graphics, x + 8, tabBaseY + 13 * SIDEBAR_SLOT_H, SIDEBAR_W - 16, 20, I18n.tabLanguage(), tab == 8, 115);
		graphics.disableScissor();
		clipClicks(sideClickStart, x + 1, sidebarTop, x + SIDEBAR_W - 1, sidebarBottom);
		drawScrollbar(graphics, sidebarBar);
		Paint.text(graphics, this.font, "v1.1.10", x + 12, y + MENU_H - 12, MUTED, false, 0);

		// Header/content area
		int cx = x + SIDEBAR_W + PAD;
		int cy = y + PAD;
		int cw = CONTENT_W;
		Paint.fittedText(graphics, this.font, titleForTab(), cx, cy + 2, cw, TEXT, true, 0xAA000000);
		Paint.fittedText(graphics, this.font, subtitleForTab(), cx, cy + 14, cw, MUTED, false, 0);
		graphics.fill(cx, cy + 28, cx + cw, cy + 29, 0xFF2A2A2A);

		int rowY = cy + 36;
		// Content panel (keeps "Cerrar" from overlapping rows)
		int contentBottom = y + MENU_H - 34;
		drawRound(graphics, cx - 2, rowY - 2, cw + 4, (contentBottom - rowY) + 4, 0xFF15171A);
		drawOutline(graphics, cx - 2, rowY - 2, cw + 4, (contentBottom - rowY) + 4, 0xFF2A2A2A);
		contentBar.kind = KIND_NONE;

		if (isScrollableConfigTab(tab)) {
			int clickStart = clicks.size();
			int scrolledY = rowY - configScroll;
			graphics.enableScissor(cx - 2, rowY, cx + cw + 2, contentBottom);
			int endY = switch (tab) {
				case 0 -> drawCoinTab(graphics, cx, scrolledY, ROW_W);
				case 3 -> drawVanguard(graphics, cx, scrolledY, ROW_W, rowY, contentBottom);
				case 7 -> drawInfoTab(graphics, cx, scrolledY, ROW_W);
				case 9 -> drawHudTab(graphics, cx, scrolledY, ROW_W);
				case 10 -> drawDragonProfitTab(graphics, cx, scrolledY, ROW_W);
				case 11 -> drawWaypointsTab(graphics, cx, scrolledY, ROW_W, rowY, contentBottom);
				default -> scrolledY;
			};
			graphics.disableScissor();
			clipClicks(clickStart, cx - 2, rowY, cx + cw + 2, contentBottom);
			// endY includes the scroll offset (scrolledY), so subtract the scrolled start instead of
			// the unscrolled rowY; otherwise maxScroll shrinks as you scroll down and bounces back.
			int contentH = endY - scrolledY;
			int viewportH = contentBottom - rowY;
			int maxScroll = Math.max(0, contentH - viewportH);
			lastConfigMaxScroll = maxScroll;
			if (configScroll > maxScroll) configScroll = maxScroll;
			if (maxScroll > 0) {
				registerContentScrollbar(KIND_CONFIG, rowY, contentBottom - 4, configScroll, maxScroll,
						viewportH / (float) Math.max(1, contentH));
			}
		} else if (tab == 1) {
			drawDrops(graphics, cx, rowY, ROW_W);
		} else if (tab == 2) {
			drawHistory(graphics, cx, rowY, ROW_W);
		} else if (tab == 4) {
			drawRagnarock(graphics, cx, rowY, ROW_W);
		} else {
			Paint.fittedText(graphics, this.font, I18n.currentLanguage() + ": " + I18n.languageName(), cx + 8, rowY + 8, Math.max(10, cw - 16), TEXT, false, 0);
			int hy = rowY + 20;
			for (String line : wrapText(this.font, I18n.languageHint(), Math.max(10, cw - 16))) {
				Paint.text(graphics, this.font, line, cx + 8, hy, MUTED, false, 0);
				hy += LINE_STEP;
			}
			int langY = hy + 3;
			int half = (cw - 8) / 2;
			drawLanguageButton(graphics, cx, langY, half, 28, I18n.spanish(), I18n.es(), 113);
			drawLanguageButton(graphics, cx + half + 8, langY, half, 28, I18n.english(), !I18n.es(), 114);
		}
		boolean historyModal = tab == 2 && (confirmClearHistory || pendingDeleteHistoryName != null
				|| pendingPlusDupName != null || pendingMinusDupName != null
				|| pendingPlusDelName != null || pendingMinusDelName != null);
		boolean dragonModal = tab == 10 && confirmDragonClear;
		if (!historyModal && !dragonModal) drawScrollbar(graphics, contentBar);

		int btnW = Math.max(68, this.font.width(I18n.close()) + 16);
		int btnH = 18;
		int btnX = x + MENU_W - btnW - 10;
		int btnY = y + MENU_H - btnH - 10;
		drawButton(graphics, btnX, btnY, btnW, btnH, I18n.close(), false, 11);

		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}

	private static String historyCopyLine(CoinHistory.Entry e) {
		return "x" + e.total() + " " + e.name()
				+ " | " + I18n.duplicated() + " (" + e.duplicated() + ") " + e.duplicatePercent() + "%"
				+ " | " + I18n.deleted() + " (" + e.deleted() + ") " + e.deletePercent() + "%";
	}

	/** History entries for the current scope, filtered by the history search box. */
	private List<CoinHistory.Entry> historyEntries() {
		List<CoinHistory.Entry> source = CoinHistory.list(historyScope);
		String query = historyQuery == null ? "" : historyQuery.trim().toLowerCase(java.util.Locale.ROOT);
		if (source == cachedHistorySource && query.equals(cachedHistoryQuery) && cachedHistoryFiltered != null) {
			return cachedHistoryFiltered;
		}
		List<CoinHistory.Entry> filtered;
		if (query.isEmpty()) {
			filtered = source;
		} else {
			filtered = new ArrayList<>();
			for (CoinHistory.Entry entry : source) {
				if (entry.name() != null && entry.name().toLowerCase(java.util.Locale.ROOT).contains(query)) {
					filtered.add(entry);
				}
			}
		}
		cachedHistorySource = source;
		cachedHistoryQuery = query;
		cachedHistoryFiltered = filtered;
		return filtered;
	}

	private void copyHistoryEntry(int visibleIndex) {
		List<CoinHistory.Entry> entries = historyEntries();
		int idx = Math.max(0, historyPage) + visibleIndex; // historyPage = scroll offset
		if (idx < 0 || idx >= entries.size()) return;
		CoinHistory.Entry e = entries.get(idx);
		String line = historyCopyLine(e);
		if (this.minecraft != null) {
			this.minecraft.keyboardHandler.setClipboard(line);
		}
		copyToast = I18n.copied();
		copyToastUntil = System.currentTimeMillis() + 1500L;
	}

	private String titleForTab() {
		return switch (tab) {
			case 1 -> I18n.titleItems();
			case 2 -> I18n.titleHistory();
			case 3 -> I18n.titleVanguard();
			case 4 -> I18n.titleRagnarock();
			case 9 -> I18n.titleHud();
			case 10 -> I18n.titleDragonProfit();
			case 11 -> I18n.titleWaypoints();
			case 7 -> I18n.titleInfo();
			case 8 -> I18n.titleLanguage();
			default -> I18n.titleCoin();
		};
	}

	private String subtitleForTab() {
		return switch (tab) {
			case 1 -> I18n.subItems();
			case 2 -> I18n.subHistory();
			case 3 -> I18n.subVanguard();
			case 4 -> I18n.subRagnarock();
			case 9 -> I18n.subHud();
			case 10 -> I18n.subDragonProfit();
			case 11 -> I18n.subWaypoints();
			case 7 -> I18n.subInfo();
			case 8 -> I18n.subLanguage();
			default -> I18n.subCoin();
		};
	}

	private int drawCoinTab(GuiGraphicsExtractor g, int x, int y, int w) {
		int rowY = y;
		rowY = drawToggleRow(g, x, rowY, w, I18n.modEnabled(), I18n.modEnabledDesc(), Config.enabled, 1);
		rowY = drawToggleRow(g, x, rowY, w, I18n.partyAnnounce(), I18n.partyAnnounceDesc(), Config.partyAnnounce, 2);
		rowY = drawToggleRow(g, x, rowY, w, I18n.guildAnnounce(), I18n.guildAnnounceDesc(), Config.guildAnnounce, 8);
		rowY = drawSliderRow(g, x, rowY, w, I18n.coinVolume(), I18n.coinVolumeDesc(), Config.coinVolumePercent, 100, "%", 5);
		rowY = drawToggleRow(g, x, rowY, w, I18n.femmeSoule(), I18n.femmeSouleDesc(), Config.femmeSouleEnabled, 9);
		if (Config.femmeSouleEnabled) {
			rowY = drawFemmeVolumeRow(g, x, rowY, w);
		}
		return rowY;
	}

	private int drawHudTab(GuiGraphicsExtractor g, int x, int y, int w) {
		int rowY = y;
		rowY = drawToggleRow(g, x, rowY, w, I18n.hudHeldItemThirdPerson(), I18n.hudHeldItemThirdPersonDesc(), Config.hudShowHeldItemThirdPerson, 350);
		rowY = drawToggleRow(g, x, rowY, w, I18n.boopNotifier(), I18n.boopNotifierDesc(), Config.boopEnabled, 6);
		rowY = drawSliderRow(g, x, rowY, w, I18n.boopVolume(), I18n.boopVolumeDesc(), Config.boopVolumePercent, 100, "%", 7);
		return rowY;
	}

	/** Dragon Profit Tracker tab: HUD controls, scope selector and dragon drop history. */
	private int drawDragonProfitTab(GuiGraphicsExtractor g, int x, int y, int w) {
		int rowY = y;
		rowY = drawToggleRow(g, x, rowY, w, I18n.dragonArchfiendHelmet(), I18n.dragonArchfiendHelmetDesc(),
				Config.archfiendHelmetEnabled, 368);
		rowY = drawToggleRow(g, x, rowY, w, I18n.dragonHudEnabled(), I18n.dragonHudEnabledDesc(),
				Config.dragonProfitHudEnabled, 361);
		int hudBtnW = Math.max(120, Math.min(w - 4, this.font.width(I18n.dragonDragHud()) + 24));
		drawButton(g, x, rowY, hudBtnW, 20, I18n.dragonDragHud(), false, 362);
		rowY += 24;

		DragonProfitTracker.Scope scope = DragonProfitTracker.activeScope();
		boolean session = scope == DragonProfitTracker.Scope.SESSION;
		int sessionW = Math.max(64, this.font.width(I18n.session()) + 14);
		int totalW = Math.max(52, this.font.width(I18n.total()) + 14);
		drawScopeButton(g, x, rowY, sessionW, 16, I18n.session(), session, 364);
		drawScopeButton(g, x + sessionW + 4, rowY, totalW, 16, I18n.total(), !session, 365);
		String scopeHint = session ? I18n.sinceOpened() : I18n.allSaved();
		int hintX = x + sessionW + 4 + totalW + 8;
		Paint.fittedText(g, this.font, scopeHint, hintX, rowY + 4, Math.max(10, x + w - hintX),
				MUTED, false, 0);
		rowY += 22;
		Paint.fittedText(g, this.font, I18n.dragonDowns(DragonProfitTracker.dragonsDown(scope)), x, rowY,
				Math.max(10, w), 0xFFD9B3FF, false, 0);
		rowY += 14;
		String types = DragonProfitTracker.formatDragonTypes(scope);
		String typesLine = types.isEmpty() ? I18n.dragonTypesNone() : I18n.dragonTypesLabel() + types;
		List<String> typeLines = wrapText(this.font, typesLine, Math.max(20, w));
		int typesColor = types.isEmpty() ? MUTED : 0xFFD9B3FF;
		rowY = drawWrappedLines(g, this.font, typeLines, x, rowY, typesColor);
		rowY += 4;

		boolean inventoryMode = DragonProfitTracker.isInventoryMode();
		List<DragonProfitTracker.Entry> entries = DragonProfitTracker.list(scope);
		if (entries.isEmpty()) {
			drawRound(g, x, rowY, w, 28, PANEL_SOFT);
			drawOutline(g, x, rowY, w, 28, 0xFF25282C);
			Paint.fittedText(g, this.font, I18n.dragonNoEntries(), x + 8, rowY + 8,
					Math.max(10, w - 16), MUTED, false, 0);
			rowY += 32;
		} else {
			for (DragonProfitTracker.Entry e : entries) {
				if (inventoryMode) {
					int rowH = 22;
					drawRound(g, x, rowY, w, rowH, PANEL);
					drawOutline(g, x, rowY, w, rowH, 0xFF2A2D31);
					Paint.fittedText(g, this.font, "x" + e.total() + " " + e.name(), x + 8, rowY + 7,
							Math.max(40, w - 16), e.color(), false, 0);
					rowY += rowH + 4;
					continue;
				}
				int rowH = 30;
				drawRound(g, x, rowY, w, rowH, PANEL);
				drawOutline(g, x, rowY, w, rowH, 0xFF2A2D31);
				Paint.fittedText(g, this.font, "x" + e.total() + " " + e.name(), x + 8, rowY + 4,
						Math.max(40, w - 16), e.color(), false, 0);
				String droppedLine = I18n.duplicated() + " (" + e.dropped() + ") " + e.droppedPercent() + "%";
				String deletedLine = I18n.deleted() + " (" + e.deleted() + ") " + e.deletedPercent() + "%";
				Paint.text(g, this.font, droppedLine, x + 8, rowY + 16, 0xFF66DD77, false, 0);
				Paint.text(g, this.font, deletedLine, x + w - 8 - this.font.width(deletedLine), rowY + 16,
						0xFFDD6666, false, 0);
				rowY += rowH + 4;
			}
		}

		int clearW = Math.max(120, Math.min(w - 4, this.font.width(I18n.dragonClear()) + 24));
		drawButton(g, x, rowY, clearW, 20, I18n.dragonClear(), false, 363);
		rowY += 24;
		if (confirmDragonClear) {
			drawConfirmPopup(g, I18n.dragonClearTitle(), I18n.dragonClearBody(session), 366, 367);
		}
		return rowY;
	}

	private int drawInfoTab(GuiGraphicsExtractor g, int x, int y, int w) {
		int rowY = y;
		rowY = drawInfoRow(g, x, rowY, w, I18n.infoMenu(), "/ma o /manaosaddons");
		rowY = drawInfoRow(g, x, rowY, w, I18n.infoStop(), "/coinstop");
		rowY = drawInfoRow(g, x, rowY, w, I18n.infoHistory(), "/coinhistorial");
		rowY = drawInfoRow(g, x, rowY, w, I18n.infoWaypoints(), "/mawp");
		rowY = drawInfoRow(g, x, rowY, w, I18n.infoWaypointsFile(), "config/cointoss/waypoints.txt");
		rowY = drawInfoRow(g, x, rowY, w, I18n.infoConfig(), "config/cointoss/config.txt");
		return rowY;
	}

	/** Mineshaft tab: cooldown HUD toggle/editor, Vanguard Party toggle, invite limit and bridge bot. */
	private int drawVanguard(GuiGraphicsExtractor g, int x, int y, int w, int clipTop, int clipBottom) {
		int rowY = drawToggleRow(g, x, y, w, I18n.mineshaftHudEnabled(), I18n.mineshaftHudEnabledDesc(), Config.mineshaftHudEnabled, 340);
		int hudBtnW = Math.max(120, Math.min(w - 4, this.font.width(I18n.mineshaftDragHud()) + 24));
		drawButton(g, x, rowY, hudBtnW, 20, I18n.mineshaftDragHud(), false, 341);
		rowY += 24;
		rowY = drawToggleRow(g, x, rowY, w, I18n.vanguardEnabled(), I18n.vanguardEnabledDesc(), Config.vanguardEnabled, 300);
		rowY = drawVanguardPlayersSlider(g, x, rowY, w);

		int textX = x + 8;
		int textW = Math.max(20, w - 16);
		List<String> labelLines = wrapText(this.font, I18n.bridgeBot(), textW);
		List<String> descLines = wrapText(this.font, I18n.bridgeBotDesc(), textW);
		int labelBlockH = labelLines.size() * LINE_STEP;
		int descStart = 5 + labelBlockH + 1;
		int boxRelY = descStart + descLines.size() * LINE_STEP;
		int rowH = boxRelY + 14 + 4;
		drawRound(g, x, rowY, w, rowH, PANEL);
		drawOutline(g, x, rowY, w, rowH, 0xFF2A2D31);
		int ly = rowY + 5;
		for (String line : labelLines) {
			Paint.text(g, this.font, line, textX, ly, TEXT, false, 0);
			ly += LINE_STEP;
		}
		int dy = rowY + descStart;
		for (String line : descLines) {
			Paint.text(g, this.font, line, textX, dy, MUTED, false, 0);
			dy += LINE_STEP;
		}
		if (bridgeBotBox != null) {
			int boxY = rowY + boxRelY;
			bridgeBotBox.setX(textX);
			bridgeBotBox.setY(boxY);
			bridgeBotBox.setWidth(Math.min(200, Math.max(40, w - 16)));
			bridgeBotBox.setHeight(14);
			bridgeBotBox.setVisible(boxY >= clipTop && boxY + 14 <= clipBottom);
		}
		return rowY + rowH + 4;
	}

	private int drawVanguardPlayersSlider(GuiGraphicsExtractor g, int x, int y, int w) {
		int value = Math.max(1, Math.min(3, Config.vanguardMaxInvites));
		String vv = String.valueOf(value);
		int valueW = this.font.width(vv);
		int textX = x + 8;
		int textW = Math.max(20, w - valueW - 24);
		List<String> labelLines = wrapText(this.font, I18n.vanguardPlayers(), textW);
		List<String> descLines = wrapText(this.font, I18n.vanguardPlayersDesc(), textW);
		int labelBlockH = labelLines.size() * LINE_STEP;
		int descStart = 5 + labelBlockH + 1;
		int textBottom = descStart + descLines.size() * LINE_STEP - 2;
		int trackRelY = textBottom + 3;
		int h = textBottom + 12;
		drawRound(g, x, y, w, h, PANEL);
		drawOutline(g, x, y, w, h, 0xFF2A2D31);
		int ly = y + 5;
		for (String line : labelLines) {
			Paint.text(g, this.font, line, textX, ly, TEXT, false, 0);
			ly += LINE_STEP;
		}
		Paint.text(g, this.font, vv, x + w - valueW - 8, y + 5, 0xFFEBD7FF, false, 0);
		int dy = y + descStart;
		for (String line : descLines) {
			Paint.text(g, this.font, line, textX, dy, MUTED, false, 0);
			dy += LINE_STEP;
		}

		int trackX = x + 10;
		int trackY = y + trackRelY;
		int trackW = w - 20;
		int trackH = 4;
		g.fill(trackX, trackY, trackX + trackW, trackY + trackH, 0xFF2E2F33);
		float pct = (value - 1) / 2f;
		int fillW = Math.round(trackW * pct);
		g.fill(trackX, trackY, trackX + fillW, trackY + trackH, ACCENT);
		// Mark the 1, 2 and 3 positions.
		for (int i = 0; i < 3; i++) {
			int tickX = trackX + Math.round(trackW * (i / 2f));
			g.fill(tickX - 1, trackY - 2, tickX + 1, trackY + trackH + 2, i == value - 1 ? 0xFFF6EEFF : 0xFF4A4A50);
		}
		drawOutline(g, trackX + fillW - 2, trackY - 2, 4, trackH + 4, 0xFF7A45A8);
		clicks.add(new Rect(x, y, w, h, 320));
		return y + h + 4;
	}

	/** Ragnarock tab: scrollable list of text/duration, mage, volume/sound, toggles and drag buttons. */
	private void drawRagnarock(GuiGraphicsExtractor g, int x, int y, int w) {
		int clipTop = my() + PAD + 36;
		int clipBottom = my() + MENU_H - 34;
		ragScroll = Math.max(0, Math.min(ragMaxScroll(), ragScroll));
		int clickStart = clicks.size();

		g.enableScissor(x - 2, clipTop, x + w + 2, clipBottom);

		int rowY = drawToggleRow(g, x, y - ragScroll, w, I18n.ragEnabled(), I18n.ragEnabledDesc(), Config.ragnarockEnabled, 301);
		rowY = drawRagnarockCountdownModeRow(g, x, rowY, w);

		// Text + colour hint + duration
		int rowH = 42;
		drawRound(g, x, rowY, w, rowH, PANEL);
		drawOutline(g, x, rowY, w, rowH, 0xFF2A2D31);
		boolean textRowVisible = rowY >= clipTop && rowY + rowH <= clipBottom;
		Paint.fittedText(g, this.font, I18n.ragText(), x + 8, rowY + 8, 56, TEXT, false, 0);
		if (ragTextBox != null) {
			ragTextBox.setX(x + 70);
			ragTextBox.setY(rowY + 4);
			ragTextBox.setWidth(170);
			ragTextBox.setHeight(16);
			ragTextBox.setVisible(textRowVisible);
		}
		Paint.legacyFittedText(g, this.font, I18n.ragColorHint(), x + 246, rowY + 8,
				Math.max(10, w - 246 - 8), 0xFFBDBDBD, false, 0);
		Paint.fittedText(g, this.font, I18n.ragTextDuration(), x + 8, rowY + 26, Math.max(10, w - 90), MUTED, false, 0);
		if (ragDurationBox != null) {
			ragDurationBox.setX(x + w - ragDurationBox.getWidth() - 8);
			ragDurationBox.setY(rowY + 22);
			ragDurationBox.setHeight(16);
			ragDurationBox.setVisible(textRowVisible);
		}
		rowY += rowH + 4;

		// Volume slider
		rowY = drawSliderRow(g, x, rowY, w, I18n.ragVolume(), I18n.ragVolumeDesc(), Config.ragnarockVolumePercent, 100, "%", 306);

		// Sound selector + play test button
		rowY = drawRagnarockSoundRow(g, x, rowY, w);

		// Mage dungeon cooldown option
		rowY = drawToggleRow(g, x, rowY, w, I18n.ragMageEnabled(), I18n.ragMageEnabledDesc(), Config.ragnarockMageEnabled, 330);
		int mageLevel = Math.max(RAG_MAGE_LEVEL_MIN, Math.min(RAG_MAGE_LEVEL_MAX, Config.ragnarockMageLevel));
		rowY = drawRangeSliderRow(g, x, rowY, w, I18n.ragMageLevel(), I18n.ragMageLevelDesc(),
				mageLevel, RAG_MAGE_LEVEL_MIN, RAG_MAGE_LEVEL_MAX, "", 331);

		rowY = drawToggleRow(g, x, rowY, w, I18n.ragShowBuff(), I18n.ragShowBuffDesc(), Config.ragnarockShowBuff, 302);
		rowY = drawToggleRow(g, x, rowY, w, I18n.ragShowCooldown(), I18n.ragCooldownDesc(), Config.ragnarockShowCooldown, 303);
		rowY = drawToggleRow(g, x, rowY, w, I18n.ragMuteDefault(), I18n.ragMuteDefaultDesc(), Config.ragnarockMuteDefaultHowl, 307);
		int dragHudW = Math.max(110, this.font.width(I18n.ragDragHud()) + 24);
		int dragTextW = Math.max(110, this.font.width(I18n.ragDragText()) + 24);
		drawButton(g, x, rowY, dragHudW, 20, I18n.ragDragHud(), false, 304);
		drawButton(g, x + dragHudW + 8, rowY, dragTextW, 20, I18n.ragDragText(), false, 305);

		g.disableScissor();

		// Clip clickable rectangles to the visible content area and drop off-screen rows.
		clipClicks(clickStart, x - 2, clipTop, x + w + 2, clipBottom);
		ragContentHeight = Math.max(0, (rowY + 20) - (y - ragScroll));
		int viewportH = clipBottom - clipTop;
		int maxScroll = Math.max(0, ragContentHeight - viewportH);
		if (ragScroll > maxScroll) ragScroll = maxScroll;
		if (maxScroll > 0) {
			registerContentScrollbar(KIND_RAGNAROCK, clipTop, clipBottom - 4, ragScroll, maxScroll,
					viewportH / (float) Math.max(1, ragContentHeight));
		}
	}

	/** Mutually exclusive Ragnarock casting countdown modes (radio-style options). */
	private int drawRagnarockCountdownModeRow(GuiGraphicsExtractor g, int x, int y, int w) {
		RagnarockCountdownMode current = RagnarockCountdownMode.parse(Config.ragnarockCountdownMode);
		int textX = x + 8;
		int textW = Math.max(20, w - 16);
		List<String> labelLines = wrapText(this.font, I18n.ragCountdownMode(), textW);
		List<String> descLines = wrapText(this.font, I18n.ragCountdownModeDesc(), textW);
		int labelY = y + 5;
		int descY = labelY + labelLines.size() * LINE_STEP + 1;
		int optionsY = descY + descLines.size() * LINE_STEP + 4;
		int optionH = 18;
		int optionGap = 3;
		int h = (optionsY - y) + 3 * optionH + 2 * optionGap + 7;
		drawRound(g, x, y, w, h, PANEL);
		drawOutline(g, x, y, w, h, 0xFF2A2D31);
		drawWrappedLines(g, this.font, labelLines, textX, labelY, TEXT);
		drawWrappedLines(g, this.font, descLines, textX, descY, MUTED);
		int oy = optionsY;
		oy = drawRagnarockModeOption(g, x + 8, oy, w - 16, optionH,
				I18n.ragCountdownFirst3(), current == RagnarockCountdownMode.FIRST_3S, 332);
		oy = drawRagnarockModeOption(g, x + 8, oy, w - 16, optionH,
				I18n.ragCountdownOne(), current == RagnarockCountdownMode.ONE_SECOND, 333);
		drawRagnarockModeOption(g, x + 8, oy, w - 16, optionH,
				I18n.ragCountdownEach(), current == RagnarockCountdownMode.EACH_SECOND, 334);
		return y + h + 4;
	}

	private int drawRagnarockModeOption(GuiGraphicsExtractor g, int x, int y, int w, int h,
			String label, boolean selected, int action) {
		drawRound(g, x, y, w, h, selected ? 0xFF3E2454 : 0xFF202226);
		drawOutline(g, x, y, w, h, selected ? ACCENT : 0xFF3A3A3A);
		if (selected) g.fill(x + 1, y + 2, x + 3, y + h - 2, ACCENT);
		Paint.fittedText(g, this.font, label, x + 8, y + 5, Math.max(10, w - 16),
				selected ? TEXT : 0xFFCFCFCF, false, 0);
		clicks.add(new Rect(x, y, w, h, action));
		return y + h + 3;
	}

	private int drawRagnarockSoundRow(GuiGraphicsExtractor g, int x, int y, int w) {
		int rowH = 26;
		drawRound(g, x, y, w, rowH, PANEL);
		drawOutline(g, x, y, w, rowH, 0xFF2A2D31);
		Paint.fittedText(g, this.font, I18n.ragSound(), x + 8, y + 9, 48, TEXT, false, 0);
		int playW = Math.max(34, this.font.width(I18n.ragPlay()) + 12);
		int playX = x + w - playW - 6;
		int btnY = y + 4;
		drawButton(g, playX, btnY, playW, 18, I18n.ragPlay(), false, 312);
		int navW = 18;
		int prevX = x + 58;
		int nextX = playX - 6 - navW;
		drawButton(g, prevX, btnY, navW, 18, "<", false, 310);
		drawButton(g, nextX, btnY, navW, 18, ">", false, 311);
		int labelX = prevX + navW + 6;
		int labelMax = Math.max(20, nextX - 6 - labelX);
		String key = RagnarockSound.byKey(Config.ragnarockSound).key();
		Paint.centeredFittedText(g, this.font, key, labelX + labelMax / 2, y + 9, labelMax, 0xFFEBD7FF, false, 0);
		return y + rowH + 4;
	}

	/** Ragnarock tab has its own edit boxes; place them before the parent renders them. */

	/** Number of history rows that fit in the available list height (capped at 7). */
	static int historyMaxVisible(int visibleH, int rowStep) {
		if (rowStep <= 0) return 1;
		return Math.min(7, Math.max(1, visibleH / rowStep));
	}

	/** History list. Duplicated controls on left, deleted controls on right. + then -. Scrollable (no pages). */
	private void drawHistory(GuiGraphicsExtractor g, int x, int y, int w) {
		historyRowNames.clear();
		// Scope toggle (Sesion / Total)
		boolean session = historyScope == CoinHistory.Scope.SESSION;
		 
int sessionW = Math.max(64, this.font.width(I18n.session()) + 14);
int totalW = Math.max(52, this.font.width(I18n.total()) + 14);
		drawScopeButton(g, x, y, sessionW, 16, I18n.session(), session, 107);
		drawScopeButton(g, x + sessionW + 4, y, totalW, 16, I18n.total(), !session, 108);
		String scopeHint = session ? I18n.sinceOpened() : I18n.allSaved();
		int hintX = x + sessionW + 4 + totalW + 8;
		String copyHint = I18n.clickToCopy();
		List<String> copyLines = splitIntoTwoLines(this.font, copyHint);
		int copyWidest = 1;
		for (String line : copyLines) copyWidest = Math.max(copyWidest, this.font.width(line));
		int copyMaxW = Math.max(60, Math.round(w * 0.44f));
		float copyScale = 1.35f;
		if (copyWidest * copyScale > copyMaxW) copyScale = copyMaxW / (float) copyWidest;
		copyScale = Math.max(0.65f, copyScale);
		int copyDrawW = Math.round(copyWidest * copyScale);
		int copyRight = x + w - 2;
		int copyLeft = copyRight - copyDrawW;
		int hintMax = Math.max(1, copyLeft - 8 - hintX);
		Paint.fittedText(g, this.font, scopeHint, hintX, y + 4, hintMax, MUTED, false, 0);
		// Light-green copy hint, right-aligned and wrapped to 2 lines when needed.
		int copyLineStep = Math.max(8, Math.round(9.5f * copyScale));
		int copyBlockH = copyLines.size() * copyLineStep;
		int copyY = y + Math.max(0, (16 - copyBlockH) / 2);
		for (int li = 0; li < copyLines.size(); li++) {
			String line = copyLines.get(li);
			int lineW = Math.round(this.font.width(line) * copyScale);
			g.pose().pushMatrix();
			g.pose().translate(copyRight - lineW, copyY + li * copyLineStep);
			g.pose().scale(copyScale, copyScale);
			Paint.text(g, this.font, line, 0, 0, 0xFF9FE6A8, false, 0);
			g.pose().popMatrix();
		}

		int listY = y + 30;

		List<CoinHistory.Entry> entries = historyEntries();
		boolean showControls = (historyScope == CoinHistory.Scope.TOTAL);
		int rowH = showControls ? 26 : 25;
		int rowStep = showControls ? 28 : 27;
		int listBottom = my() + MENU_H - 34;
		int visibleH = Math.max(0, listBottom - listY);
		// Up to 7 items visible at the same time (fills the available height).
		int maxVisible = historyMaxVisible(visibleH, rowStep);
		int maxScroll = Math.max(0, entries.size() - maxVisible);
		historyPage = Math.max(0, Math.min(historyPage, maxScroll)); // reused as scroll offset
		int from = historyPage;
		int to = Math.min(entries.size(), from + maxVisible);
		if (maxScroll > 0) {
			registerContentScrollbar(KIND_HISTORY, listY, listBottom - 4, historyPage, maxScroll,
					maxVisible / (float) Math.max(maxVisible, entries.size()));
		}

		if (entries.isEmpty()) {
			Paint.fittedText(g, this.font, session ? I18n.noResultsSession() : I18n.noResultsTotal(), x + 2, listY + 8, Math.max(10, w - 4), MUTED, false, 0);
			Paint.fittedText(g, this.font, I18n.savedAutomatically(), x + 2, listY + 22, Math.max(10, w - 4), 0xFF888888, false, 0);
		} else {
			for (int i = from; i < to; i++) {
				CoinHistory.Entry e = entries.get(i);
				int rowIndex = i - from;
				int ry = listY + rowIndex * rowStep;
				drawRound(g, x, ry, w, rowH, PANEL);
				drawOutline(g, x, ry, w, rowH, 0xFF2A2D31);

				String countLabel = "x" + e.total();
				Paint.text(g, this.font, countLabel, x + 7, ry + 3, 0xFFFFFFFF, true, 0xAA000000);
				historyRowNames.add(e.name());
				int idxRow = historyRowNames.size() - 1;
				int starX = x + 8;
				int starY = ry + 14;
				drawStar(g, starX, starY, CoinHistory.isFavorite(e.name()));
				// Added before the copy-row hitbox so the star wins when clicked.
				clicks.add(new Rect(starX - 2, starY - 2, STAR_DRAW_SIZE + 4, STAR_DRAW_SIZE + 4, 180 + idxRow));

				int nameX = x + 38;
				int nameMax = w - (showControls ? 56 : 46);
				Paint.fittedText(g, this.font, e.name(), nameX, ry + 3, Math.max(10, nameMax), e.color(), false, 0);

				String dup = I18n.duplicated() + " (" + e.duplicated() + ") " + e.duplicatePercent() + "%";
				String del = I18n.deleted() + " (" + e.deleted() + ") " + e.deletePercent() + "%";

				if (showControls) {
					int by = ry + 13;
					int bW = 10;
					int bH = 10;
					int gap = 2;

					boolean pendMinusDup = e.name().equals(pendingMinusDupName);
					boolean pendPlusDup = e.name().equals(pendingPlusDupName);
					boolean pendMinusDel = e.name().equals(pendingMinusDelName);
					boolean pendPlusDel = e.name().equals(pendingPlusDelName);
					boolean pendDel = e.name().equals(pendingDeleteHistoryName);

					// Left: duplicated (+ then -)
					int leftPlusX = x + 38;
					int leftMinusX = leftPlusX + bW + gap;
					drawMiniButton(g, leftPlusX, by, bW, bH, "+", pendPlusDup, true);
					drawMiniButton(g, leftMinusX, by, bW, bH, "-", pendMinusDup, false);
					clicks.add(new Rect(leftPlusX, by, bW, bH, 140 + idxRow));  // + duplicated
					clicks.add(new Rect(leftMinusX, by, bW, bH, 150 + idxRow)); // - duplicated
					int dupTextX = leftMinusX + bW + 4;

					// Right side: reserve space for deleted group
					int rightAreaW = (w / 2) - 10;
					int rightPlusX = x + w - rightAreaW;
					int rightMinusX = rightPlusX + bW + gap;
					int delTextX = rightMinusX + bW + 4;
					int delMax = Math.max(20, x + w - delTextX - 18);
					int dupMax = Math.max(20, rightPlusX - 8 - dupTextX);

					Paint.fittedText(g, this.font, dup, dupTextX, ry + 14, dupMax, 0xFF66DD77, false, 0);
					Paint.fittedText(g, this.font, del, delTextX, ry + 14, delMax, 0xFFDD6666, false, 0);
					drawMiniButton(g, rightPlusX, by, bW, bH, "+", pendPlusDel, true);
					drawMiniButton(g, rightMinusX, by, bW, bH, "-", pendMinusDel, false);
					clicks.add(new Rect(rightPlusX, by, bW, bH, 160 + idxRow));  // + deleted
					clicks.add(new Rect(rightMinusX, by, bW, bH, 170 + idxRow)); // - deleted

					// Copy row: add first, buttons added after so buttons win (reverse hit-test).
					clicks.add(new Rect(x, ry, w - 16, rowH, 130 + rowIndex));

					// delete whole item
					int bxX = x + w - 14;
					drawMiniButton(g, bxX, ry + 2, 11, 10, "x", pendDel, false);
					clicks.add(new Rect(bxX, ry + 2, 11, 10, 120 + idxRow));
				} else {
					int leftMax = Math.max(20, (w - 50) / 2);
					Paint.fittedText(g, this.font, dup, x + 38, ry + 14, leftMax, 0xFF66DD77, false, 0);
					int leftW = Math.min(this.font.width(dup), leftMax);
					int delX = x + 38 + leftW + 10;
					int delMax = Math.max(20, x + w - delX - 8);
					Paint.fittedText(g, this.font, del, delX, ry + 14, delMax, 0xFFDD6666, false, 0);
					clicks.add(new Rect(x, ry, w, rowH, 130 + rowIndex));
				}
			}
		}

		// Bottom row: search box bottom-left; delete-all moved right (before the close button).
		int navY = my() + MENU_H - 18 - 10;
		int searchBoxW = 156;
		if (historySearchBox != null) {
			historySearchBox.setX(x + 20);
			historySearchBox.setY(navY + 1);
			historySearchBox.setWidth(searchBoxW);
			historySearchBox.setHeight(16);
			historySearchBox.setVisible(true);
		}
		drawSearchIcon(g, x + 12, navY + 8, 0xFFD8C8FF);
		if (pendingDeleteHistoryName == null && pendingPlusDupName == null && pendingMinusDupName == null && pendingPlusDelName == null && pendingMinusDelName == null && !confirmClearHistory) {
			String clearLabel = I18n.deleteAll();
			int clearW = Math.max(84, this.font.width(clearLabel) + 14);
			int closeW = Math.max(68, this.font.width(I18n.close()) + 16);
			int closeStart = mx() + MENU_W - closeW - 10;
			int clearX = closeStart - clearW - 8;
			drawDangerButton(g, clearX, navY, clearW, 17, clearLabel, 106);
		}

		// Copy toast
		if (copyToastUntil > System.currentTimeMillis() && copyToast != null && !copyToast.isEmpty()) {
			int tw = this.font.width(copyToast);
			Paint.text(g, this.font, copyToast, x + w - tw, navY - 12, 0xFFBFE8C2, false, 0);
		}

		// Confirmation popups
		if (pendingDeleteHistoryName != null) {
			drawConfirmPopup(g, I18n.deleteItem(), I18n.deleteItemBody(session), 111, 112);
		} else if (pendingPlusDupName != null) {
			drawConfirmPopup(g, I18n.addItem(), I18n.addDupBody(session), 190, 191);
		} else if (pendingMinusDupName != null) {
			drawConfirmPopup(g, I18n.removeOneItem(), I18n.removeDupBody(session), 192, 193);
		} else if (pendingPlusDelName != null) {
			drawConfirmPopup(g, I18n.addItem(), I18n.addDelBody(session), 194, 195);
		} else if (pendingMinusDelName != null) {
			drawConfirmPopup(g, I18n.removeOneItem(), I18n.removeDelBody(session), 196, 197);
		} else if (confirmClearHistory) {
			drawConfirmPopup(g, I18n.clearHistoryTitle(), I18n.clearHistoryBody(session), 109, 110);
		}
	}

	/** Splits a short hint into at most two balanced lines (by rendered width). */
	private static List<String> splitIntoTwoLines(net.minecraft.client.gui.Font font, String text) {
		if (text == null || text.isBlank()) return List.of("");
		String[] words = text.trim().split("\\s+");
		if (words.length <= 1) return List.of(words[0]);
		List<String> best = null;
		int bestWidth = Integer.MAX_VALUE;
		for (int split = 1; split < words.length; split++) {
			String first = String.join(" ", java.util.Arrays.copyOfRange(words, 0, split));
			String second = String.join(" ", java.util.Arrays.copyOfRange(words, split, words.length));
			int width = Math.max(font.width(first), font.width(second));
			if (width < bestWidth) {
				bestWidth = width;
				best = List.of(first, second);
			}
		}
		return best == null ? List.of(text) : best;
	}

	/** Draws the favorite star texture (full = favorite, empty = not favorite). */
	private static void drawStar(GuiGraphicsExtractor g, int x, int y, boolean filled) {
		RenderCompat.blit(g, filled ? STAR_FULL_TEXTURE : STAR_EMPTY_TEXTURE,
				x, y, 0f, 0f, STAR_DRAW_SIZE, STAR_DRAW_SIZE,
				STAR_TEX_SIZE, STAR_TEX_SIZE, STAR_TEX_SIZE, STAR_TEX_SIZE, 0xFFFFFFFF);
	}

	private static boolean hasShiftDown() {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		return mc != null && mc.hasShiftDown();
	}

	private void drawConfirmPopup(GuiGraphicsExtractor g, String title, String body, int yesAction, int noAction) {
		String hint = I18n.holdShiftIgnoreWarning();
		int pw = Math.max(300, Math.min(420, Math.max(this.font.width(title), Math.max(this.font.width(body), this.font.width(hint))) + 28));
		int ph = 74;
		int px = mx() + SIDEBAR_W + PAD + ((MENU_W - SIDEBAR_W - PAD * 2) - pw) / 2;
		int py = my() + 92;
		// dim content area behind popup
		g.fill(mx() + SIDEBAR_W + 1, my() + 36, mx() + MENU_W - 1, my() + MENU_H - 30, 0x88000000);
		drawRound(g, px, py, pw, ph, 0xFF1D1F24);
		drawOutline(g, px, py, pw, ph, 0xFFB06CFF);
		Paint.fittedText(g, this.font, title, px + 10, py + 8, pw - 20, 0xFFFFE6A8, true, 0xAA000000);
		Paint.fittedText(g, this.font, body, px + 10, py + 22, pw - 20, MUTED, false, 0);
		Paint.fittedText(g, this.font, hint, px + 10, py + 36, pw - 20, 0xFF9A9A9A, false, 0);
		int yesW = Math.max(34, this.font.width(I18n.yes()) + 10);
		int noW = Math.max(34, this.font.width(I18n.no()) + 10);
		drawButton(g, px + pw - yesW - noW - 14, py + ph - 22, yesW, 16, I18n.yes(), true, yesAction);
		drawButton(g, px + pw - noW - 8, py + ph - 22, noW, 16, I18n.no(), false, noAction);
	}
	private void drawScopeButton(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean selected, int action) {
		drawRound(g, x, y, w, h, selected ? 0xFF5A2F7A : 0xFF202226);
		drawOutline(g, x, y, w, h, selected ? ACCENT : 0xFF3A3A3A);
		Paint.centeredFittedText(g, this.font, label, x + w / 2, y + 4, Math.max(8, w - 4),
				selected ? 0xFFF5E9FF : 0xFFBDBDBD, false, 0);
		clicks.add(new Rect(x, y, w, h, action));
	}

	private void drawTab(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean selected, int action) {
		int bg = selected ? 0xFF2A1F33 : 0xFF151719;
		int border = selected ? 0xFF7A45A8 : 0xFF2A2A2A;
		drawRound(g, x, y, w, h, bg);
		drawOutline(g, x, y, w, h, border);
		if (selected) g.fill(x + 1, y + 2, x + 3, y + h - 2, ACCENT);
		Paint.centeredFittedText(g, this.font, label, x + w / 2 + 1, y + 6, Math.max(8, w - 18),
				selected ? TEXT : 0xFFCFCFCF, false, 0);
		clicks.add(new Rect(x, y, w, h, action));
	}

	private void drawDrops(GuiGraphicsExtractor g, int x, int y, int w) {
		java.util.List<ItemCatalog.Category> cats = ItemCatalog.categories();
		int bottomRowY = my() + MENU_H - 18 - 10;
		int searchX = x;
		int searchBoxW = 156;
		if (dropsSearchBox != null) {
			dropsSearchBox.setX(searchX + 20);
			dropsSearchBox.setY(bottomRowY + 1);
			dropsSearchBox.setWidth(searchBoxW);
			dropsSearchBox.setHeight(16);
			dropsSearchBox.setVisible(true);
		}
		// Magnifier: new texture, same size as the old icon, moved 2px further left.
		drawSearchIcon(g, searchX + 10, bottomRowY + 8, 0xFFD8C8FF);

		if (cats.isEmpty()) { visibleDrops.clear(); return; }
		dropsCat = Math.max(0, Math.min(dropsCat, cats.size() - 1));
		ItemCatalog.Category cat = cats.get(dropsCat);
		java.util.List<ItemCatalog.Group> groups = cat.groups();
		if (groups.isEmpty()) { visibleDrops.clear(); return; }
		dropsGroup = Math.max(0, Math.min(dropsGroup, groups.size() - 1));
		ItemCatalog.Group group = groups.get(dropsGroup);

		boolean searching = !Config.normItem(dropQuery).isEmpty();
		java.util.List<ItemCatalog.Item> items;
		String groupSource;
		if (searching) {
			// Only re-run the catalog search when the query actually changed.
			String q = dropQuery == null ? "" : dropQuery;
			if (!q.equals(cachedSearchQuery)) {
				cachedSearchResults = ItemCatalog.search(q);
				cachedSearchQuery = q;
			}
			items = cachedSearchResults;
			groupSource = "";
		} else {
			items = group.items();
			groupSource = group.source() == null ? "" : group.source();
		}
		if (shownDropItems != items) {
			visibleDrops.clear();
			visibleDrops.addAll(items);
			shownDropItems = items;
		}

		// Top controls: category/group selectors + enable/disable all
		boolean showGroupNav = groups.size() > 1;
		int rowY = y;
		drawSmallNav(g, x, rowY, w, cat.name(), 200, 201);
		rowY += 20;
		if (showGroupNav) {
			drawSmallNav(g, x, rowY, w, group.name(), 202, 203);
			rowY += 22;
		}

		int enabled = 0;
		for (ItemCatalog.Item it : items) if (Config.isItemEnabled(it.name())) enabled++;
		String count = I18n.enabledCount(enabled, items.size());
		// right side buttons
		int allW2 = Math.max(80, this.font.width(I18n.selectAll()) + 12);
		int noneW2 = Math.max(90, this.font.width(I18n.deselectAll()) + 12);
		int bxNone = x + w - noneW2;
		int bxAll = bxNone - 4 - allW2;
		Paint.fittedText(g, this.font, count, x + 2, rowY + 4, Math.max(20, bxAll - 6 - (x + 2)), MUTED, false, 0);
		drawMiniActionButton(g, bxAll, rowY, allW2, 16, I18n.selectAll(), true, 204);
		drawMiniActionButton(g, bxNone, rowY, noneW2, 16, I18n.deselectAll(), false, 205);
		rowY += 20;

		// Scrollable list (no page arrows)
		int rowH = 18;
		int rowStep = 20;
		int listBottom = my() + MENU_H - 34;
		int visibleH = Math.max(0, listBottom - rowY);
		int maxVisible = Math.max(1, visibleH / rowStep);
		int maxScroll = Math.max(0, items.size() - maxVisible);
		dropsScroll = Math.max(0, Math.min(dropsScroll, maxScroll));
		int from = dropsScroll;
		int to = Math.min(items.size(), from + maxVisible);
		if (maxScroll > 0) {
			registerContentScrollbar(KIND_DROPS, rowY, listBottom - 4, dropsScroll, maxScroll,
					maxVisible / (float) Math.max(maxVisible, items.size()));
		}

		for (int i = from; i < to; i++) {
			ItemCatalog.Item it = items.get(i);
			int idxVisible = i - from;
			int ry = rowY + idxVisible * rowStep;
			boolean on = Config.isItemEnabled(it.name());
			String src = it.source() == null ? "" : it.source();
			if (src.isEmpty()) src = groupSource;
			drawDropRow(g, x, ry, w, rowH, it.name(), src, on, 400 + i);
		}

		if (items.isEmpty() && searching) {
			Paint.fittedText(g, this.font, I18n.noSearchResults(), x + 2, rowY + 8, Math.max(10, w - 4), MUTED, false, 0);
		}

		// Bottom hint to the right of the search field (search stays bottom-left, aligned with Close).
		int hintX = searchX + 20 + searchBoxW + 10;
		int closeW = Math.max(68, this.font.width(I18n.close()) + 16);
		int infoRight = x + w - closeW - 8;
		int hintMax = infoRight - hintX;
		if (hintMax > 40) {
			Paint.fittedText(g, this.font, I18n.clickToToggle(), hintX, bottomRowY + 5, hintMax, 0xFF888888, false, 0);
		}
	}

	private static void drawSearchIcon(GuiGraphicsExtractor g, float cx, float cy, int color) {
		int dx = Math.round(cx - SEARCH_DRAW_SIZE / 2f);
		int dy = Math.round(cy - SEARCH_DRAW_SIZE / 2f);
		if (RenderCompat.blit(g, SEARCH_ICON_TEXTURE, dx, dy, 0f, 0f,
				SEARCH_DRAW_SIZE, SEARCH_DRAW_SIZE,
				SEARCH_TEX_SIZE, SEARCH_TEX_SIZE, SEARCH_TEX_SIZE, SEARCH_TEX_SIZE, 0xFFFFFFFF)) {
			return;
		}
		// Fallback magnifying glass: ring + handle, centered on (cx, cy).
		Paint.ellipse(g, cx, cy, 5.5f, 5.5f, color);
		Paint.ellipse(g, cx, cy, 3.6f, 3.6f, BG);
		for (int i = 0; i < 3; i++) {
			int x1 = Math.round(cx + 3.5f + i);
			int y1 = Math.round(cy + 3.5f + i);
			g.fill(x1, y1, x1 + 2, y1 + 2, color);
		}
	}

	private void drawSmallNav(GuiGraphicsExtractor g, int x, int y, int w, String label, int prevAction, int nextAction) {
		drawButton(g, x, y, 20, 16, "<", false, prevAction);
		drawButton(g, x + w - 20, y, 20, 16, ">", false, nextAction);
		Paint.centeredFittedText(g, this.font, label, x + w / 2, y + 4, Math.max(10, w - 52), TEXT, false, 0);
	}

	private void drawMiniActionButton(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean positive, int action) {
		drawRound(g, x, y, w, h, positive ? 0xFF1E3320 : 0xFF331E1E);
		drawOutline(g, x, y, w, h, positive ? 0xFF3E6A42 : 0xFF6A3E3E);
		Paint.centeredFittedText(g, this.font, label, x + w / 2, y + 4, Math.max(8, w - 8),
				positive ? 0xFF9FE09F : 0xFFE09F9F, false, 0);
		clicks.add(new Rect(x, y, w, h, action));
	}

		private void drawDropRow(GuiGraphicsExtractor g, int x, int y, int w, int h, String name, String source, boolean on, int action) {
		drawRound(g, x, y, w, h, on ? 0xFF1C241D : PANEL);
		drawOutline(g, x, y, w, h, on ? 0xFF3C6A42 : 0xFF2A2D31);
		// checkbox
		int cb = 10;
		int cx = x + 6;
		int cy = y + (h - cb) / 2;
		drawRound(g, cx, cy, cb, cb, on ? 0xFF2E6A36 : 0xFF202226);
		drawOutline(g, cx, cy, cb, cb, on ? 0xFF7FE07F : 0xFF555555);
		if (on) {
			// Verified checkmark (Unicode escape keeps the source encoding-safe).
			Paint.text(g, this.font, "\u2714", cx + 1, cy + 0, 0xFFDFFFE0, false, 0);
		}
		int nameX = cx + cb + 8;
		String src = (source == null) ? "" : source;
		int srcMax = Math.max(40, w / 3);
		int srcRealW = src.isEmpty() ? 0 : Math.min(srcMax, this.font.width(src));
		int srcX = x + w - srcRealW - 6;
		int nameMax = Math.max(20, (src.isEmpty() ? (x + w - 8) : (srcX - 8)) - nameX);
		int color = Rarity.argb(name, 1f);
		Paint.fittedText(g, this.font, name, nameX, y + 5, nameMax, color, false, 0);
		if (!src.isEmpty()) Paint.fittedText(g, this.font, src, srcX, y + 5, srcMax, 0xFF8A8A8A, false, 0);
		clicks.add(new Rect(x, y, w, h, action));
	}

	private void toggleDropByIndex(int itemIndex) {
		if (itemIndex < 0 || itemIndex >= visibleDrops.size()) return;
		String name = visibleDrops.get(itemIndex).name();
		Config.toggleItem(name);
		Config.save();
	}

	private void toggleAllDrops(boolean enable) {
		for (ItemCatalog.Item it : visibleDrops) {
			Config.setItemEnabled(it.name(), enable);
		}
		Config.save();
	}

	/** Wraps text to lines that fit maxWidth (breaking long words by character if needed). */
	private static List<String> wrapText(net.minecraft.client.gui.Font font, String text, int maxWidth) {
		List<String> lines = new ArrayList<>();
		if (text == null || text.isEmpty()) {
			lines.add("");
			return lines;
		}
		if (maxWidth <= 0) {
			lines.add(text);
			return lines;
		}
		String trimmed = text.trim();
		if (trimmed.isEmpty()) {
			lines.add("");
			return lines;
		}
		StringBuilder line = new StringBuilder();
		for (String word : trimmed.split("\\s+")) {
			String candidate = line.length() == 0 ? word : line + " " + word;
			if (font.width(candidate) <= maxWidth) {
				line.setLength(0);
				line.append(candidate);
				continue;
			}
			if (line.length() > 0) {
				lines.add(line.toString());
				line.setLength(0);
			}
			if (font.width(word) <= maxWidth) {
				line.append(word);
				continue;
			}
			StringBuilder chunk = new StringBuilder();
			for (int i = 0; i < word.length(); i++) {
				char c = word.charAt(i);
				if (chunk.length() > 0 && font.width(chunk.toString() + c) > maxWidth) {
					lines.add(chunk.toString());
					chunk.setLength(0);
				}
				chunk.append(c);
			}
			line.append(chunk);
		}
		if (line.length() > 0) lines.add(line.toString());
		if (lines.isEmpty()) lines.add("");
		return lines;
	}

	private static int drawWrappedLines(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, List<String> lines,
			int x, int y, int color) {
		int ly = y;
		for (String line : lines) {
			Paint.text(g, font, line, x, ly, color, false, 0);
			ly += LINE_STEP;
		}
		return ly;
	}

	private int drawToggleRow(GuiGraphicsExtractor g, int x, int y, int w, String label, String desc, boolean on, int action) {
		int pillW = 42;
		int pillH = 14;
		int px = x + w - pillW - 10;
		int textX = x + 8;
		int textW = Math.max(20, px - 8 - textX);
		List<String> labelLines = wrapText(this.font, label, textW);
		List<String> descLines = wrapText(this.font, desc, textW);
		int descStart = 5 + labelLines.size() * LINE_STEP + 1;
		int h = descStart + descLines.size() * LINE_STEP + 2;
		drawRound(g, x, y, w, h, PANEL);
		drawOutline(g, x, y, w, h, 0xFF2A2D31);
		drawWrappedLines(g, this.font, labelLines, textX, y + 5, TEXT);
		drawWrappedLines(g, this.font, descLines, textX, y + descStart, MUTED);

		int py = y + 8;
		int bg = on ? 0xFF2E6A36 : 0xFF6A2E2E;
		int border = on ? 0xFF7FE07F : 0xFFE07F7F;
		int fg = on ? 0xFFDFFFE0 : 0xFFFFE0E0;
		drawRound(g, px, py, pillW, pillH, bg);
		drawOutline(g, px, py, pillW, pillH, border);
		String state = on ? I18n.on() : I18n.off();
		int tw = this.font.width(state);
		Paint.text(g, this.font, state, px + (pillW - tw) / 2, py + 3, fg, false, 0);
		clicks.add(new Rect(x, y, w, h, action));
		return y + h + 4;
	}

	private int drawSliderRow(GuiGraphicsExtractor g, int x, int y, int w, String label, String desc, int value, int max, String suffix, int action) {
		return drawRangeSliderRow(g, x, y, w, label, desc, value, 0, max, suffix, action);
	}

	private int drawRangeSliderRow(GuiGraphicsExtractor g, int x, int y, int w, String label, String desc,
			int value, int min, int max, String suffix, int action) {
		int clamped = Math.max(min, Math.min(max, value));
		return drawRangeSliderRowWithValue(g, x, y, w, label, desc, clamped, min, max, clamped + suffix, action);
	}

	private int drawRangeSliderRowWithValue(GuiGraphicsExtractor g, int x, int y, int w, String label, String desc,
			int clamped, int min, int max, String vv, int action) {
		int valueW = this.font.width(vv);
		int textX = x + 8;
		int textW = Math.max(20, (x + w - 8 - valueW - 8) - textX);
		List<String> labelLines = wrapText(this.font, label, textW);
		List<String> descLines = wrapText(this.font, desc, textW);
		int descStart = 5 + labelLines.size() * LINE_STEP + 1;
		int textBottom = descStart + descLines.size() * LINE_STEP - 2;
		int trackRelY = textBottom + 3;
		int h = textBottom + 12;
		drawRound(g, x, y, w, h, PANEL);
		drawOutline(g, x, y, w, h, 0xFF2A2D31);
		drawWrappedLines(g, this.font, labelLines, textX, y + 5, TEXT);
		Paint.text(g, this.font, vv, x + w - valueW - 8, y + 5, 0xFFEBD7FF, false, 0);
		drawWrappedLines(g, this.font, descLines, textX, y + descStart, MUTED);

		int trackX = x + 10;
		int trackY = y + trackRelY;
		int trackW = w - 20;
		int trackH = 4;
		g.fill(trackX, trackY, trackX + trackW, trackY + trackH, 0xFF2E2F33);
		float pct = max <= min ? 0f : ((clamped - min) / (float) (max - min));
		int fillW = Math.round(trackW * pct);
		g.fill(trackX, trackY, trackX + fillW, trackY + trackH, ACCENT);
		int knobX = trackX + fillW - 2;
		g.fill(knobX, trackY - 2, knobX + 4, trackY + trackH + 2, 0xFFF6EEFF);
		drawOutline(g, knobX, trackY - 2, 4, trackH + 4, 0xFF7A45A8);

		clicks.add(new Rect(x, y, w, h, action));
		return y + h + 4;
	}

	/** Femme Soule volume slider with a small Play button to preview the spawn sound. */
	private int drawFemmeVolumeRow(GuiGraphicsExtractor g, int x, int y, int w) {
		int clamped = Math.max(0, Math.min(100, Config.femmeVolumePercent));
		String vv = clamped + "%";
		int valueW = this.font.width(vv);
		String playLabel = I18n.femmePlay();
		int playW = Math.max(34, this.font.width(playLabel) + 12);
		int playH = 16;
		int playX = x + w - playW - 6;
		int playY = y + 2;
		int valueX = playX - 6 - valueW;
		int textX = x + 8;
		int textW = Math.max(20, valueX - 8 - textX);
		List<String> labelLines = wrapText(this.font, I18n.femmeVolume(), textW);
		List<String> descLines = wrapText(this.font, I18n.femmeVolumeDesc(), textW);
		int descStart = 5 + labelLines.size() * LINE_STEP + 1;
		int textBottom = descStart + descLines.size() * LINE_STEP - 2;
		int trackRelY = textBottom + 3;
		int h = textBottom + 12;
		drawRound(g, x, y, w, h, PANEL);
		drawOutline(g, x, y, w, h, 0xFF2A2D31);
		drawWrappedLines(g, this.font, labelLines, textX, y + 5, TEXT);
		Paint.text(g, this.font, vv, valueX, y + 5, 0xFFEBD7FF, false, 0);
		drawWrappedLines(g, this.font, descLines, textX, y + descStart, MUTED);

		// Play button is registered before the slider row so its click wins over the drag surface.
		drawButton(g, playX, playY, playW, playH, playLabel, false, 314);

		int trackX = x + 10;
		int trackY = y + trackRelY;
		int trackW = w - 20;
		int trackH = 4;
		g.fill(trackX, trackY, trackX + trackW, trackY + trackH, 0xFF2E2F33);
		float pct = clamped / 100f;
		int fillW = Math.round(trackW * pct);
		g.fill(trackX, trackY, trackX + fillW, trackY + trackH, ACCENT);
		int knobX = trackX + fillW - 2;
		g.fill(knobX, trackY - 2, knobX + 4, trackY + trackH + 2, 0xFFF6EEFF);
		drawOutline(g, knobX, trackY - 2, 4, trackH + 4, 0xFF7A45A8);

		clicks.add(new Rect(x, y, w, h, 313));
		return y + h + 4;
	}

	private int drawInfoRow(GuiGraphicsExtractor g, int x, int y, int w, String label, String value) {
		int valueW = this.font.width(value);
		int textX = x + 8;
		int labelW = Math.max(20, w - valueW - 24);
		List<String> labelLines = wrapText(this.font, label, labelW);
		int h = 24 + (labelLines.size() - 1) * LINE_STEP;
		drawRound(g, x, y, w, h, PANEL_SOFT);
		drawOutline(g, x, y, w, h, 0xFF25282C);
		drawWrappedLines(g, this.font, labelLines, textX, y + 8, 0xFFDADADA);
		Paint.text(g, this.font, value, x + w - 8 - valueW, y + 8, 0xFFD2B3FF, false, 0);
		return y + h + 4;
	}

	private void drawMiniButton(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean pending, boolean positive) {
		int bg = pending ? (positive ? 0xFF2E5A2E : 0xFF6A2A2A) : (positive ? 0xFF1E3320 : 0xFF331E1E);
		int border = pending ? (positive ? 0xFF7FE07F : 0xFFFF7777) : (positive ? 0xFF3E6A42 : 0xFF6A3E3E);
		int fg = pending ? (positive ? 0xFFCCFFCC : 0xFFFFCCCC) : (positive ? 0xFF8FE08F : 0xFFE08F8F);
		drawRound(g, x, y, w, h, bg);
		drawOutline(g, x, y, w, h, border);
		int tw = this.font.width(label);
		int tx = x + (w - tw) / 2;
		int ty = y + (h - 8) / 2;
		Paint.text(g, this.font, label, tx, ty, fg, false, 0);
	}

	private void drawDangerButton(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, int action) {
		drawRound(g, x, y, w, h, 0xFF5A1F1F);
		drawOutline(g, x, y, w, h, 0xFFFF5B5B);
		Paint.centeredFittedText(g, this.font, label, x + w / 2, y + 5, Math.max(10, w - 8), 0xFFFFD6D6, false, 0);
		clicks.add(new Rect(x, y, w, h, action));
	}

	private void drawLanguageButton(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean selected, int action) {
		drawRound(g, x, y, w, h, selected ? 0xFF3A2350 : 0xFF202226);
		drawOutline(g, x, y, w, h, selected ? ACCENT : 0xFF3A3A3A);
		int tw = this.font.width(label);
		Paint.text(g, this.font, label, x + (w - tw) / 2, y + 9, selected ? TEXT : 0xFFCFCFCF, false, 0);
		clicks.add(new Rect(x, y, w, h, action));
	}

	// ---------- Waypoints tab ----------

	private int wpAction(int kind, int wpId, String island) {
		int action = nextWpAction++;
		wpActions.put(action, new WpAction(kind, wpId, island));
		return action;
	}

	private void wpRegisterRect(int x, int y, int w, int h, int kind, int wpId, String island) {
		clicks.add(new Rect(x, y, w, h, wpAction(kind, wpId, island)));
	}

	private void handleWpAction(int action, int mouseX) {
		WpAction a = wpActions.get(action);
		if (a == null) return;
		Waypoints.Waypoint wp = a.wpId() >= 0 ? Waypoints.byId(a.wpId()) : null;
		switch (a.kind()) {
			case WP_COLLAPSE -> {
				String isl = a.island() == null ? IslandDetector.UNKNOWN_ISLAND : a.island();
				if (!collapsedIslands.remove(isl)) collapsedIslands.add(isl);
			}
			case WP_CREATE_CURRENT -> createWaypointAtPlayer();
			case WP_CREATE_MANUAL -> createWaypointFromFields();
			case WP_ENABLED -> {
				if (wp != null) {
					wp.enabled = !wp.enabled;
					if (wp.enabled) Waypoints.prepareOnEnable(wp);
					Waypoints.save();
				}
			}
			case WP_EXPAND -> {
				if (wp != null) {
					if (editingWaypointId == wp.id) {
						editingWaypointId = -1;
					} else {
						editingWaypointId = wp.id;
						wpBoundId = Integer.MIN_VALUE;
						wpError = "";
					}
				}
			}
			case WP_DELETE -> {
				if (wp != null) {
					boolean wasEditing = editingWaypointId == wp.id;
					Waypoints.remove(wp.id);
					if (wasEditing) {
						editingWaypointId = -1;
						wpBoundId = Integer.MIN_VALUE;
					}
				}
			}
			case WP_CIRCLE -> { if (wp != null) { wp.showCircle = !wp.showCircle; Waypoints.save(); } }
			case WP_PILLAR -> { if (wp != null) { wp.showPillar = !wp.showPillar; Waypoints.save(); } }
			case WP_PARTY -> { if (wp != null) { wp.sendParty = !wp.sendParty; Waypoints.save(); } }
			case WP_NOTE -> { if (wp != null) { wp.noteEnabled = !wp.noteEnabled; Waypoints.save(); } }
			case WP_SIZE, WP_HEIGHT, WP_HUE, WP_OPACITY, WP_COOLDOWN -> {
				wpDragging = a;
				updateWpSliderFromMouse(a, mouseX);
			}
			default -> { }
		}
	}

	private void createWaypointAtPlayer() {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		if (mc == null || mc.player == null) {
			wpError = I18n.wpNoPlayer();
			return;
		}
		double px = mc.player.getX();
		double py = mc.player.getY();
		double pz = mc.player.getZ();
		addNewWaypoint(px, py, pz);
		if (wpXBox != null) wpXBox.setValue(formatWaypointCoord(px));
		if (wpYBox != null) wpYBox.setValue(formatWaypointCoord(py));
		if (wpZBox != null) wpZBox.setValue(formatWaypointCoord(pz));
	}

	private void createWaypointFromFields() {
		Double x = parseWaypointCoord(wpXBox == null ? "" : wpXBox.getValue());
		Double y = parseWaypointCoord(wpYBox == null ? "" : wpYBox.getValue());
		Double z = parseWaypointCoord(wpZBox == null ? "" : wpZBox.getValue());
		if (x == null || y == null || z == null) {
			wpError = I18n.wpInvalidCoords();
			return;
		}
		addNewWaypoint(x, y, z);
	}

	private static Double parseWaypointCoord(String raw) {
		if (raw == null) return null;
		String s = raw.trim().replace(',', '.');
		if (s.isEmpty()) return null;
		try {
			double v = Double.parseDouble(s);
			if (!Double.isFinite(v) || Math.abs(v) > 30_000_000.0) return null;
			return v;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private void addNewWaypoint(double x, double y, double z) {
		String island = Waypoints.currentIsland();
		if (island == null) {
			try {
				island = IslandDetector.detect(net.minecraft.client.Minecraft.getInstance()).baseIsland();
			} catch (Throwable ignored) {
			}
		}
		Waypoints.Waypoint wp = Waypoints.create(Waypoints.nextDefaultName(), island, x, y, z);
		collapsedIslands.remove(wp.island == null ? IslandDetector.UNKNOWN_ISLAND : wp.island);
		editingWaypointId = wp.id;
		wpBoundId = Integer.MIN_VALUE;
		wpError = "";
	}

	private void updateWpSliderFromMouse(WpAction a, int mouseX) {
		Waypoints.Waypoint wp = Waypoints.byId(a.wpId());
		if (wp == null) return;
		int x = mx() + SIDEBAR_W + PAD;
		int trackX = x + 10;
		int trackW = ROW_W - 20;
		float t = (mouseX - trackX) / (float) trackW;
		t = Math.max(0f, Math.min(1f, t));
		switch (a.kind()) {
			case WP_SIZE -> {
				double raw = Waypoints.MIN_SIZE + t * (Waypoints.MAX_SIZE - Waypoints.MIN_SIZE);
				double v = Math.round(raw / Waypoints.SIZE_STEP) * Waypoints.SIZE_STEP;
				wp.size = Math.max(Waypoints.MIN_SIZE, Math.min(Waypoints.MAX_SIZE, v));
			}
			case WP_HEIGHT -> {
				double raw = Waypoints.MIN_PILLAR_HEIGHT + t * (Waypoints.MAX_PILLAR_HEIGHT - Waypoints.MIN_PILLAR_HEIGHT);
				double v = Math.round(raw);
				wp.pillarHeight = Math.max(Waypoints.MIN_PILLAR_HEIGHT, Math.min(Waypoints.MAX_PILLAR_HEIGHT, v));
			}
			case WP_HUE -> wp.hue = Math.min(359, Math.round(t * 360f));
			case WP_OPACITY -> wp.opacity = Math.round(t * 100f) / 100f;
			case WP_COOLDOWN -> wp.cooldownSeconds = Math.round(t * Waypoints.MAX_COOLDOWN_SECONDS);
			default -> { }
		}
	}

	private void placeWpBox(EditBox box, int bx, int by, int bw, int clipTop, int clipBottom) {
		if (box == null) return;
		box.setX(bx);
		box.setY(by);
		box.setWidth(bw);
		box.setHeight(16);
		boolean visible = by >= clipTop && by + 16 <= clipBottom;
		box.setVisible(visible);
		if (!visible && box.isFocused()) this.setFocused(null);
	}

	private int drawWaypointsTab(GuiGraphicsExtractor g, int x, int y, int w, int clipTop, int clipBottom) {
		for (EditBox box : wpBoxes()) {
			if (box != null) box.setVisible(false);
		}
		Waypoints.Waypoint edit = Waypoints.byId(editingWaypointId);
		if (edit == null) {
			editingWaypointId = -1;
			wpBoundId = Integer.MIN_VALUE;
		} else if (wpBoundId != edit.id) {
			wpBoundId = edit.id;
			if (wpNameBox != null) wpNameBox.setValue(edit.name == null ? "" : edit.name);
			if (wpMessageBox != null) wpMessageBox.setValue(edit.message == null ? "" : edit.message);
		}

		int rowY = y;
		String island = Waypoints.currentIsland();

		// Current island indicator
		drawRound(g, x, rowY, w, 22, PANEL_SOFT);
		drawOutline(g, x, rowY, w, 22, 0xFF25282C);
		Paint.fittedText(g, this.font, I18n.wpCurrentIsland(island), x + 8, rowY + 7, w - 16,
				0xFFD2B3FF, false, 0);
		rowY += 26;

		// New waypoint panel
		int panelH = 74;
		drawRound(g, x, rowY, w, panelH, PANEL);
		drawOutline(g, x, rowY, w, panelH, 0xFF2A2D31);
		Paint.text(g, this.font, I18n.wpNewTitle(), x + 8, rowY + 5, TEXT, true, 0xAA000000);
		Paint.fittedText(g, this.font, I18n.wpNewDesc(), x + 8, rowY + 17, w - 16, MUTED, false, 0);

		int fieldY = rowY + 32;
		int boxW = 88;
		int xBoxX = x + 18;
		int yBoxX = xBoxX + boxW + 18;
		int zBoxX = yBoxX + boxW + 18;
		int createW = Math.max(76, this.font.width(I18n.wpCreate()) + 18);
		int createX = zBoxX + boxW + 8;
		Paint.text(g, this.font, "X", x + 8, fieldY + 4, MUTED, false, 0);
		Paint.text(g, this.font, "Y", xBoxX + boxW + 8, fieldY + 4, MUTED, false, 0);
		Paint.text(g, this.font, "Z", yBoxX + boxW + 8, fieldY + 4, MUTED, false, 0);
		placeWpBox(wpXBox, xBoxX, fieldY, boxW, clipTop, clipBottom);
		placeWpBox(wpYBox, yBoxX, fieldY, boxW, clipTop, clipBottom);
		placeWpBox(wpZBox, zBoxX, fieldY, boxW, clipTop, clipBottom);
		drawButton(g, createX, fieldY, createW, 16, I18n.wpCreate(), true, wpAction(WP_CREATE_MANUAL, -1, null));

		int secondY = rowY + 53;
		String hereLabel = I18n.wpCreateHere();
		int hereW = Math.max(104, this.font.width(hereLabel) + 18);
		drawButton(g, x + 8, secondY, hereW, 16, hereLabel, true, wpAction(WP_CREATE_CURRENT, -1, null));
		if (wpError != null && !wpError.isEmpty()) {
			Paint.fittedText(g, this.font, wpError, x + 16 + hereW, secondY + 4,
					Math.max(20, w - hereW - 24), 0xFFFF8A8A, false, 0);
		}
		rowY += panelH + 4;

		// Grouped list
		Map<String, List<Waypoints.Waypoint>> groups = Waypoints.grouped();
		if (groups.isEmpty()) {
			drawRound(g, x, rowY, w, 34, PANEL_SOFT);
			drawOutline(g, x, rowY, w, 34, 0xFF25282C);
			Paint.centeredFittedText(g, this.font, I18n.wpEmpty(), x + w / 2, rowY + 6, w - 16, TEXT, false, 0);
			Paint.centeredFittedText(g, this.font, I18n.wpEmptyHint(), x + w / 2, rowY + 18, w - 16, MUTED, false, 0);
			rowY += 38;
		}
		for (Map.Entry<String, List<Waypoints.Waypoint>> entry : groups.entrySet()) {
			String islandName = entry.getKey();
			List<Waypoints.Waypoint> list = entry.getValue();
			boolean collapsed = collapsedIslands.contains(islandName);
			boolean current = islandName.equalsIgnoreCase(island);
			int headerH = 22;
			drawRound(g, x, rowY, w, headerH, current ? 0xFF2A2140 : PANEL_SOFT);
			drawOutline(g, x, rowY, w, headerH, current ? ACCENT : 0xFF25282C);
			Paint.text(g, this.font, collapsed ? ">" : "v", x + 8, rowY + 7, ACCENT, false, 0);
			String head = islandName + " (" + list.size() + ")";
			Paint.fittedText(g, this.font, head, x + 20, rowY + 7, w - 30,
					current ? 0xFFEBD7FF : TEXT, true, 0xAA000000);
			clicks.add(new Rect(x, rowY, w, headerH, wpAction(WP_COLLAPSE, -1, islandName)));
			rowY += headerH + 4;
			if (collapsed) continue;
			for (Waypoints.Waypoint wp : list) {
				rowY = drawWaypointRow(g, x, rowY, w, wp, clipTop, clipBottom);
			}
		}
		return rowY;
	}

	private int drawWaypointRow(GuiGraphicsExtractor g, int x, int y, int w, Waypoints.Waypoint wp,
			int clipTop, int clipBottom) {
		int rowH = 22;
		boolean expanded = editingWaypointId == wp.id;
		drawRound(g, x, y, w, rowH, PANEL);
		drawOutline(g, x, y, w, rowH, expanded ? ACCENT : 0xFF2A2D31);

		// Color swatch
		int swatch = Waypoints.fullColor(wp.hue);
		g.fill(x + 9, y + 7, x + 19, y + 17, swatch);
		drawOutline(g, x + 7, y + 5, 14, 14, 0xFF3A3D42);

		int pillW = 38;
		int pillH = 14;
		int pillX = x + w - 8 - pillW;
		int pillY = y + 4;
		int bg = wp.enabled ? 0xFF2E6A36 : 0xFF6A2E2E;
		int border = wp.enabled ? 0xFF7FE07F : 0xFFE07F7F;
		int fg = wp.enabled ? 0xFFDFFFE0 : 0xFFFFE0E0;
		drawRound(g, pillX, pillY, pillW, pillH, bg);
		drawOutline(g, pillX, pillY, pillW, pillH, border);
		String state = wp.enabled ? I18n.on() : I18n.off();
		int stw = this.font.width(state);
		Paint.text(g, this.font, state, pillX + (pillW - stw) / 2, pillY + 3, fg, false, 0);
		wpRegisterRect(pillX, pillY - 2, pillW, pillH + 4, WP_ENABLED, wp.id, null);

		String delLabel = I18n.wpDelete();
		int delW = Math.max(44, this.font.width(delLabel) + 12);
		int delX = pillX - 6 - delW;
		drawMiniButton(g, delX, y + 3, delW, 16, delLabel, false, false);
		wpRegisterRect(delX, y + 3, delW, 16, WP_DELETE, wp.id, null);

		int expW = 20;
		int expX = delX - 4 - expW;
		drawButton(g, expX, y + 3, expW, 16, expanded ? "-" : "+", false, wpAction(WP_EXPAND, wp.id, null));

		int nameX = x + 26;
		int nameW = Math.max(20, expX - 6 - nameX);
		Paint.fittedText(g, this.font, wp.displayName(), nameX, y + 7, nameW,
				wp.enabled ? TEXT : MUTED, true, 0xAA000000);
		wpRegisterRect(x + 4, y + 2, Math.max(20, expX - x - 12), rowH - 4, WP_EXPAND, wp.id, null);

		int rowY = y + rowH + 4;
		if (!expanded) return rowY;

		// Name editor
		int nameRowH = 24;
		drawRound(g, x, rowY, w, nameRowH, PANEL_SOFT);
		drawOutline(g, x, rowY, w, nameRowH, 0xFF25282C);
		Paint.fittedText(g, this.font, I18n.wpName(), x + 8, rowY + 8, 64, TEXT, false, 0);
		placeWpBox(wpNameBox, x + 76, rowY + 4, Math.min(240, Math.max(80, w - 84)), clipTop, clipBottom);
		rowY += nameRowH + 4;

		// Coordinates (read-only)
		String coords = "X: " + formatWaypointCoord(wp.x) + "   Y: " + formatWaypointCoord(wp.y)
				+ "   Z: " + formatWaypointCoord(wp.z);
		Paint.fittedText(g, this.font, coords, x + 10, rowY, w - 20, MUTED, false, 0);
		rowY += 14;

		rowY = drawToggleRow(g, x, rowY, w, I18n.wpShowCircle(), I18n.wpShowCircleDesc(), wp.showCircle,
				wpAction(WP_CIRCLE, wp.id, null));
		rowY = drawToggleRow(g, x, rowY, w, I18n.wpShowPillar(), I18n.wpShowPillarDesc(), wp.showPillar,
				wpAction(WP_PILLAR, wp.id, null));

		float sizePct = (float) ((wp.size - Waypoints.MIN_SIZE) / (Waypoints.MAX_SIZE - Waypoints.MIN_SIZE));
		rowY = wpSliderRow(g, x, rowY, w, I18n.wpSize(), I18n.wpSizeDesc(), sizePct,
				formatWaypointCoord(wp.size), WP_SIZE, wp.id, false);

		float heightPct = (float) ((wp.pillarHeight - Waypoints.MIN_PILLAR_HEIGHT)
				/ (Waypoints.MAX_PILLAR_HEIGHT - Waypoints.MIN_PILLAR_HEIGHT));
		rowY = wpSliderRow(g, x, rowY, w, I18n.wpPillarHeight(), I18n.wpPillarHeightDesc(), heightPct,
				formatWaypointCoord(wp.pillarHeight), WP_HEIGHT, wp.id, false);

		float huePct = wp.hue / 360f;
		rowY = wpSliderRow(g, x, rowY, w, I18n.wpHue(), I18n.wpHueDesc(), huePct,
				Math.round(wp.hue % 360f) + "°", WP_HUE, wp.id, true);

		rowY = wpSliderRow(g, x, rowY, w, I18n.wpOpacity(), I18n.wpOpacityDesc(), wp.opacity,
				Math.round(wp.opacity * 100f) + "%", WP_OPACITY, wp.id, false);

		rowY = drawToggleRow(g, x, rowY, w, I18n.wpSendParty(), I18n.wpSendPartyDesc(), wp.sendParty,
				wpAction(WP_PARTY, wp.id, null));
		rowY = drawToggleRow(g, x, rowY, w, I18n.wpShowNote(), I18n.wpShowNoteDesc(), wp.noteEnabled,
				wpAction(WP_NOTE, wp.id, null));

		float cooldownPct = wp.cooldownSeconds / (float) Waypoints.MAX_COOLDOWN_SECONDS;
		rowY = wpSliderRow(g, x, rowY, w, I18n.wpCooldown(), I18n.wpCooldownDesc(), cooldownPct,
				wp.cooldownSeconds + " s", WP_COOLDOWN, wp.id, false);

		// Message editor
		int msgRowH = 36;
		drawRound(g, x, rowY, w, msgRowH, PANEL);
		drawOutline(g, x, rowY, w, msgRowH, 0xFF2A2D31);
		Paint.fittedText(g, this.font, I18n.wpMessage(), x + 8, rowY + 5, 68, TEXT, false, 0);
		Paint.fittedText(g, this.font, I18n.wpMessageDesc(), x + 8, rowY + 23, w - 16, MUTED, false, 0);
		placeWpBox(wpMessageBox, x + 82, rowY + 2, Math.max(80, w - 90), clipTop, clipBottom);
		rowY += msgRowH + 6;
		return rowY;
	}

	private int wpSliderRow(GuiGraphicsExtractor g, int x, int y, int w, String label, String desc,
			float pct, String vv, int kind, int wpId, boolean rainbow) {
		pct = Math.max(0f, Math.min(1f, pct));
		int valueW = this.font.width(vv);
		int textX = x + 8;
		int textW = Math.max(20, (x + w - 8 - valueW - 8) - textX);
		List<String> labelLines = wrapText(this.font, label, textW);
		List<String> descLines = wrapText(this.font, desc, textW);
		int descStart = 5 + labelLines.size() * LINE_STEP + 1;
		int textBottom = descStart + descLines.size() * LINE_STEP - 2;
		int trackRelY = textBottom + 3;
		int h = textBottom + 12;
		drawRound(g, x, y, w, h, PANEL);
		drawOutline(g, x, y, w, h, 0xFF2A2D31);
		drawWrappedLines(g, this.font, labelLines, textX, y + 5, TEXT);
		Paint.text(g, this.font, vv, x + w - valueW - 8, y + 5, 0xFFEBD7FF, false, 0);
		drawWrappedLines(g, this.font, descLines, textX, y + descStart, MUTED);

		int trackX = x + 10;
		int trackY = y + trackRelY;
		int trackW = w - 20;
		int trackH = 4;
		if (rainbow) {
			int segments = Math.max(1, trackW / 2);
			for (int i = 0; i < segments; i++) {
				int sx1 = trackX + Math.round(trackW * (i / (float) segments));
				int sx2 = trackX + Math.round(trackW * ((i + 1) / (float) segments));
				if (sx2 <= sx1) sx2 = sx1 + 1;
				float hue = 360f * i / (float) segments;
				g.fill(sx1, trackY, sx2, trackY + trackH, Waypoints.fullColor(hue));
			}
		} else {
			g.fill(trackX, trackY, trackX + trackW, trackY + trackH, 0xFF2E2F33);
			int fillW = Math.round(trackW * pct);
			g.fill(trackX, trackY, trackX + fillW, trackY + trackH, ACCENT);
		}
		int knobX = trackX + Math.round(trackW * pct) - 2;
		g.fill(knobX, trackY - 2, knobX + 4, trackY + trackH + 2, 0xFFF6EEFF);
		drawOutline(g, knobX, trackY - 2, 4, trackH + 4, 0xFF7A45A8);

		wpRegisterRect(x, y, w, h, kind, wpId, null);
		return y + h + 4;
	}

	private void drawButton(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean primary, int action) {
		drawRound(g, x, y, w, h, primary ? 0xFF5A2F7A : 0xFF202226);
		drawOutline(g, x, y, w, h, primary ? ACCENT : 0xFF3A3A3A);
		int tw = this.font.width(label);
		Paint.text(g, this.font, label, x + (w - tw) / 2, y + 5, TEXT, false, 0);
		clicks.add(new Rect(x, y, w, h, action));
	}

	private static void drawRound(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int color) {
		graphics.fill(x + 2, y, x + w - 2, y + h, color);
		graphics.fill(x, y + 2, x + w, y + h - 2, color);
		graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, color);
	}

	private static void drawOutline(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int color) {
		graphics.fill(x + 2, y, x + w - 2, y + 1, color);
		graphics.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
		graphics.fill(x, y + 2, x + 1, y + h - 2, color);
		graphics.fill(x + w - 1, y + 2, x + w, y + h - 2, color);
		graphics.fill(x + 1, y + 1, x + 2, y + 2, color);
		graphics.fill(x + w - 2, y + 1, x + w - 1, y + 2, color);
		graphics.fill(x + 1, y + h - 2, x + 2, y + h - 1, color);
		graphics.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, color);
	}
}
