package com.vvvlg.fairtrade.client.winter;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.Ornaments;
import com.vvvlg.fairtrade.network.FirHangPayload;
import com.vvvlg.fairtrade.network.FirPayload;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import org.jspecify.annotations.Nullable;

/**
 * Dressing a fir: the fir drawn flat on the left with a ring at each place an ornament can hang, the player's ornaments
 * on the right. Pick an ornament, then click a place to hang it; click an ornament on the fir to take it back. The star
 * goes only on the top. The server does it all ({@link FirHangPayload}) and sends the fir back as it is now.
 */
public class FirScreen extends Screen {
	private static final int PANEL = 0xEE10201A;
	private static final int BORDER = 0xFFC9A54A;
	private static final int GOLD = 0xFFFFD86A;
	private static final int TEXT = 0xFFF1EFE6;
	private static final int MUTED = 0xFFA9B8A2;
	private static final int DIM = 0xFF56665A;
	private static final int[] NEEDLES = {0xFF1F4D2A, 0xFF2E6B3A, 0xFF3F8A4A};
	private static final int TREE_W = 150;
	private static final int TREE_H = 176;
	private static final int LIST_W = 112;
	private static final int ROW = 22;
	private FirPayload fir;
	private Ornaments.@Nullable Kind picked;

	public FirScreen(FirPayload fir) {
		super(Component.translatable("fairtrade.fir.title"));
		this.fir = fir;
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

	// ---- Where things are --------------------------------------------------------------------------------------------

	private int left() {
		return (this.width - TREE_W - LIST_W - 24) / 2;
	}

	private int top() {
		return (this.height - TREE_H - 34) / 2 + 22;
	}

	private int listX() {
		return this.left() + TREE_W + 16;
	}

	/** A place's middle on the screen. */
	private int[] spotAt(int index) {
		Ornaments.Spot spot = Ornaments.spots(this.fir.height()).get(index);
		return new int[] {this.left() + (int) Math.round(spot.screenX() * TREE_W), this.top() + 8 + (int) Math.round(spot.screenY() * (TREE_H - 34))};
	}

	private int spotUnder(double x, double y) {
		int count = Ornaments.spots(this.fir.height()).size();
		for (int i = 0; i < count; i++) {
			int[] at = this.spotAt(i);
			if (Math.abs(x - at[0]) <= 8 && Math.abs(y - at[1]) <= 8) {
				return i;
			}
		}

		return -1;
	}

	private Ornaments.@Nullable Kind kindUnder(double x, double y) {
		Ornaments.Kind[] kinds = Ornaments.Kind.values();
		for (int i = 0; i < kinds.length; i++) {
			int rowY = this.top() + 14 + i * ROW;
			if (x >= this.listX() && x < this.listX() + LIST_W && y >= rowY && y < rowY + ROW - 2) {
				return kinds[i];
			}
		}

		return null;
	}

	/** For tests: a place's middle on the screen. */
	public int[] spotCenter(int index) {
		return this.spotAt(index);
	}

	/** For tests: an ornament's row on the right. */
	public int[] kindCenter(Ornaments.Kind kind) {
		return new int[] {this.listX() + LIST_W / 2, this.top() + 14 + kind.ordinal() * ROW + ROW / 2 - 1};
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
		byte kind = index < this.fir.hung().length ? this.fir.hung()[index] : -1;
		return kind >= 0 && kind < Ornaments.Kind.values().length ? Ornaments.Kind.values()[kind] : null;
	}

	// ---- Drawing -------------------------------------------------------------------------------------------------------

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		graphics.fill(0, 0, this.width, this.height, 0x70000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int left = this.left();
		int top = this.top();
		panel(graphics, left - 8, top - 26, TREE_W + LIST_W + 40, TREE_H + 44);
		int hungCount = 0;
		List<Ornaments.Spot> spots = Ornaments.spots(this.fir.height());
		for (int i = 0; i < spots.size(); i++) {
			hungCount += this.hungAt(i) != null ? 1 : 0;
		}

		graphics.centeredText(this.font, this.title.copy().append("  ").append(Component.translatable("fairtrade.fir.count", hungCount, spots.size())),
			left + (TREE_W + LIST_W + 24) / 2, top - 18, GOLD);
		this.tree(graphics);
		int hovered = this.spotUnder(mouseX, mouseY);
		for (int i = 0; i < spots.size(); i++) {
			int[] at = this.spotAt(i);
			Ornaments.Kind hung = this.hungAt(i);
			boolean fits = this.picked != null && hung == null && (this.picked == Ornaments.Kind.STAR) == (i == 0);
			if (hung != null) {
				graphics.item(new ItemStack(FairTradeContent.ornament(hung)), at[0] - 8, at[1] - 8);
			} else {
				ring(graphics, at[0], at[1], i == hovered ? GOLD : fits ? 0xFFF2F6F8 : i == 0 ? 0xC0FFE27A : 0x90F2F6F8);
			}

			if (i == hovered) {
				graphics.fill(at[0] - 9, at[1] + 8, at[0] + 9, at[1] + 9, GOLD);
			}
		}

		this.list(graphics, mouseX, mouseY);
		Component hint = this.hint(hovered);
		graphics.centeredText(this.font, hint, left + (TREE_W + LIST_W + 24) / 2, top + TREE_H + 4, MUTED);
	}

	/** The fir, flat: tiers widening downwards, snow on each, the trunk and its stand. */
	private void tree(GuiGraphicsExtractor graphics) {
		int left = this.left();
		int top = this.top() + 8;
		int high = TREE_H - 34;
		int middle = left + TREE_W / 2;
		int tiers = this.fir.height() == 1 ? 3 : this.fir.height() == 2 ? 5 : 7;
		for (int row = 0; row <= high; row++) {
			double y = row / (double) high;
			double inTier = y * tiers - Math.floor(y * tiers);
			double half = (0.1 + 0.38 * y) * (0.72 + 0.28 * inTier) * TREE_W;
			int color = NEEDLES[inTier < 0.18 ? 2 : inTier > 0.8 ? 0 : 1];
			if (inTier < 0.06 && row > 2) {
				color = 0xFFE9EEF0;
			}

			graphics.fill(middle - (int) half, top + row, middle + (int) half + 1, top + row + 1, color);
		}

		graphics.fill(middle - 5, top + high, middle + 6, top + high + 10, 0xFF6B4A2B);
		boolean pot = this.fir.height() == 1;
		graphics.fill(middle - (pot ? 16 : 28), top + high + 10, middle + (pot ? 17 : 29), top + high + 16, pot ? 0xFFA8322B : 0xFF4A3220);
	}

	/** The player's ornaments: how many of each, the picked one lit. */
	private void list(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int x = this.listX();
		graphics.text(this.font, Component.translatable("fairtrade.fir.yours"), x, this.top(), MUTED, false);
		Ornaments.Kind under = this.kindUnder(mouseX, mouseY);
		Ornaments.Kind[] kinds = Ornaments.Kind.values();
		for (int i = 0; i < kinds.length; i++) {
			Ornaments.Kind kind = kinds[i];
			int y = this.top() + 14 + i * ROW;
			int count = count(this.minecraft, kind);
			boolean picked = kind == this.picked;
			graphics.fill(x, y, x + LIST_W, y + ROW - 2, picked ? 0xFF3A5A30 : kind == under ? 0xFF22382C : 0xFF16281F);
			if (picked) {
				graphics.fill(x, y, x + 2, y + ROW - 2, GOLD);
			}

			ItemStack stack = new ItemStack(FairTradeContent.ornament(kind));
			graphics.item(stack, x + 4, y + 2);
			graphics.text(this.font, stack.getHoverName(), x + 24, y + 2, count > 0 ? TEXT : DIM, false);
			graphics.text(this.font, count == Integer.MAX_VALUE ? Component.literal("∞") : Component.literal("× " + count), x + 24, y + 11,
				count > 0 ? MUTED : DIM, false);
		}
	}

	/** What a click would do now. */
	private Component hint(int hovered) {
		if (hovered >= 0 && this.hungAt(hovered) != null) {
			return Component.translatable("fairtrade.fir.hint.take");
		}

		if (hovered == 0 && this.picked != Ornaments.Kind.STAR) {
			return Component.translatable("fairtrade.fir.hint.star");
		}

		if (this.picked == null) {
			return Component.translatable(this.anyOrnament() ? "fairtrade.fir.hint.pick" : "fairtrade.fir.hint.none");
		}

		return Component.translatable(hovered >= 0 ? "fairtrade.fir.hint.hang" : "fairtrade.fir.hint.place", new ItemStack(FairTradeContent.ornament(this.picked)).getHoverName());
	}

	private boolean anyOrnament() {
		for (Ornaments.Kind kind : Ornaments.Kind.values()) {
			if (count(this.minecraft, kind) > 0) {
				return true;
			}
		}

		return false;
	}

	private static void ring(GuiGraphicsExtractor graphics, int x, int y, int color) {
		graphics.fill(x - 3, y - 4, x + 4, y - 3, color);
		graphics.fill(x - 3, y + 4, x + 4, y + 5, color);
		graphics.fill(x - 4, y - 3, x - 3, y + 4, color);
		graphics.fill(x + 4, y - 3, x + 5, y + 4, color);
	}

	private static void panel(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		graphics.fill(x, y, x + width, y + height, PANEL);
		graphics.fill(x, y, x + width, y + 1, BORDER);
		graphics.fill(x, y + height - 1, x + width, y + height, BORDER);
		graphics.fill(x, y, x + 1, y + height, BORDER);
		graphics.fill(x + width - 1, y, x + width, y + height, BORDER);
	}

	// ---- Input ---------------------------------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return super.mouseClicked(event, doubleClick);
		}

		Ornaments.Kind kind = this.kindUnder(event.x(), event.y());
		if (kind != null) {
			this.picked = kind == this.picked || count(this.minecraft, kind) <= 0 ? null : kind;
			return true;
		}

		int spot = this.spotUnder(event.x(), event.y());
		if (spot >= 0) {
			if (this.hungAt(spot) != null) {
				send(new FirHangPayload(this.fir.foot(), spot, -1));
			} else if (spot == 0 && count(this.minecraft, Ornaments.Kind.STAR) > 0) {
				send(new FirHangPayload(this.fir.foot(), spot, Ornaments.Kind.STAR.ordinal()));
			} else if (this.picked != null && this.picked != Ornaments.Kind.STAR && spot != 0) {
				send(new FirHangPayload(this.fir.foot(), spot, this.picked.ordinal()));
			}

			return true;
		}

		return super.mouseClicked(event, doubleClick);
	}

	private static void send(FirHangPayload payload) {
		if (ClientPlatform.INSTANCE.canSend(FirHangPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(payload);
		}
	}

	@Override
	public void tick() {
		if (this.minecraft.player == null || this.minecraft.player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(this.fir.foot())) > 64.0) {
			this.onClose();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
