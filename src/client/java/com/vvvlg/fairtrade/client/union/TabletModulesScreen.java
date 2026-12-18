package com.vvvlg.fairtrade.client.union;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.client.HandAnimations;
import com.vvvlg.fairtrade.client.blueprint.GhostKeys;
import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.TabletModule;
import com.vvvlg.fairtrade.content.TabletModules;
import com.vvvlg.fairtrade.content.TabletSheets;
import com.vvvlg.fairtrade.core.HandMath;
import com.vvvlg.fairtrade.network.TabletFitPayload;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import org.jspecify.annotations.Nullable;

/**
 * The union tablet's modules (key U with the tablet in the hand, or "Modules" on its sheet): the tablet held up before
 * the eyes in the middle, a socket for each kind of module round it with a dotted line to where that module sits on the
 * frame, what the socket under the mouse does, and along the bottom the modules and the redstone in the inventory. A
 * click or a drag puts one on, a click on a socket takes it off; the server does it ({@link TabletFitPayload}).
 * While the tablet comes up before the eyes nothing more is drawn; once it is up the panels slide in round it. Where it
 * isn't held up before the eyes (the third person, hand animations off) a picture of it is drawn instead.
 */
public class TabletModulesScreen extends Screen {
	/** Where a place on the frame (in its pixels, 228 by 168 as it is read) is on the screen; null while it isn't held up. */
	public interface Spots {
		double @Nullable [] at(double rimX, double rimY);
	}

	/** Set by the version that holds the tablet up before the eyes (26.x); null elsewhere. */
	public static @Nullable Spots spots;

	private static final int RIM_W = 228;
	private static final int RIM_H = 168;
	private static final int CARD_W = 104;
	private static final int CARD_H = 32;
	private static final int CARD_GAP = 5;
	private static final int TOP = 34;
	private static final int SIDE = 8;
	private static final int SLOT = 20;
	private static final int STRIP_H = 32;
	private static final int MOST_SHOWN = 14;
	/** The panels slide in this long once the tablet is up; if it isn't up by WAIT_MS, its picture is drawn after all. */
	private static final long APPEAR_MS = 180L;
	private static final long WAIT_MS = 1200L;
	private static final long FLASH_MS = 450L;

	private static final int PANEL = 0xE6161210;
	private static final int PANEL_LIT = 0xF0241D16;
	private static final int BRASS = 0xFFBE8036;
	private static final int GOLD = 0xFFFFCE60;
	private static final int DIM = 0xFF5F584A;
	private static final int TEXT = 0xFFEFE6CF;
	private static final int MUTED = 0xFF9C9178;
	private static final int CHARGE = 0xFFD9822B;
	private static final int WOOD = 0xFF6B4A2B;
	private static final int WOOD_LIGHT = 0xFF8A6239;
	private static final int PAPER = 0xFFEFE6CF;

	/** The sockets, left column then right, each with the place its module sits on the frame. */
	private enum Socket {
		COMPASS(true, 14, 14, TabletModule.COMPASS),
		LIGHT(true, 55, 9, TabletModule.GLOW_LAMP, TabletModule.LAMP),
		CLIP(true, 17, 84, TabletModule.CLIP),
		LINK(false, 226, 2, TabletModule.LINK),
		MAP(false, 116, 176, TabletModule.MAP),
		BELL(false, 230, 112, TabletModule.BELL),
		STAMP(false, 214, 155, TabletModule.STAMP);

		final boolean left;
		final int rimX;
		final int rimY;
		final List<TabletModule> takes;

		Socket(boolean left, int rimX, int rimY, TabletModule... takes) {
			this.left = left;
			this.rimX = rimX;
			this.rimY = rimY;
			this.takes = List.of(takes);
		}

		String key() {
			return "fairtrade.tablet.modules.socket." + this.name().toLowerCase(java.util.Locale.ROOT);
		}

		static @Nullable Socket of(TabletModule module) {
			for (Socket socket : values()) {
				if (socket.takes.contains(module)) {
					return socket;
				}
			}

			return null;
		}
	}

