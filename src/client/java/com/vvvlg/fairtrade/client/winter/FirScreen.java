package com.vvvlg.fairtrade.client.winter;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.Ornaments;
import com.vvvlg.fairtrade.network.FirHangPayload;
import com.vvvlg.fairtrade.network.FirPayload;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * Dressing a fir in the world: the camera flies from the eyes to stand before the fir ({@link FirView}), the interface
 * goes, and the places on its branches light up. The player's ornaments lie in a strip below: pick one (or drag it) and
 * click a lit place to hang it; a garland goes round a lit ring instead. A click on what hangs takes it back. Dragging
 * the mouse elsewhere walks the camera round the fir, the wheel brings it nearer. The server does the hanging
 * ({@link FirHangPayload}) and sends the fir back as it is now.
 */
public class FirScreen extends Screen {
	private static final int PANEL = 0xD010201A;
	private static final int BORDER = 0xFFC9A54A;
	private static final int GOLD = 0xFFFFD86A;
	private static final int TEXT = 0xFFF1EFE6;
	private static final int MUTED = 0xFFC9D4C2;
	private static final int DIM = 0xFF6F7F72;
	private static final int SLOT = 22;
	/** How near the mouse must come to a place's middle, at the least, in screen pixels. */
	private static final double NEAR = 7.0;
	private FirPayload fir;
	private Ornaments.@Nullable Kind picked;
	/** Whether the camera has been sent to the fir for this screen. */
	private boolean started;
	/** Pressed on the strip, a kind is carried: let go over a place, it hangs there. */
	private boolean carrying;
	private boolean dragged;
	private boolean turning;

	public FirScreen(FirPayload fir) {
		super(Component.translatable("fairtrade.fir.title"));
		this.fir = fir;
	}

	/** The fir's lowest block. */
	public BlockPos foot() {
		return this.fir.foot();
	}

