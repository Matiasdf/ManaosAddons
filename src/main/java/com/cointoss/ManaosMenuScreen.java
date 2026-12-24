package com.cointoss;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class ManaosMenuScreen extends Screen {
	private final Screen parent;
	private final List<Rect> clicks = new ArrayList<>();
	private int tab = 0;
	private int historyPage = 0;
	private CoinHistory.Scope historyScope = CoinHistory.Scope.TOTAL;
	private boolean confirmClearHistory = false;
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
	private boolean draggingBoopVolume = false;
	private boolean draggingRagnarockVolume = false;
	private boolean draggingRagnarockMageLevel = false;
	private boolean draggingVanguardPlayers = false;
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

	private static final int MENU_W = 560;
	private static final int MENU_H = 308;
	private static final int SIDEBAR_W = 96;
	private static final int PAD = 10;
	private static final int RAG_CONTENT_HEIGHT = 350;
	private static final int RAG_MAGE_LEVEL_MIN = 1;
	private static final int RAG_MAGE_LEVEL_MAX = 50;
	private static final int ACCENT = 0xFFB06CFF;
	private static final int BG = 0xF0141417;
	private static final int BG2 = 0xFF101113;
	private static final int PANEL = 0xFF1A1C20;
	private static final int PANEL_SOFT = 0xFF17191D;
	private static final int TEXT = 0xFFEAEAEA;
	private static final int MUTED = 0xFF9A9A9A;

	public ManaosMenuScreen(Screen parent) {
		this(parent, Config.lastMenuTab);
	}

	public ManaosMenuScreen(Screen parent, int initialTab) {
		super(Component.literal("Manaos Addons"));
		this.parent = parent;
		int requestedTab = Math.max(0, Math.min(8, initialTab));
		// Tab 5 (Slayer) was removed from the menu.
		this.tab = requestedTab == 5 ? 0 : requestedTab;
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
		return super.keyPressed(event);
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
		boolean modal = (pendingDeleteHistoryName != null) || pendingPlusDupName != null || pendingMinusDupName != null || pendingPlusDelName != null || pendingMinusDelName != null || confirmClearHistory;
		for (Rect r : clicks) {
			if (mx >= r.x && mx < r.x + r.w && my >= r.y && my < r.y + r.h) {
				// When a modal is open, only allow its confirm/cancel buttons.
				if (modal && !(r.action == 109 || r.action == 110 || r.action == 111 || r.action == 112
						|| r.action == 145 || r.action == 146 || r.action == 155 || r.action == 156 || r.action == 165 || r.action == 166 || r.action == 175 || r.action == 176)) {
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
			pendingMinusDelName = null;
			confirmClearHistory = false;
			return true;
		}
		return super.mouseClicked(event, doubled);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (draggingCoinVolume) { setCoinVolumeFromMouse((int) event.x()); return true; }
		if (draggingBoopVolume) { setBoopVolumeFromMouse((int) event.x()); return true; }
		if (draggingRagnarockVolume) { setRagnarockVolumeFromMouse((int) event.x()); return true; }
		if (draggingRagnarockMageLevel) { setRagnarockMageLevelFromMouse((int) event.x()); return true; }
		if (draggingVanguardPlayers) { setVanguardPlayersFromMouse((int) event.x()); return true; }
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		boolean sliderChanged = draggingCoinVolume || draggingBoopVolume || draggingRagnarockVolume
				|| draggingRagnarockMageLevel || draggingVanguardPlayers;
		draggingCoinVolume = false;
		draggingBoopVolume = false;
		draggingRagnarockVolume = false;
		draggingRagnarockMageLevel = false;
		draggingVanguardPlayers = false;
		if (sliderChanged) Config.save();
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (tab == 2 && verticalAmount != 0) { // History
			if (confirmClearHistory || pendingDeleteHistoryName != null || pendingPlusDupName != null || pendingMinusDupName != null || pendingPlusDelName != null || pendingMinusDelName != null) return true;
			historyPage = Math.max(0, historyPage + (verticalAmount > 0 ? -1 : 1));
			confirmClearHistory = false;
			pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null;
			saveMenuState();
			return true;
		}
		if (tab == 1 && verticalAmount != 0) { // Drops
			dropsScroll += verticalAmount > 0 ? -1 : 1;
			if (dropsScroll < 0) dropsScroll = 0;
			saveMenuState();
			return true;
		}
		if (tab == 4 && verticalAmount != 0) { // Ragnarock
			ragScroll += verticalAmount > 0 ? -18 : 18;
			ragScroll = Math.max(0, Math.min(ragMaxScroll(), ragScroll));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	private static int ragViewportHeight() {
		return MENU_H - 34 - (PAD + 36);
	}

	private static int ragMaxScroll() {
		return Math.max(0, RAG_CONTENT_HEIGHT - ragViewportHeight());
	}

	private void handleClick(int action, int mouseX) {
		switch (action) {
			case 100 -> { tab = 0; confirmClearHistory = false; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; saveMenuState(); }
			case 116 -> { tab = 1; confirmClearHistory = false; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; saveMenuState(); } // Drops
			case 103 -> { tab = 2; confirmClearHistory = false; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; saveMenuState(); } // History
			case 117 -> { tab = 3; confirmClearHistory = false; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; saveMenuState(); } // Vanguard
			case 118 -> { tab = 4; confirmClearHistory = false; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; saveMenuState(); } // Ragnarock
			// 119 (Slayer tab) removed
			case 101 -> { tab = 6; confirmClearHistory = false; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; saveMenuState(); } // Boop
			case 102 -> { tab = 7; confirmClearHistory = false; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; saveMenuState(); } // Info
			case 115 -> { tab = 8; confirmClearHistory = false; pendingDeleteHistoryName = null; pendingPlusDupName=null; pendingMinusDupName=null; pendingPlusDelName=null; pendingMinusDelName=null; saveMenuState(); } // Language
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
			case 330 -> { Config.ragnarockMageEnabled = !Config.ragnarockMageEnabled; Config.save(); }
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
			case 11 -> onClose();
			default -> {
				if (action >= 400 && action < 1000) {
					toggleDropByIndex(action - 400);
				}
			}
		}
	}

	private void setCoinVolumeFromMouse(int mouseX) {
		Config.coinVolumePercent = sliderValueFromMouse(mouseX);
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
		int w = MENU_W - SIDEBAR_W - PAD * 2;
		int trackX = x + 10;
		int trackW = w - 20;
		float t = (mouseX - trackX) / (float) trackW;
		t = Math.max(0f, Math.min(1f, t));
		int v = min + Math.round(t * (max - min));
		return Math.max(min, Math.min(max, v));
	}

	private void setVanguardPlayersFromMouse(int mouseX) {
		int x = mx() + SIDEBAR_W + PAD;
		int w = MENU_W - SIDEBAR_W - PAD * 2;
		int trackX = x + 10;
		int trackW = w - 20;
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
		int w = MENU_W - SIDEBAR_W - PAD * 2;
		int trackX = x + 12;
		int trackW = w - 24;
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

		drawTab(graphics, x + 8, y + 48, SIDEBAR_W - 16, 20, I18n.tabCoin(), tab == 0, 100);
		drawTab(graphics, x + 8, y + 72, SIDEBAR_W - 16, 20, I18n.tabItems(), tab == 1, 116);
		drawTab(graphics, x + 8, y + 96, SIDEBAR_W - 16, 20, I18n.tabHistory(), tab == 2, 103);
		drawTab(graphics, x + 8, y + 120, SIDEBAR_W - 16, 20, I18n.tabVanguard(), tab == 3, 117);
		drawTab(graphics, x + 8, y + 144, SIDEBAR_W - 16, 20, I18n.tabRagnarock(), tab == 4, 118);
		drawTab(graphics, x + 8, y + 168, SIDEBAR_W - 16, 20, I18n.tabBoop(), tab == 6, 101);
		// Info abajo, separado
		drawTab(graphics, x + 8, y + 192, SIDEBAR_W - 16, 20, I18n.tabInfo(), tab == 7, 102);
		// Idioma/Language justo debajo de Info
		drawTab(graphics, x + 8, y + 216, SIDEBAR_W - 16, 20, I18n.tabLanguage(), tab == 8, 115);
		Paint.text(graphics, this.font, "v1.1.5", x + 12, y + MENU_H - 12, MUTED, false, 0);

		// Header/content area
		int cx = x + SIDEBAR_W + PAD;
		int cy = y + PAD;
		int cw = MENU_W - SIDEBAR_W - PAD * 2;
		Paint.fittedText(graphics, this.font, titleForTab(), cx, cy + 2, cw, TEXT, true, 0xAA000000);
		Paint.fittedText(graphics, this.font, subtitleForTab(), cx, cy + 14, cw, MUTED, false, 0);
		graphics.fill(cx, cy + 28, cx + cw, cy + 29, 0xFF2A2A2A);

		int rowY = cy + 36;
		// Content panel (keeps "Cerrar" from overlapping rows)
		int contentBottom = y + MENU_H - 34;
		drawRound(graphics, cx - 2, rowY - 2, cw + 4, (contentBottom - rowY) + 4, 0xFF15171A);
		drawOutline(graphics, cx - 2, rowY - 2, cw + 4, (contentBottom - rowY) + 4, 0xFF2A2A2A);

		if (tab == 0) {
			rowY = drawToggleRow(graphics, cx, rowY, cw, I18n.modEnabled(), I18n.modEnabledDesc(), Config.enabled, 1);
			rowY = drawToggleRow(graphics, cx, rowY, cw, I18n.partyAnnounce(), I18n.partyAnnounceDesc(), Config.partyAnnounce, 2);
			rowY = drawToggleRow(graphics, cx, rowY, cw, I18n.guildAnnounce(), I18n.guildAnnounceDesc(), Config.guildAnnounce, 8);
			rowY = drawSliderRow(graphics, cx, rowY, cw, I18n.coinVolume(), I18n.coinVolumeDesc(), Config.coinVolumePercent, 100, "%", 5);
			rowY = drawToggleRow(graphics, cx, rowY, cw, I18n.femmeSoule(), I18n.femmeSouleDesc(), Config.femmeSouleEnabled, 9);
		} else if (tab == 1) {
			drawDrops(graphics, cx, rowY, cw);
		} else if (tab == 2) {
			drawHistory(graphics, cx, rowY, cw);
		} else if (tab == 3) {
			drawVanguard(graphics, cx, rowY, cw);
		} else if (tab == 4) {
			drawRagnarock(graphics, cx, rowY, cw);
		} else if (tab == 6) {
			rowY = drawToggleRow(graphics, cx, rowY, cw, I18n.boopNotifier(), I18n.boopNotifierDesc(), Config.boopEnabled, 6);
			rowY = drawSliderRow(graphics, cx, rowY, cw, I18n.boopVolume(), I18n.boopVolumeDesc(), Config.boopVolumePercent, 100, "%", 7);
		} else if (tab == 7) {
			rowY = drawInfoRow(graphics, cx, rowY, cw, I18n.infoMenu(), "/ma o /manaosaddons");
			rowY = drawInfoRow(graphics, cx, rowY, cw, I18n.infoStop(), "/coinstop");
			rowY = drawInfoRow(graphics, cx, rowY, cw, I18n.infoHistory(), "/coinhistorial");
			rowY = drawInfoRow(graphics, cx, rowY, cw, I18n.infoConfig(), "config/cointoss/config.txt");
		} else {
			Paint.fittedText(graphics, this.font, I18n.currentLanguage() + ": " + I18n.languageName(), cx + 8, rowY + 8, Math.max(10, cw - 16), TEXT, false, 0);
			Paint.fittedText(graphics, this.font, I18n.languageHint(), cx + 8, rowY + 20, Math.max(10, cw - 16), MUTED, false, 0);
			int langY = rowY + 34;
			int half = (cw - 8) / 2;
			drawLanguageButton(graphics, cx, langY, half, 28, I18n.spanish(), I18n.es(), 113);
			drawLanguageButton(graphics, cx + half + 8, langY, half, 28, I18n.english(), !I18n.es(), 114);
		}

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
			case 6 -> I18n.titleBoop();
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
			case 6 -> I18n.subBoop();
			case 7 -> I18n.subInfo();
			case 8 -> I18n.subLanguage();
			default -> I18n.subCoin();
		};
	}

	/** Mineshaft tab: cooldown HUD toggle/editor, Vanguard Party toggle, invite limit and bridge bot. */
	private void drawVanguard(GuiGraphicsExtractor g, int x, int y, int w) {
		int rowY = drawToggleRow(g, x, y, w, I18n.mineshaftHudEnabled(), I18n.mineshaftHudEnabledDesc(), Config.mineshaftHudEnabled, 340);
		int hudBtnW = Math.max(120, Math.min(w - 4, this.font.width(I18n.mineshaftDragHud()) + 24));
		drawButton(g, x, rowY, hudBtnW, 20, I18n.mineshaftDragHud(), false, 341);
		rowY += 24;
		rowY = drawToggleRow(g, x, rowY, w, I18n.vanguardEnabled(), I18n.vanguardEnabledDesc(), Config.vanguardEnabled, 300);
		rowY = drawVanguardPlayersSlider(g, x, rowY, w);
		int rowH = 46;
		drawRound(g, x, rowY, w, rowH, PANEL);
		drawOutline(g, x, rowY, w, rowH, 0xFF2A2D31);
		Paint.fittedText(g, this.font, I18n.bridgeBot(), x + 8, rowY + 5, Math.max(10, w - 16), TEXT, false, 0);
		Paint.fittedText(g, this.font, I18n.bridgeBotDesc(), x + 8, rowY + 17, Math.max(10, w - 16), MUTED, false, 0);
		if (bridgeBotBox != null) {
			bridgeBotBox.setX(x + 8);
			bridgeBotBox.setY(rowY + 28);
			bridgeBotBox.setWidth(Math.min(200, Math.max(40, w - 16)));
			bridgeBotBox.setHeight(14);
			bridgeBotBox.setVisible(true);
		}
	}

	private int drawVanguardPlayersSlider(GuiGraphicsExtractor g, int x, int y, int w) {
		int h = 38;
		drawRound(g, x, y, w, h, PANEL);
		drawOutline(g, x, y, w, h, 0xFF2A2D31);
		int value = Math.max(1, Math.min(3, Config.vanguardMaxInvites));
		String vv = String.valueOf(value);
		int valueW = this.font.width(vv);
		Paint.fittedText(g, this.font, I18n.vanguardPlayers(), x + 8, y + 5, Math.max(10, w - valueW - 24), TEXT, false, 0);
		Paint.text(g, this.font, vv, x + w - valueW - 8, y + 5, 0xFFEBD7FF, false, 0);
		Paint.fittedText(g, this.font, I18n.vanguardPlayersDesc(), x + 8, y + 16, Math.max(10, w - 16), MUTED, false, 0);

		int trackX = x + 10;
		int trackY = y + 29;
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
		int clipTop = my() + PAD + 36 - 2;
		int clipBottom = my() + MENU_H - 34;
		ragScroll = Math.max(0, Math.min(ragMaxScroll(), ragScroll));
		int clickStart = clicks.size();

		g.enableScissor(x - 2, clipTop, x + w + 2, clipBottom);

		int rowY = drawToggleRow(g, x, y - ragScroll, w, I18n.ragEnabled(), I18n.ragEnabledDesc(), Config.ragnarockEnabled, 301);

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
		for (int i = clicks.size() - 1; i >= clickStart; i--) {
			Rect r = clicks.get(i);
			int top = Math.max(r.y(), clipTop);
			int bottom = Math.min(r.y() + r.h(), clipBottom);
			if (bottom <= top) {
				clicks.remove(i);
			} else if (top != r.y() || bottom != r.y() + r.h()) {
				clicks.set(i, new Rect(r.x(), top, r.w(), bottom - top, r.action()));
			}
		}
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
				int countW = this.font.width(countLabel);
				int starCx = x + 7 + Math.round(countW / 2f);
				int starCy = ry + 18;
				drawStar(g, starCx, starCy, CoinHistory.isFavorite(e.name()), 5.2f);
				// Added before the copy-row hitbox so the star wins when clicked.
				clicks.add(new Rect(starCx - 6, ry + 12, 12, 13, 180 + idxRow));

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
			historySearchBox.setX(x + 18);
			historySearchBox.setY(navY + 1);
			historySearchBox.setWidth(searchBoxW);
			historySearchBox.setHeight(16);
			historySearchBox.setVisible(true);
		}
		drawSearchIcon(g, x + 10, navY + 8, 0xFFD8C8FF);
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

	/** Draws a small five-pointed yellow star (filled = favorite, outline = not favorite). */
	private static void drawStar(GuiGraphicsExtractor g, float cx, float cy, boolean filled, float radius) {
		if (filled) {
			fillStar(g, cx, cy, radius, 0xFFFFD84A);
		} else {
			fillStar(g, cx, cy, radius, 0xFFFFD84A);
			fillStar(g, cx, cy, radius * 0.60f, PANEL);
		}
	}

	private static void fillStar(GuiGraphicsExtractor g, float cx, float cy, float radius, int color) {
		float inner = radius * 0.45f;
		double[] xs = new double[10];
		double[] ys = new double[10];
		for (int i = 0; i < 10; i++) {
			double ang = -Math.PI / 2.0 + i * Math.PI / 5.0;
			double r = (i & 1) == 0 ? radius : inner;
			xs[i] = cx + Math.cos(ang) * r;
			ys[i] = cy + Math.sin(ang) * r;
		}
		int minX = (int) Math.floor(cx - radius - 1);
		int maxX = (int) Math.ceil(cx + radius + 1);
		int minY = (int) Math.floor(cy - radius - 1);
		int maxY = (int) Math.ceil(cy + radius + 1);
		for (int py = minY; py <= maxY; py++) {
			for (int px = minX; px <= maxX; px++) {
				if (pointInPolygon(px + 0.5, py + 0.5, xs, ys)) {
					g.fill(px, py, px + 1, py + 1, color);
				}
			}
		}
	}

	private static boolean pointInPolygon(double x, double y, double[] xs, double[] ys) {
		boolean inside = false;
		int n = xs.length;
		for (int i = 0, j = n - 1; i < n; j = i++) {
			boolean crosses = ((ys[i] > y) != (ys[j] > y))
					&& (x < (xs[j] - xs[i]) * (y - ys[i]) / (ys[j] - ys[i]) + xs[i]);
			if (crosses) inside = !inside;
		}
		return inside;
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
			dropsSearchBox.setX(searchX + 18);
			dropsSearchBox.setY(bottomRowY + 1);
			dropsSearchBox.setWidth(searchBoxW);
			dropsSearchBox.setHeight(16);
			dropsSearchBox.setVisible(true);
		}
		// Magnifier: centered with the search box (horizontally nudged right) and aligned with its text.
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

		// Bottom info to the right of the search field (search stays bottom-left, aligned with Close).
		String info = I18n.searchResults(from, to, items.size());
		int infoX = searchX + 18 + searchBoxW + 10;
		int closeW = Math.max(68, this.font.width(I18n.close()) + 16);
		int infoRight = x + w - closeW - 8;
		int infoMax = Math.max(10, infoRight - infoX);
		int infoW = Math.min(infoMax, this.font.width(info));
		Paint.fittedText(g, this.font, info, infoX, bottomRowY + 5, Math.max(10, infoW), MUTED, false, 0);
		int hintX = infoX + infoW + 8;
		int hintMax = infoRight - hintX;
		if (hintMax > 40) {
			Paint.fittedText(g, this.font, I18n.clickToToggle(), hintX, bottomRowY + 5, hintMax, 0xFF888888, false, 0);
		}
	}

	private static void drawSearchIcon(GuiGraphicsExtractor g, float cx, float cy, int color) {
		// Magnifying glass: ring + handle, centered on (cx, cy).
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
			// Small checkmark-like mark (verified style)
			Paint.text(g, this.font, "âœ”", cx + 1, cy + 0, 0xFFDFFFE0, false, 0);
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

	private int drawToggleRow(GuiGraphicsExtractor g, int x, int y, int w, String label, String desc, boolean on, int action) {
		int h = 30;
		drawRound(g, x, y, w, h, PANEL);
		drawOutline(g, x, y, w, h, 0xFF2A2D31);
		Paint.fittedText(g, this.font, label, x + 8, y + 5, Math.max(10, w - 64), TEXT, false, 0);
		Paint.fittedText(g, this.font, desc, x + 8, y + 17, Math.max(10, w - 16), MUTED, false, 0);

		int pillW = 42;
		int pillH = 14;
		int px = x + w - pillW - 10;
		int py = y + 8;
		drawRound(g, px, py, pillW, pillH, on ? 0xFF5A2F7A : 0xFF3A3A3A);
		drawOutline(g, px, py, pillW, pillH, on ? 0xFFB06CFF : 0xFF555555);
		String state = on ? I18n.on() : I18n.off();
		int tw = this.font.width(state);
		Paint.text(g, this.font, state, px + (pillW - tw) / 2, py + 3, on ? 0xFFF5E9FF : 0xFFD0D0D0, false, 0);
		clicks.add(new Rect(x, y, w, h, action));
		return y + h + 4;
	}

	private int drawSliderRow(GuiGraphicsExtractor g, int x, int y, int w, String label, String desc, int value, int max, String suffix, int action) {
		return drawRangeSliderRow(g, x, y, w, label, desc, value, 0, max, suffix, action);
	}

	private int drawRangeSliderRow(GuiGraphicsExtractor g, int x, int y, int w, String label, String desc,
			int value, int min, int max, String suffix, int action) {
		int h = 38;
		drawRound(g, x, y, w, h, PANEL);
		drawOutline(g, x, y, w, h, 0xFF2A2D31);
		int clamped = Math.max(min, Math.min(max, value));
		String vv = clamped + suffix;
		int valueW = this.font.width(vv);
		Paint.fittedText(g, this.font, label, x + 8, y + 5, Math.max(10, w - valueW - 24), TEXT, false, 0);
		Paint.text(g, this.font, vv, x + w - valueW - 8, y + 5, 0xFFEBD7FF, false, 0);
		Paint.fittedText(g, this.font, desc, x + 8, y + 16, Math.max(10, w - 16), MUTED, false, 0);

		int trackX = x + 10;
		int trackY = y + 29;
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

	private int drawInfoRow(GuiGraphicsExtractor g, int x, int y, int w, String label, String value) {
		int h = 24;
		drawRound(g, x, y, w, h, PANEL_SOFT);
		drawOutline(g, x, y, w, h, 0xFF25282C);
		int labelMax = Math.max(10, (w - 24) / 2);
		Paint.fittedText(g, this.font, label, x + 8, y + 8, labelMax, 0xFFDADADA, false, 0);
		int valueMax = Math.max(10, w - 24 - labelMax);
		Paint.rightFittedText(g, this.font, value, x + w - 8, y + 8, valueMax, 0xFFD2B3FF, false, 0);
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