	private final Map<Socket, TabletModule> shown = new EnumMap<>(Socket.class);
	private final Map<Socket, Long> changed = new EnumMap<>(Socket.class);
	/** The inventory's slot being dragged, or -1. */
	private int carrying = -1;
	private boolean dragged;
	/** When the screen opened, and when the tablet was first seen up before the eyes (0: not yet). */
	private final long openedAt = System.currentTimeMillis();
	private long raisedAt;

	public TabletModulesScreen() {
		super(Component.translatable("fairtrade.tablet.modules.title"));
	}

	/** The tablet in the hand, the main one first; EMPTY with none. */
	public static ItemStack tablet(Minecraft minecraft) {
		if (minecraft.player == null) {
			return ItemStack.EMPTY;
		}

		for (InteractionHand hand : InteractionHand.values()) {
			if (FairTradeContent.isUnionTablet(minecraft.player.getItemInHand(hand))) {
				return minecraft.player.getItemInHand(hand);
			}
		}

		return ItemStack.EMPTY;
	}

	// ---- Layout --------------------------------------------------------------------------------------------------------

	private int cardX(Socket socket) {
		return socket.left ? SIDE : this.width - SIDE - CARD_W;
	}

	private int cardY(Socket socket) {
		int row = 0;
		for (Socket before : Socket.values()) {
			if (before == socket) {
				break;
			}

			row += before.left == socket.left ? 1 : 0;
		}

		return TOP + row * (CARD_H + CARD_GAP);
	}

	/** The description's panel, under the left column (the right one has four sockets). */
	private int[] about() {
		int y = TOP + 3 * (CARD_H + CARD_GAP);
		return new int[] {SIDE, y, CARD_W, Math.max(40, this.stripY() - 6 - y)};
	}

	private int stripY() {
		return this.height - SIDE - STRIP_H;
	}

	private List<Integer> offered(ItemStack tablet) {
		List<Integer> slots = new ArrayList<>();
		Inventory inventory = this.minecraft.player.getInventory();
		List<TabletModule> on = TabletModules.on(tablet);
		for (int slot = 0; slot < inventory.getContainerSize() && slots.size() < MOST_SHOWN; slot++) {
			ItemStack stack = inventory.getItem(slot);
			TabletModule module = FairTradeContent.tabletModule(stack);
			if (stack != tablet && (module != null && !on.contains(module) || TabletModules.isFuel(tablet, stack))) {
				slots.add(slot);
			}
		}

		return slots;
	}

	private int[] stripRect(int count) {
		// At least as wide as the hotbar, which it covers where the hud is shown (the third person).
		int width = Math.max(196, 12 + Math.max(1, count) * (SLOT + 4));
		return new int[] {(this.width - width) / 2, this.stripY(), width, STRIP_H};
	}

	private int slotX(int[] strip, int index) {
		return strip[0] + 8 + index * (SLOT + 4);
	}

	/** The picture of the tablet where it isn't held up: {x, y, scale}. */
	private double[] picture() {
		double room = this.width - 2 * (SIDE + CARD_W + 16);
		double scale = Math.max(0.3, Math.min(1.1, Math.min(room / RIM_W, (this.stripY() - TOP - 8) / (double) RIM_H)));
		return new double[] {(this.width - RIM_W * scale) / 2.0, TOP + (this.stripY() - TOP - RIM_H * scale) / 2.0, scale};
	}

	private double[] spot(int rimX, int rimY, boolean raised) {
		double[] at = raised && spots != null ? spots.at(rimX, rimY) : null;
		if (at != null) {
			return at;
		}

		double[] picture = this.picture();
		return new double[] {picture[0] + rimX * picture[2], picture[1] + rimY * picture[2]};
	}

	private boolean raised() {
		return spots != null && spots.at(0, 0) != null;
	}

	/** Whether the tablet is on its way up before the eyes, not up yet: for a little while at most. */
	private boolean comingUp(long now) {
		return spots != null && now - this.openedAt < WAIT_MS && ConfigManager.get().client.handAnimations && HandAnimations.seesHand(this.minecraft)
			&& !this.raised();
	}

	private static boolean inside(double x, double y, int left, int top, int width, int height) {
		return x >= left && x < left + width && y >= top && y < top + height;
	}