	/** From the server: opens the fir's screen, or brings the open one up to date. */
	public static void receive(FirPayload payload) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.gui.screen() instanceof FirScreen open && open.fir.foot().equals(payload.foot())) {
			open.fir = payload;
			if (open.picked != null && count(minecraft, open.picked) <= 0) {
				open.picked = null;
			}
		} else {
			minecraft.gui.setScreen(new FirScreen(payload));
		}
	}

	@Override
	protected void init() {
		super.init();
		// Once: init runs again when the window is resized, and the camera keeps where it was turned and zoomed.
		if (this.minecraft.player != null && !this.started) {
			this.started = true;
			FirView.start(this.fir.foot(), this.fir.height(), this.minecraft.player.getEyePosition());
		}
	}

	@Override
	public void removed() {
		FirView.stop();
		super.removed();
	}

	// ---- Where things are --------------------------------------------------------------------------------------------

	private int stripX() {
		return (this.width - Ornaments.Kind.values().length * (SLOT + 2)) / 2;
	}

	private int stripY() {
		return this.height - SLOT - 8;
	}

	private Ornaments.@Nullable Kind kindUnder(double x, double y) {
		Ornaments.Kind[] kinds = Ornaments.Kind.values();
		for (int i = 0; i < kinds.length; i++) {
			int slotX = this.stripX() + i * (SLOT + 2);
			if (x >= slotX && x < slotX + SLOT && y >= this.stripY() && y < this.stripY() + SLOT) {
				return kinds[i];
			}
		}

		return null;
	}

	/** A place's middle on the screen and its size there (radius, pixels), or null where it can't be seen. */
	private double @Nullable [] onScreen(Ornaments.Spot spot) {
		if (!spot.top() && !FirView.facing(spot.angle())) {
			return null;
		}

		double[] at = FirView.project(spot.at(this.fir.foot()), this.width, this.height);
		if (at == null) {
			return null;
		}

		double half = Math.tan(Math.toRadians(this.minecraft.options.fov().get()) / 2.0);
		return new double[] {at[0], at[1], Math.max(3.0, 0.13 / (at[2] * half) * this.height / 2.0)};
	}

	/** The place (a spot, or a garland's ring) the mouse is over, or -1; with a garland picked, first a ring it would go round. */
	private int placeUnder(double x, double y) {
		if (!FirView.settled() || this.kindUnder(x, y) != null) {
			return -1;
		}

		if (this.picked != null && this.picked.garland()) {
			int ring = this.ringUnder(x, y);
			if (ring >= 0 && this.fits(ring)) {
				return ring;
			}
		}

		int spot = this.spotUnder(x, y);
		return spot >= 0 ? spot : this.ringUnder(x, y);
	}

	/** The spot for one ornament the mouse is over, or -1. */
	private int spotUnder(double x, double y) {
		List<Ornaments.Spot> spots = Ornaments.spots(this.fir.height());
		int best = -1;
		double bestDistance = Double.MAX_VALUE;
		for (int i = 0; i < spots.size(); i++) {
			double[] at = this.onScreen(spots.get(i));
			if (at != null) {
				double distance = Math.hypot(x - at[0], y - at[1]);
				if (distance <= Math.max(NEAR, at[2] * 1.4) && distance < bestDistance) {
					best = i;
					bestDistance = distance;
				}
			}
		}

		return best;
	}

	/** The garland place the mouse is over, or -1. */
	private int ringUnder(double x, double y) {
		List<Ornaments.Spot> spots = Ornaments.spots(this.fir.height());
		// A garland's ring: the nearest line round it to the mouse, where it faces the camera. Lights and tinsel go round each
		// ring: with a garland picked, the other kind's empty place is no place to hover.
		int nearest = -1;
		double nearestDistance = 5.0;
		for (int index = spots.size(); index < Ornaments.places(this.fir.height()); index++) {
			if (this.picked != null && this.picked.garland() && Ornaments.garlandKind(this.fir.height(), index) != this.picked && this.hungAt(index) == null) {
				continue;
			}

			List<double[]> line = this.ringOnScreen(index);
			for (int i = 0; i + 1 < line.size(); i++) {
				double[] a = line.get(i);
				double[] b = line.get(i + 1);
				double distance = a != null && b != null ? toSegment(x, y, a, b) : Double.MAX_VALUE;
				if (distance < nearestDistance) {
					nearest = index;
					nearestDistance = distance;
				}
			}
		}

		return nearest;
	}

	/** A garland place's points round its ring on the screen, a null where the fir hides it; closed (the first again at the end). */
	private List<double[]> ringOnScreen(int index) {
		List<Ornaments.Spot> points = Ornaments.garlandPoints(this.fir.height(), index);
		java.util.ArrayList<double[]> line = new java.util.ArrayList<>();
		for (int i = 0; i <= points.size(); i++) {
			Ornaments.Spot point = points.get(i % points.size());
			line.add(FirView.facing(point.angle()) ? FirView.project(point.at(this.fir.foot()), this.width, this.height) : null);
		}

		return line;
	}

	private static double toSegment(double x, double y, double[] a, double[] b) {
		double dx = b[0] - a[0];
		double dy = b[1] - a[1];
		double along = Math.clamp(((x - a[0]) * dx + (y - a[1]) * dy) / Math.max(1e-6, dx * dx + dy * dy), 0.0, 1.0);
		return Math.hypot(x - (a[0] + dx * along), y - (a[1] + dy * along));
	}

	/** For tests: a place's middle on the screen (a garland's: the point of its ring nearest the camera), or null unseen. */
	public int @Nullable [] spotCenter(int index) {
		List<Ornaments.Spot> spots = Ornaments.spots(this.fir.height());
		if (index < spots.size()) {
			double[] at = this.onScreen(spots.get(index));
			return at == null ? null : new int[] {(int) Math.round(at[0]), (int) Math.round(at[1])};
		}

		double[] nearest = null;
		for (double[] point : this.ringOnScreen(index)) {
			if (point != null && (nearest == null || point[2] < nearest[2])) {
				nearest = point;
			}
		}

		return nearest == null ? null : new int[] {(int) Math.round(nearest[0]), (int) Math.round(nearest[1])};
	}

	/** For tests: an ornament's slot in the strip. */
	public int[] kindCenter(Ornaments.Kind kind) {
		return new int[] {this.stripX() + kind.ordinal() * (SLOT + 2) + SLOT / 2, this.stripY() + SLOT / 2};
	}

	/** For tests: whether the camera stands before the fir. */
	public boolean settled() {
		return FirView.settled();
	}

	private static int count(Minecraft minecraft, Ornaments.Kind kind) {
		if (minecraft.player == null) {
			return 0;
		}

		if (minecraft.player.isCreative()) {
			return Integer.MAX_VALUE;
		}

		Inventory inventory = minecraft.player.getInventory();
		int count = 0;
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (Ornaments.kind(stack) == kind) {
				count += stack.getCount();
			}
		}

		return count;
	}

	private Ornaments.@Nullable Kind hungAt(int index) {
		int kind = index < this.fir.hung().length ? this.fir.hung()[index] : -1;
		kind = kind < 0 ? kind : kind & ~FirPayload.VILLAGE;
		return kind >= 0 && kind < Ornaments.Kind.values().length ? Ornaments.Kind.values()[kind] : null;
	}

	/** The village hung it: it stays on. */
	private boolean villageAt(int index) {
		return index < this.fir.hung().length && this.fir.hung()[index] >= 0 && (this.fir.hung()[index] & FirPayload.VILLAGE) != 0;
	}

	private boolean fits(int index) {
		return this.picked != null && this.hungAt(index) == null && Ornaments.fits(this.fir.height(), index, this.picked);
	}

	// ---- Drawing -------------------------------------------------------------------------------------------------------

	/** The world stays as it is round the fir: nothing over it. */
	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int places = Ornaments.places(this.fir.height());
		int hungCount = 0;
		for (int i = 0; i < places; i++) {
			hungCount += this.hungAt(i) != null ? 1 : 0;
		}

		Component title = this.title.copy().append("  ").append(Component.translatable("fairtrade.fir.count", hungCount, places));
		int titleW = Math.max(this.font.width(title), this.font.width(Component.translatable("fairtrade.fir.controls"))) + 16;
		panel(graphics, (this.width - titleW) / 2, 4, titleW, 26);
		graphics.centeredText(this.font, title, this.width / 2, 8, GOLD);
		graphics.centeredText(this.font, Component.translatable("fairtrade.fir.controls"), this.width / 2, 19, MUTED);
		int hovered = this.placeUnder(mouseX, mouseY);
		if (FirView.settled()) {
			this.places(graphics, hovered);
		}

		this.strip(graphics, mouseX, mouseY);
		Component hint = this.hint(hovered, this.kindUnder(mouseX, mouseY));
		int hintW = this.font.width(hint) + 12;
		graphics.fill((this.width - hintW) / 2, this.stripY() - 16, (this.width + hintW) / 2, this.stripY() - 4, 0xA0000000);
		graphics.centeredText(this.font, hint, this.width / 2, this.stripY() - 14, TEXT);
		if (this.picked != null && (this.carrying || this.kindUnder(mouseX, mouseY) == null)) {
			graphics.item(new ItemStack(FairTradeContent.ornament(this.picked)), mouseX - 8, mouseY - 8);
		}
	}

	/** The places on the fir: lit where the picked ornament can go, faint where nothing is picked, a ring round the hovered one. */
	private void places(GuiGraphicsExtractor graphics, int hovered) {
		long now = System.currentTimeMillis();
		float pulse = 0.65F + 0.35F * (float) Math.sin(now / 180.0);
		List<Ornaments.Spot> spots = Ornaments.spots(this.fir.height());
		boolean garland = this.picked != null && this.picked.garland();
		for (int i = 0; i < spots.size(); i++) {
			double[] at = this.onScreen(spots.get(i));
			if (at == null) {
				continue;
			}

			int x = (int) Math.round(at[0]);
			int y = (int) Math.round(at[1]);
			int r = (int) Math.round(at[2]);
			if (i == hovered) {
				circle(graphics, x, y, r + 2, GOLD, 2);
			} else if (this.fits(i)) {
				circle(graphics, x, y, r, (int) (pulse * 255) << 24 | 0xFFFFFF, 2);
			} else if (this.picked == null && this.hungAt(i) == null || this.picked != null && !garland && this.hungAt(i) == null && i == 0) {
				circle(graphics, x, y, Math.max(2, r / 2), 0x90FFFFFF, 1);
			}
		}

		for (int index = spots.size(); index < Ornaments.places(this.fir.height()); index++) {
			int color = index == hovered ? GOLD : garland && this.fits(index) ? (int) (pulse * 255) << 24 | 0xFFFFFF : 0;
			if (color == 0) {
				continue;
			}

			List<double[]> line = this.ringOnScreen(index);
			for (int i = 0; i + 1 < line.size(); i++) {
				double[] a = line.get(i);
				double[] b = line.get(i + 1);
				if (a == null || b == null) {
					continue;
				}

				int dots = Math.max(3, (int) (Math.hypot(b[0] - a[0], b[1] - a[1]) / 4.0));
				for (int dot = 0; dot < dots; dot++) {
					double t = dot / (double) dots;
					int x = (int) Math.round(a[0] + (b[0] - a[0]) * t);
					int y = (int) Math.round(a[1] + (b[1] - a[1]) * t);
					graphics.fill(x + 1, y + 1, x + 3, y + 3, 0x30000000);
					graphics.fill(x, y, x + 2, y + 2, color);
				}
			}
		}
	}

	/** A ring round a middle, a faint shadow under it so that it shows on snow and sky alike. */
	private static void circle(GuiGraphicsExtractor graphics, int x, int y, int radius, int color, int size) {
		int steps = Math.max(16, radius * 6);
		for (int i = 0; i < steps; i++) {
			double angle = Math.PI * 2 * i / steps;
			int px = x + (int) Math.round(Math.cos(angle) * radius);
			int py = y + (int) Math.round(Math.sin(angle) * radius);
			graphics.fill(px + 1, py + 1, px + size + 1, py + size + 1, 0x30000000);
		}

		for (int i = 0; i < steps; i++) {
			double angle = Math.PI * 2 * i / steps;
			int px = x + (int) Math.round(Math.cos(angle) * radius);
			int py = y + (int) Math.round(Math.sin(angle) * radius);
			graphics.fill(px, py, px + size, py + size, color);
		}
	}

	/** The player's ornaments below: how many of each, the picked one lit. */
	private void strip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		Ornaments.Kind[] kinds = Ornaments.Kind.values();
		int x0 = this.stripX();
		int y = this.stripY();
		panel(graphics, x0 - 5, y - 4, kinds.length * (SLOT + 2) + 8, SLOT + 8);
		Ornaments.Kind under = this.kindUnder(mouseX, mouseY);
		for (int i = 0; i < kinds.length; i++) {
			Ornaments.Kind kind = kinds[i];
			int x = x0 + i * (SLOT + 2);
			int count = count(this.minecraft, kind);
			boolean picked = kind == this.picked;
			graphics.fill(x, y, x + SLOT, y + SLOT, picked ? 0xFF3A5A30 : kind == under ? 0xFF2A4434 : 0xFF0E1C14);
			if (picked) {
				frame(graphics, x - 1, y - 1, SLOT + 2, SLOT + 2, GOLD);
			}

			if (!picked || !this.carrying) {
				graphics.item(new ItemStack(FairTradeContent.ornament(kind)), x + 3, y + 3);
			}

			if (count <= 0) {
				graphics.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, 0xB00E1C14);
			}

			String label = count == Integer.MAX_VALUE ? "∞" : Integer.toString(count);
			graphics.text(this.font, Component.literal(label), x + SLOT - 1 - this.font.width(label), y + SLOT - 8, count > 0 ? TEXT : DIM, true);
		}
	}

	/** What a click would do now; over the strip, which ornament that is. */
	private Component hint(int hovered, Ornaments.@Nullable Kind overStrip) {
		if (overStrip != null) {
			return new ItemStack(FairTradeContent.ornament(overStrip)).getHoverName();
		}

		if (hovered >= 0 && this.villageAt(hovered)) {
			return Component.translatable("fairtrade.fir.hint.village");
		}

		if (hovered >= 0 && this.hungAt(hovered) != null) {
			return Component.translatable("fairtrade.fir.hint.take");
		}

		if (hovered == 0 && this.picked != Ornaments.Kind.STAR) {
			return Component.translatable("fairtrade.fir.hint.star");
		}

		if (this.picked == null) {
			return Component.translatable(this.anyOrnament() ? "fairtrade.fir.hint.pick" : "fairtrade.fir.hint.none");
		}

		Component name = new ItemStack(FairTradeContent.ornament(this.picked)).getHoverName();
		if (this.picked.garland()) {
			return Component.translatable(hovered >= 0 ? "fairtrade.fir.hint.wrap" : "fairtrade.fir.hint.garland", name);
		}

		return Component.translatable(hovered >= 0 ? "fairtrade.fir.hint.hang" : "fairtrade.fir.hint.place", name);
	}

	private boolean anyOrnament() {
		for (Ornaments.Kind kind : Ornaments.Kind.values()) {
			if (count(this.minecraft, kind) > 0) {
				return true;
			}
		}

		return false;
	}

	private static void panel(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		graphics.fill(x, y, x + width, y + height, PANEL);
		frame(graphics, x, y, width, height, BORDER);
	}

	private static void frame(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
		graphics.fill(x, y, x + width, y + 1, color);
		graphics.fill(x, y + height - 1, x + width, y + height, color);
		graphics.fill(x, y, x + 1, y + height, color);
		graphics.fill(x + width - 1, y, x + width, y + height, color);
	}

	// ---- Input ---------------------------------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			this.picked = null;
			return true;
		}

		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return super.mouseClicked(event, doubleClick);
		}

		Ornaments.Kind kind = this.kindUnder(event.x(), event.y());
		if (kind != null) {
			boolean have = count(this.minecraft, kind) > 0;
			this.picked = kind == this.picked || !have ? null : kind;
			this.carrying = this.picked != null;
			this.dragged = false;
			return true;
		}

		int place = this.placeUnder(event.x(), event.y());
		if (place >= 0) {
			this.act(place);
			return true;
		}

		this.turning = true;
		return true;
	}

	/** A click on a place: take back what hangs there, or hang the picked ornament (the star goes on top by itself). */
	private void act(int place) {
		if (this.villageAt(place)) {
			return;
		}

		if (this.hungAt(place) != null) {
			send(new FirHangPayload(this.fir.foot(), place, -1));
		} else if (place == 0 && count(this.minecraft, Ornaments.Kind.STAR) > 0) {
			send(new FirHangPayload(this.fir.foot(), place, Ornaments.Kind.STAR.ordinal()));
		} else if (this.fits(place)) {
			send(new FirHangPayload(this.fir.foot(), place, this.picked.ordinal()));
		}
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (this.carrying) {
			this.dragged = true;
			return true;
		}

		if (this.turning) {
			FirView.turn(dx, dy);
			return true;
		}

		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		boolean was = this.carrying || this.turning;
		if (this.carrying && this.dragged) {
			int place = this.placeUnder(event.x(), event.y());
			if (place >= 0 && this.fits(place)) {
				this.act(place);
			}
		}

		this.carrying = false;
		this.dragged = false;
		this.turning = false;
		return was || super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		FirView.zoom(scrollY);
		return true;
	}

	private static void send(FirHangPayload payload) {
		if (ClientPlatform.INSTANCE.canSend(FirHangPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(payload);
		}
	}

	@Override
	public void tick() {
		if (this.minecraft.player == null || this.minecraft.player.distanceToSqr(Vec3.atCenterOf(this.fir.foot())) > 64.0) {
			this.onClose();
			return;
		}

		// The last one of the picked kind hung: nothing left in the hand.
		if (this.picked != null && count(this.minecraft, this.picked) <= 0) {
			this.picked = null;
			this.carrying = false;
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