	private @Nullable Socket socketAt(double x, double y) {
		for (Socket socket : Socket.values()) {
			if (inside(x, y, this.cardX(socket), this.cardY(socket), CARD_W, CARD_H)) {
				return socket;
			}
		}

		return null;
	}

	private int slotAt(double x, double y, ItemStack tablet) {
		List<Integer> offered = this.offered(tablet);
		int[] strip = this.stripRect(offered.size());
		for (int i = 0; i < offered.size(); i++) {
			if (inside(x, y, this.slotX(strip, i), strip[1] + 6, SLOT, SLOT)) {
				return offered.get(i);
			}
		}

		return -1;
	}

	// ---- Drawing -------------------------------------------------------------------------------------------------------

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		// The tablet is held up in the world behind; only the edges are darkened a little, for the panels.
		graphics.fill(0, 0, this.width, this.height, 0x40000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		ItemStack tablet = tablet(this.minecraft);
		if (tablet.isEmpty()) {
			return;
		}

		List<TabletModule> on = TabletModules.on(tablet);
		long now = System.currentTimeMillis();
		for (Socket socket : Socket.values()) {
			TabletModule module = on.stream().filter(socket.takes::contains).findFirst().orElse(null);
			if (module != this.shown.get(socket)) {
				if (module == null) {
					this.shown.remove(socket);
				} else {
					this.shown.put(socket, module);
				}

				this.changed.put(socket, now);
			}
		}

		boolean raised = this.raised();
		if (raised && this.raisedAt == 0L) {
			this.raisedAt = now;
		}

		if (this.comingUp(now)) {
			// Not a picture of the tablet first: the panels come once it is up.
			return;
		}

		if (!raised) {
			this.picture(graphics, on);
		}

		// Once up: the header from above, the columns from the sides, the strip from below; then the dotted lines.
		float away = raised ? (float) (1.0 - HandMath.smooth((now - this.raisedAt) / (double) APPEAR_MS)) : 0.0F;
		graphics.pose().pushMatrix();
		graphics.pose().translate(0.0F, -away * 34.0F);
		this.header(graphics);
		graphics.pose().popMatrix();
		Socket hovered = away > 0.0F ? null : this.socketAt(mouseX, mouseY);
		ItemStack carried = this.carrying >= 0 ? this.minecraft.player.getInventory().getItem(this.carrying) : ItemStack.EMPTY;
		TabletModule carriedModule = FairTradeContent.tabletModule(carried);
		Socket wanted = carriedModule != null ? Socket.of(carriedModule) : TabletModules.isFuel(tablet, carried) ? Socket.LIGHT : null;
		for (Socket socket : Socket.values()) {
			long since = now - this.changed.getOrDefault(socket, 0L);
			if (away == 0.0F) {
				this.line(graphics, socket, raised, socket == hovered || socket == wanted);
			}

			graphics.pose().pushMatrix();
			graphics.pose().translate((socket.left ? -1.0F : 1.0F) * away * (CARD_W + SIDE + 8), 0.0F);
			this.card(graphics, tablet, socket, socket == hovered, socket == wanted, since < FLASH_MS ? 1.0 - since / (double) FLASH_MS : 0.0);
			graphics.pose().popMatrix();
		}

		int slot = away > 0.0F ? -1 : this.slotAt(mouseX, mouseY, tablet);
		graphics.pose().pushMatrix();
		graphics.pose().translate(0.0F, away * (STRIP_H + SIDE + 4));
		this.strip(graphics, tablet, slot);
		graphics.pose().popMatrix();
		graphics.pose().pushMatrix();
		graphics.pose().translate(-away * (CARD_W + SIDE + 8), 0.0F);
		this.about(graphics, tablet, hovered, slot >= 0 ? this.minecraft.player.getInventory().getItem(slot) : carried);
		graphics.pose().popMatrix();
		if (!carried.isEmpty() && this.dragged) {
			graphics.item(carried, mouseX - 8, mouseY - 8);
		}
	}

	private void header(GuiGraphicsExtractor graphics) {
		int count = this.shown.size();
		Component title = this.title.copy().append("  ").append(Component.translatable("fairtrade.tablet.modules.count", count, Socket.values().length));
		int width = this.font.width(title) + 24;
		int x = (this.width - width) / 2;
		panel(graphics, x, 8, width, 18, PANEL, BRASS);
		graphics.centeredText(this.font, title, this.width / 2, 13, GOLD);
	}

	/** A panel: dark, a fine border, brighter corners. */
	private static void panel(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int fill, int border) {
		graphics.fill(x, y, x + width, y + height, fill);
		graphics.outline(x, y, width, height, (border & 0x00FFFFFF) | 0x80000000);
		int c = 4;
		graphics.fill(x, y, x + c, y + 1, border);
		graphics.fill(x, y, x + 1, y + c, border);
		graphics.fill(x + width - c, y, x + width, y + 1, border);
		graphics.fill(x + width - 1, y, x + width, y + c, border);
		graphics.fill(x, y + height - 1, x + c, y + height, border);
		graphics.fill(x, y + height - c, x + 1, y + height, border);
		graphics.fill(x + width - c, y + height - 1, x + width, y + height, border);
		graphics.fill(x + width - 1, y + height - c, x + width, y + height, border);
	}

	private void card(GuiGraphicsExtractor graphics, ItemStack tablet, Socket socket, boolean hovered, boolean wanted, double flash) {
		int x = this.cardX(socket);
		int y = this.cardY(socket);
		TabletModule module = this.shown.get(socket);
		int border = wanted ? GOLD : module != null ? (hovered ? GOLD : BRASS) : (hovered ? BRASS : DIM);
		panel(graphics, x, y, CARD_W, CARD_H, hovered || wanted ? PANEL_LIT : PANEL, border);
		if (flash > 0) {
			int alpha = (int) (flash * 160) << 24;
			graphics.fill(x + 1, y + 1, x + CARD_W - 1, y + CARD_H - 1, alpha | 0xFFCE60);
		}

		// The icon's well, the module in it, or a dim one of what goes in.
		int wellX = socket.left ? x + 6 : x + CARD_W - 26;
		graphics.fill(wellX, y + 6, wellX + 20, y + 26, 0xFF0C0A08);
		graphics.outline(wellX, y + 6, 20, 20, module != null ? BRASS : DIM);
		graphics.item(FairTradeContent.tabletModule(module != null ? module : socket.takes.getFirst()), wellX + 2, y + 8);
		if (module == null) {
			graphics.fill(wellX + 1, y + 7, wellX + 19, y + 25, 0xB00C0A08);
		}

		int textX = socket.left ? x + 31 : x + 6;
		graphics.text(this.font, Component.translatable(socket.key()), textX, y + 6, module != null ? TEXT : MUTED, false);
		if (socket == Socket.LIGHT && module == TabletModule.LAMP) {
			FairTradeConfig.Rallies config = ConfigManager.get().rallies;
			int most = Math.max(1, config.tabletLampDust * config.tabletLampMinutes * 60);
			int charge = TabletModules.charge(tablet);
			graphics.fill(textX, y + 19, textX + 66, y + 23, 0xFF2A241C);
			graphics.fill(textX, y + 19, textX + (int) Math.round(66.0 * Math.min(charge, most) / most), y + 26, charge > 0 ? CHARGE : DIM);
			return;
		}

		graphics.text(this.font, this.state(tablet, socket, module), textX, y + 18, module != null ? MUTED : DIM, false);
	}

	/** The card's second line. */
	private Component state(ItemStack tablet, Socket socket, @Nullable TabletModule module) {
		if (socket == Socket.CLIP) {
			FairTradeConfig.Rallies config = ConfigManager.get().rallies;
			int most = config.tabletSheets + (module != null ? config.tabletClipSheets : 0);
			return Component.translatable("fairtrade.tablet.modules.papers", TabletSheets.papers(tablet).size(), most);
		}

		if (module == null) {
			return Component.translatable("fairtrade.tablet.modules.empty");
		}

		return Component.translatable(socket.key() + ".on");
	}

	/** The dotted line from the card to where its module sits, bent once. */
	private void line(GuiGraphicsExtractor graphics, Socket socket, boolean raised, boolean lit) {
		double[] to = this.spot(socket.rimX, socket.rimY, raised);
		int y = this.cardY(socket) + CARD_H / 2;
		int x = socket.left ? this.cardX(socket) + CARD_W : this.cardX(socket);
		int bend = socket.left ? x + 10 : x - 10;
		int color = lit ? GOLD : this.shown.containsKey(socket) ? BRASS : DIM;
		dots(graphics, x, y, bend, y, color);
		dots(graphics, bend, y, to[0], to[1], color);
		int ex = (int) Math.round(to[0]);
		int ey = (int) Math.round(to[1]);
		graphics.outline(ex - 2, ey - 2, 5, 5, color);
	}

	private static void dots(GuiGraphicsExtractor graphics, double x0, double y0, double x1, double y1, int color) {
		double length = Math.hypot(x1 - x0, y1 - y0);
		for (double d = 0; d < length - 2; d += 3) {
			int x = (int) Math.round(x0 + (x1 - x0) * d / length);
			int y = (int) Math.round(y0 + (y1 - y0) * d / length);
			graphics.fill(x, y, x + 1, y + 1, color);
		}
	}

	private void strip(GuiGraphicsExtractor graphics, ItemStack tablet, int hoveredSlot) {
		List<Integer> offered = this.offered(tablet);
		int[] strip = this.stripRect(offered.size());
		panel(graphics, strip[0], strip[1], strip[2], strip[3], PANEL, DIM);
		graphics.text(this.font, Component.translatable("fairtrade.tablet.modules.inventory"), strip[0] + 4, strip[1] - 10, MUTED, false);
		if (offered.isEmpty()) {
			graphics.centeredText(this.font, Component.translatable("fairtrade.tablet.modules.none"), strip[0] + strip[2] / 2, strip[1] + 12, DIM);
			return;
		}

		Inventory inventory = this.minecraft.player.getInventory();
		for (int i = 0; i < offered.size(); i++) {
			int slot = offered.get(i);
			int x = this.slotX(strip, i);
			int y = strip[1] + 6;
			graphics.fill(x, y, x + SLOT, y + SLOT, 0xFF0C0A08);
			graphics.outline(x, y, SLOT, SLOT, slot == hoveredSlot ? GOLD : DIM);
			if (slot == this.carrying && this.dragged) {
				continue;
			}

			ItemStack stack = inventory.getItem(slot);
			graphics.item(stack, x + 2, y + 2);
			graphics.itemDecorations(this.font, stack, x + 2, y + 2);
		}
	}

	/** What is under the mouse: its name, what it does, what a click does. */
	private void about(GuiGraphicsExtractor graphics, ItemStack tablet, @Nullable Socket socket, ItemStack stack) {
		List<Component> lines = new ArrayList<>();
		int nameColor = GOLD;
		if (socket != null) {
			TabletModule module = this.shown.get(socket);
			TabletModule kind = module != null ? module : socket.takes.getFirst();
			lines.add(Component.translatable(module != null ? "item.fairtrade.tablet_" + module.key() : socket.key()));
			for (TabletModule takes : module != null ? List.of(module) : socket.takes) {
				lines.add(Component.translatable("item.fairtrade.tablet_" + takes.key() + ".hint"));
			}

			if (module == TabletModule.LAMP) {
				lines.add(Component.translatable("fairtrade.tablet.modules.charge", (TabletModules.charge(tablet) + 59) / 60));
			}

			lines.add(Component.translatable(module != null ? "fairtrade.tablet.modules.take" : "fairtrade.tablet.modules.fits",
				Component.translatable("item.fairtrade.tablet_" + kind.key())));
		} else if (!stack.isEmpty()) {
			TabletModule module = FairTradeContent.tabletModule(stack);
			lines.add(stack.getHoverName());
			lines.add(module != null ? Component.translatable("item.fairtrade.tablet_" + module.key() + ".hint")
				: Component.translatable("fairtrade.tablet.modules.fuel"));
			lines.add(Component.translatable("fairtrade.tablet.modules.put"));
		} else {
			nameColor = MUTED;
			lines.add(Component.translatable("fairtrade.tablet.modules.help"));
		}

		int[] box = this.about();
		panel(graphics, box[0], box[1], box[2], box[3], PANEL, DIM);
		// What a click does stays at the bottom, always seen; the rest fills down from the top over it.
		int bottom = box[1] + box[3] - 5;
		if (lines.size() > 1) {
			List<FormattedCharSequence> action = this.font.split(lines.removeLast(), box[2] - 10);
			bottom -= action.size() * 10;
			for (int i = 0; i < action.size(); i++) {
				graphics.text(this.font, action.get(i), box[0] + 5, bottom + i * 10, TEXT, false);
			}

			bottom -= 4;
		}

		int y = box[1] + 6;
		for (int i = 0; i < lines.size(); i++) {
			for (FormattedCharSequence part : this.font.split(lines.get(i), box[2] - 10)) {
				if (y + 9 > bottom) {
					return;
				}

				graphics.text(this.font, part, box[0] + 5, y, i == 0 ? nameColor : MUTED, false);
				y += 10;
			}

			y += 3;
		}
	}

	/** The tablet as a picture, for where it isn't held up before the eyes. */
	private void picture(GuiGraphicsExtractor graphics, List<TabletModule> on) {
		double[] p = this.picture();
		int x = (int) Math.round(p[0]);
		int y = (int) Math.round(p[1]);
		double s = p[2];
		int w = (int) Math.round(RIM_W * s);
		int h = (int) Math.round(RIM_H * s);
		graphics.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xFF281914);
		graphics.fill(x, y, x + w, y + h, WOOD);
		graphics.fill(x + 3, y + 3, x + w - 3, y + h - 3, WOOD_LIGHT);
		this.rect(graphics, p, 28, 18, 204, 146, PAPER);
		for (int line = 0; line < 6; line++) {
			this.rect(graphics, p, 44, 34 + line * 16, 44 + (line % 3 == 2 ? 90 : 140), 37 + line * 16, 0xFFC9BC9A);
		}

		if (on.contains(TabletModule.CLIP)) {
			this.rect(graphics, p, 7, 54, 28, 114, 0xFF5A5653);
			this.rect(graphics, p, 10, 56, 23, 110, 0xFFB8B4AB);
		} else {
			this.rect(graphics, p, 31, 42, 39, 50, 0xFFB8B4AB);
			this.rect(graphics, p, 31, 114, 39, 122, 0xFFB8B4AB);
		}

		if (on.contains(TabletModule.LAMP) || on.contains(TabletModule.GLOW_LAMP)) {
			this.rect(graphics, p, 32, 3, 78, 15, 0xFFBE8036);
			this.rect(graphics, p, 36, 6, 74, 12, on.contains(TabletModule.LAMP) ? 0xFFFFF1C0 : 0xFFFFCE60);
		}

		if (on.contains(TabletModule.COMPASS)) {
			this.rect(graphics, p, 2, 2, 27, 27, 0xFFBE8036);
			this.rect(graphics, p, 5, 5, 24, 24, 0xFF19191D);
			this.rect(graphics, p, 13, 6, 16, 14, 0xFFC0392B);
		}

		if (on.contains(TabletModule.STAMP)) {
			// The ender seal: an obsidian block with a pearl in it.
			this.rect(graphics, p, 204, 144, 226, 166, 0xFF22142E);
			this.rect(graphics, p, 209, 149, 221, 161, 0xFF2A9A86);
			this.rect(graphics, p, 213, 153, 217, 157, 0xFF0E4F45);
		}

		if (on.contains(TabletModule.MAP)) {
			// A map rolled up under the bottom edge, held to it by two copper clamps: land, sea and a red ribbon.
			this.rect(graphics, p, 52, 164, 60, 172, 0xFFB26740);
			this.rect(graphics, p, 172, 164, 180, 172, 0xFFB26740);
			this.rect(graphics, p, 34, 170, 198, 184, 0xFFD9CBA0);
			this.rect(graphics, p, 66, 173, 98, 181, 0xFF4A78C2);
			this.rect(graphics, p, 134, 173, 166, 181, 0xFF7FA650);
			this.rect(graphics, p, 112, 168, 120, 186, 0xFFB3261E);
		}

		if (on.contains(TabletModule.LINK)) {
			// The antenna standing up out of the top right corner, as it does when the tablet is up: a copper cap and
			// mast leaning out a little, an amethyst at its tip.
			this.rect(graphics, p, 221, -3, 230, 6, 0xFFB26740);
			for (int step = 0; step < 18; step += 2) {
				this.rect(graphics, p, 224 + step / 4, -6 - step, 227 + step / 4, -3 - step, step == 8 ? 0xFFEEAB6A : 0xFFC0704A);
			}
			this.rect(graphics, p, 225, -31, 233, -22, 0xFF8A55C2);
			this.rect(graphics, p, 227, -30, 230, -27, 0xFFC9A2EE);
		}

		if (on.contains(TabletModule.BELL)) {
			this.rect(graphics, p, 228, 108, 236, 111, 0xFFBE8036);
			this.rect(graphics, p, 231, 111, 233, 118, 0xFF5A5653);
			this.rect(graphics, p, 227, 118, 237, 130, 0xFFFFCE60);
		}
	}

	private void rect(GuiGraphicsExtractor graphics, double[] p, int x0, int y0, int x1, int y1, int color) {
		graphics.fill((int) Math.round(p[0] + x0 * p[2]), (int) Math.round(p[1] + y0 * p[2]), (int) Math.round(p[0] + x1 * p[2]),
			(int) Math.round(p[1] + y1 * p[2]), color);
	}

	// ---- Input ---------------------------------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		ItemStack tablet = tablet(this.minecraft);
		if (this.comingUp(System.currentTimeMillis())) {
			return true;
		}

		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || tablet.isEmpty()) {
			return super.mouseClicked(event, doubleClick);
		}

		int slot = this.slotAt(event.x(), event.y(), tablet);
		if (slot >= 0) {
			this.carrying = slot;
			this.dragged = false;
			return true;
		}

		Socket socket = this.socketAt(event.x(), event.y());
		TabletModule module = socket != null ? this.shown.get(socket) : null;
		if (module != null) {
			send(new TabletFitPayload(false, module.ordinal()));
			return true;
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (this.carrying >= 0) {
			this.dragged = true;
			return true;
		}

		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (this.carrying < 0) {
			return super.mouseReleased(event);
		}

		int slot = this.carrying;
		boolean dragged = this.dragged;
		this.carrying = -1;
		this.dragged = false;
		ItemStack tablet = tablet(this.minecraft);
		// A click puts it on; so does a drop anywhere but back on the strip.
		if (!tablet.isEmpty() && (!dragged || event.y() < this.stripY())) {
			send(new TabletFitPayload(true, slot));
		}

		return true;
	}

	/** For tests: the middle of the socket this module goes in, on the screen. */
	public int[] socketCenter(TabletModule module) {
		Socket socket = Socket.of(module);
		return new int[] {this.cardX(socket) + CARD_W / 2, this.cardY(socket) + CARD_H / 2};
	}

	/** For tests: the middle of this inventory slot on the strip, or null where it isn't offered. */
	public int @Nullable [] slotCenter(int inventorySlot) {
		List<Integer> offered = this.offered(tablet(this.minecraft));
		int index = offered.indexOf(inventorySlot);
		if (index < 0) {
			return null;
		}

		int[] strip = this.stripRect(offered.size());
		return new int[] {this.slotX(strip, index) + SLOT / 2, strip[1] + 6 + SLOT / 2};
	}

	/** For tests: puts on what is in this inventory slot, or takes this module off, as the mouse would. */
	public void fit(boolean put, int which) {
		send(new TabletFitPayload(put, which));
	}

	private static void send(TabletFitPayload payload) {
		if (ClientPlatform.INSTANCE.canSend(TabletFitPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(payload);
		}
	}

	@Override
	public void tick() {
		if (tablet(this.minecraft).isEmpty()) {
			this.onClose();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Every client tick: the key opens it, with the tablet in the hand and no other screen open. */
	public static void keys(Minecraft minecraft) {
		if (GhostKeys.modulesPressed() && minecraft.gui.screen() == null) {
			open(minecraft);
		}
	}

	/** Opens it with the tablet in the hand, from the key or the tablet's sheet. */
	public static void open(Minecraft minecraft) {
		if (!tablet(minecraft).isEmpty()) {
			minecraft.gui.setScreen(new TabletModulesScreen());
		}
	}
}
