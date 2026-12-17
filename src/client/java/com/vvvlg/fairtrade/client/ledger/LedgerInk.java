package com.vvvlg.fairtrade.client.ledger;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.union.SheetInk;
import com.vvvlg.fairtrade.core.HandMath;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The ledger's spread printed on the pages of the book come up from the hand. The screen draws on it as on itself
 * ({@link LedgerCanvas}), a frame at a time, in the spread's pixels; it keeps that in the book's own look (warm inks on
 * parchment, cloth bookmarks, a printed photo) and the hand's renderer puts it on the two tilted pages of the open model
 * ({@link LedgerInHand#draw}): pixels baked flat, letters as the game's text, items as an inventory shows them. The
 * mouse is traced back onto the pages through the pose they were last drawn with.
 */
final class LedgerInk implements LedgerCanvas {
	private static final int WIDTH = LedgerBookScreen.SPREAD_W / 2;
	private static final int HEIGHT = LedgerBookScreen.SPREAD_H;
	/** The bookmarks stand this far over the top of the left page. */
	private static final int OVER = 22;
	/** The right page's print starts this much further from the spine, clear of the ribbon. */
	private static final int RIGHT_IN = 5;
	/** How long a page takes to go over, in ms. */
	private static final double TURN = 360.0;
	/** The hand drew the pages this recently, in ns, or the screen draws the spread flat. */
	private static final long FRESH = 250_000_000L;
	/** Layers over the model's page: the loose sheets, the pixels (letters one over), the ribbon, the items, their counts. */
	private static final int NOTES = 1;
	private static final int ART = 2;
	private static final int RIBBON_LAYER = 4;
	private static final int ITEMS = 5;
	private static final int COUNTS = 7;
	/** How thick an item lies on the page, of its size. */
	private static final float ITEM_DEPTH = 0.4F / 16.0F;
	/** An item's front turned up, to where the world's light comes from. */
	private static final Matrix3f FACING_LIGHT = new Matrix3f().rotationX((float) -Math.PI / 2.0F);

	private static final int INK = 0xFF422D20;
	private static final int RUSSET = 0xFF913C28;
	private static final int TEAL = 0xFF245F56;
	private static final int GOLD = 0xFFB88A49;
	private static final int RULE = 0xFFDABF8F;
	private static final int MUTED = 0xFF755637;
	private static final int RED = 0xFFA8321E;
	private static final int HOVER = 0x38B88A49;
	private static final int SLOT_FILL = 0xFFF9EACA;
	private static final int PHOTO_PAPER = 0xFFFFF8E2;
	private static final int LEATHER = 0xFF74442D;
	private static final int[] CLOTH = {0xFF76513A, TEAL, 0xFFA14430, 0xFF415476};
	private static final int THREAD = 0xFFFFE6AC;

	private static final Matrix4f LEFT = LedgerInHand.pageFrame(false);
	private static final Matrix4f RIGHT = LedgerInHand.pageFrame(true);
	// Loose sheets and the bookmark in open.json, in model coordinates.
	private static final Matrix4f NOTE_LEFT = rotate(1.5F, 2.25F, 0, 17.79112F, 6.63886F, 2.36501F)
		.translate(16, 3.25F, -2.25F).mul(pageAxes());
	private static final Matrix4f NOTE_RIGHT = rotate(2.75F, 0.5F, 10.25F, -15, -2.5F, 0)
		.translate(17.25F, 1.5F, 8).mul(pageAxes());
	private static final Matrix4f RIBBON = rotate(1, 1, 7, 1.3378F, -14.94159F, -90.17544F)
		.translate(0.75F, 15.5F, 7).rotateY((float) -Math.PI / 2).scale(0.05F, -0.05F, 0.05F);
	private static final SheetInk NOTE_SHEET = notes();
	private static final SheetInk SILK = ribbon();

	private final Font font;
	private final LedgerPortrait portraits = new LedgerPortrait();
	/** The frame being recorded, and the last one recorded, which the hand draws. */
	private Sheet recording = new Sheet(1.0);
	private Sheet shown = new Sheet(1.0);
	/** Each page's pixels to the eyes, as last drawn; how far the hand's view reaches up at a unit away. */
	private final Matrix4f[] eyes = {new Matrix4f(), new Matrix4f()};
	private float halfView;
	private long drawnAt = Long.MIN_VALUE / 2;

	/** One frame of the spread: each page's pixels and letters, the items on them, and over those their counts. */
	private static final class Sheet {
		final SheetInk[] ink;
		final SheetInk[] over;
		final List<Item> items = new ArrayList<>();
		List<Component> tooltip = List.of();
		/** Of the pixels, to bake them again only when they change. */
		int hash;
		SheetInk[] baked;
		SheetInk[] letters;

		Sheet(double shown) {
			this.ink = new SheetInk[] {paper(0, shown), paper(1, shown)};
			this.over = new SheetInk[] {new SheetInk(shown), new SheetInk(shown)};
			this.hash = Double.hashCode(shown);
		}
	}

	private record Item(ItemStack stack, int side, int x, int y, int size) {
	}

	LedgerInk(Font font) {
		this.font = font;
	}

	// ---- Recording, from the screen -------------------------------------------------------------------------------------

	/** A new frame: it shows as much as the book has come up. */
	void begin() {
		this.recording = new Sheet(Math.clamp((LedgerInHand.raised() - 0.7) / 0.3, 0.0, 1.0));
	}

	/** The frame is done: the hand draws it from now on, its pixels baked unless they are the last frame's. */
	void end() {
		Sheet sheet = this.recording;
		if (this.shown.baked != null && this.shown.hash == sheet.hash) {
			sheet.baked = this.shown.baked;
		} else {
			sheet.baked = new SheetInk[2];
			for (int side = 0; side < 2; side++) {
				sheet.baked[side] = sheet.ink[side].flattened(WIDTH, HEIGHT + OVER, true);
			}
		}

		sheet.letters = new SheetInk[] {sheet.ink[0].letters(), sheet.ink[1].letters()};
		this.shown = sheet;
	}

	/** The tooltip asked for in the last frame, none if empty. */
	List<Component> tooltip() {
		return this.shown.tooltip;
	}

	@Override
	public void fill(int x0, int y0, int x1, int y1, int argb) {
		int color = tone(argb);
		this.recording.hash = 31 * this.recording.hash + Arrays.hashCode(new int[] {x0, y0, x1, y1, color});
		if (x0 < WIDTH) {
			this.recording.ink[0].fill(x0, y0 + OVER, Math.min(x1, WIDTH), y1 + OVER, color);
		}

		if (x1 > WIDTH) {
			this.recording.ink[1].fill(local(1, Math.max(x0, WIDTH)), y0 + OVER, local(1, x1), y1 + OVER, color);
		}
	}

	@Override
	public void text(Font font, FormattedCharSequence text, int x, int y, int argb) {
		int side = x < WIDTH ? 0 : 1;
		this.recording.ink[side].letter(font, text, local(side, x), y + OVER, tone(argb));
	}

	@Override
	public void item(ItemStack stack, int x, int y, int size) {
		if (!stack.isEmpty()) {
			int side = x < WIDTH ? 0 : 1;
			this.recording.items.add(new Item(stack, side, local(side, x), y, size));
		}
	}

	/** The count in the corner, dark: the slots here are pale. */
	@Override
	public void decorations(Font font, ItemStack stack, int x, int y) {
		if (stack.getCount() != 1) {
			String count = String.valueOf(stack.getCount());
			int side = x < WIDTH ? 0 : 1;
			this.recording.over[side].letter(font, Component.literal(count), local(side, x) + 17 - font.width(count), y + 9 + OVER, INK);
		}
	}

	/** Where x of the spread is on its page. */
	private static int local(int side, int x) {
		return side == 0 ? x : x - WIDTH + RIGHT_IN;
	}

	@Override
	public void slot(int x, int y) {
		this.fill(x, y, x + 18, y + 18, RULE);
		this.fill(x + 1, y + 1, x + 17, y + 17, SLOT_FILL);
	}

	@Override
	public void arrow(int x, int y, boolean right, boolean hovered) {
		int color = hovered ? RUSSET : TEAL;
		int w = LedgerBookScreen.ARROW_W;
		// A shaft and a head, drawn pointing right and mirrored for left.
		this.mirrored(x, w, right, 0, y + 4, 12, y + 7, color);
		for (int i = 0; i < 6; i++) {
			this.mirrored(x, w, right, 9 + i, y + i, 12 + i, y + 11 - i, color);
		}
	}

	private void mirrored(int x, int w, boolean right, int from, int y0, int to, int y1, int color) {
		if (right) {
			this.fill(x + from, y0, x + to, y1, color);
		} else {
			this.fill(x + w - to, y0, x + w - from, y1, color);
		}
	}

	/** A cloth bookmark tucked in at the top of the left page, a thread icon stitched on it. */
	@Override
	public void tab(LedgerBookScreen.Tab tab, int x, int y, boolean selected, boolean hovered) {
		int bottom = 2;
		int cloth = CLOTH[tab.ordinal() % CLOTH.length];
		this.fill(x, y, x + 26, bottom, hovered ? GOLD : 0xFF4E3023);
		this.fill(x + 1, y + 1, x + 25, bottom - 1, cloth);
		this.fill(x + 2, y + 2, x + 24, y + 3, selected ? THREAD : GOLD);
		int ix = x + 7;
		int iy = y + 6;
		switch (tab) {
			case GUIDE -> book(ix, iy, THREAD);
			case PROFESSIONS -> {
				for (int i = 0; i < 6; i++) {
					this.fill(ix + 5 - i, iy + i, ix + 7 + i, iy + 12 - i, THREAD);
				}

				this.fill(ix + 5, iy + 3, ix + 7, iy + 9, cloth);
			}
			case VILLAGE -> {
				this.fill(ix + 2, iy + 2, ix + 10, iy + 9, THREAD);
				this.fill(ix, iy + 8, ix + 12, iy + 10, THREAD);
				this.fill(ix + 5, iy, ix + 7, iy + 12, THREAD);
			}
			case BLUEPRINTS -> {
				this.fill(ix, iy + 1, ix + 12, iy + 11, THREAD);
				this.fill(ix + 2, iy + 3, ix + 10, iy + 9, cloth);
				this.fill(ix + 5, iy + 2, ix + 6, iy + 10, THREAD);
			}
		}
	}

	private void book(int x, int y, int color) {
		this.fill(x, y, x + 5, y + 9, color);
		this.fill(x + 7, y, x + 12, y + 9, color);
		this.fill(x + 4, y + 1, x + 8, y + 10, color);
		this.fill(x + 5, y, x + 7, y + 9, 0xFFD9AD65);
	}

	/** A print on photo paper with a soft backdrop; the sitter comes with {@link #portrait}. */
	@Override
	public void photoFrame(int x, int y) {
		int w = LedgerBookScreen.PHOTO_W;
		int h = LedgerBookScreen.PHOTO_H - 3;
		this.fill(x + 2, y + 2, x + w + 2, y + h + 2, 0xFFA8885B);
		this.fill(x, y, x + w, y + h, PHOTO_PAPER);
		for (int row = 0; row < 8; row++) {
			// Lighter towards the top, as a studio wall.
			int top = y + 3 + row * 9;
			this.fill(x + 3, top, x + w - 3, Math.min(y + h - 5, top + 9), 0xFF000000 | 0x8F7658 - row * 0x050403);
		}

		this.corners(x, y, w, h);
	}

	/** The villager sitting for the photo framed at x, y. */
	void portrait(Villager villager, int x, int y) {
		this.portraits.print(this, villager, x, y);
		this.corners(x, y, LedgerBookScreen.PHOTO_W, LedgerBookScreen.PHOTO_H - 3);
	}

	/** Leather corners holding the print to the page. */
	private void corners(int x, int y, int w, int h) {
		for (int i = 0; i < 10; i++) {
			this.fill(x - 1, y + i, x + 10 - i, y + i + 1, LEATHER);
			this.fill(x + w - 10 + i, y + h - 1 - i, x + w + 1, y + h - i, LEATHER);
		}
	}

	@Override
	public void tooltip(Font font, List<Component> lines) {
		this.recording.tooltip = lines;
	}

	/** The screen's inks as the book's: warm browns, a russet for headings, teal for what can be clicked. */
	private static int tone(int argb) {
		return switch (argb) {
			case LedgerBookScreen.INK -> INK;
			case LedgerBookScreen.INK_MUTED -> MUTED;
			case LedgerBookScreen.HEADING -> RUSSET;
			case LedgerBookScreen.LINK, LedgerBookScreen.GOOD -> TEAL;
			case LedgerBookScreen.MUST -> 0xFFA6712A;
			case LedgerBookScreen.BAD -> RED;
			case LedgerBookScreen.HOVER -> HOVER;
			// The rule under a heading.
			case 0x5025306A -> GOLD;
			default -> argb;
		};
	}

	// ---- Drawn by the hand ------------------------------------------------------------------------------------------------

	/** Whether the hand drew the pages lately. */
	boolean drawn() {
		return System.nanoTime() - this.drawnAt < FRESH;
	}

	/**
	 * Right after the hand's renderer drew the open book, with its pose: the last frame on its pages, the page going
	 * over if one is, and the eyes' view of each page for the mouse.
	 */
	void submit(PoseStack poseStack, SubmitNodeCollector collector, HumanoidArm arm, int light, long turnedAt, boolean back) {
		Minecraft minecraft = Minecraft.getInstance();
		Sheet sheet = this.shown;
		if (sheet.baked == null) {
			return;
		}

		this.drawnAt = System.nanoTime();
		this.halfView = (float) Math.tan(Math.toRadians(minecraft.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.hudFov) / 2.0);
		poseStack.pushPose();
		poseStack.mulPose(LedgerInHand.display(arm, HandMath.LEDGER_OPEN));
		poseStack.translate(-0.5F, -0.5F, -0.5F);
		poseStack.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
		SheetInk.Light lit = (x, z) -> light;
		NOTE_SHEET.submit(poseStack, collector, face(NOTE_LEFT, 0), NOTES, lit);
		NOTE_SHEET.submit(poseStack, collector, face(NOTE_RIGHT, 0), NOTES, lit);
		SILK.submit(poseStack, collector, face(RIBBON, 0), RIBBON_LAYER, lit);
		Matrix4f held = LedgerInHand.modelToEye();
		for (int side = 0; side < 2; side++) {
			Matrix4f page = side == 0 ? LEFT : RIGHT;
			held.mul(page, this.eyes[side]);
			SheetInk.Surface surface = face(page, -OVER);
			sheet.baked[side].submit(poseStack, collector, surface, ART, lit);
			sheet.letters[side].submit(poseStack, collector, surface, ART, lit);
			sheet.over[side].submit(poseStack, collector, surface, COUNTS, lit);
		}

		for (Item item : sheet.items) {
			float half = item.size() / 2.0F;
			poseStack.pushPose();
			poseStack.mulPose(item.side() == 0 ? LEFT : RIGHT);
			poseStack.translate(item.x() + half, item.y() + half, ITEMS * 0.012F * 12.0F);
			poseStack.scale(item.size(), -item.size(), item.size() * ITEM_DEPTH);
			// Lit as in an inventory, its face to the light from above, however the page is turned.
			poseStack.last().normal().set(FACING_LIGHT);
			PageItem.submit(poseStack, collector, item.stack(), light);
			poseStack.popPose();
		}

		double turned = (System.nanoTime() / 1_000_000L - turnedAt) / TURN;
		if (turned >= 0.0 && turned < 1.0) {
			LedgerInHand.leaf(poseStack, collector, back ? 1.0 - turned : turned, light);
		}

		poseStack.popPose();
	}

	private static SheetInk.Surface face(Matrix4f page, float top) {
		return (x, y, frame) -> frame.set(page).translate(x, y + top, 0.0F);
	}

	// ---- The mouse --------------------------------------------------------------------------------------------------------

	/** The point of the spread under the mouse, traced onto the pages as last drawn; -1, -1 off them. */
	int[] pointer(double mouseX, double mouseY) {
		var window = Minecraft.getInstance().getWindow();
		float h = Math.max(1, window.getGuiScaledHeight());
		float u = (float) ((2.0 * mouseX - window.getGuiScaledWidth()) / h) * this.halfView;
		float v = (float) (1.0 - 2.0 * mouseY / h) * this.halfView;
		for (int side = 0; side < 2; side++) {
			Matrix4f inverse = new Matrix4f(this.eyes[side]).invert();
			Vector3f origin = inverse.transformPosition(new Vector3f());
			Vector3f ray = inverse.transformDirection(new Vector3f(u, v, -1.0F));
			if (Math.abs(ray.z) < 1.0E-5F || origin.z * ray.z >= 0.0F) {
				continue;
			}

			Vector3f hit = origin.fma(-origin.z / ray.z, ray);
			if (hit.x >= 0.0F && hit.x < WIDTH && hit.y >= (side == 0 ? -OVER : 0) && hit.y < HEIGHT) {
				return new int[] {side == 0 ? (int) hit.x : WIDTH + (int) Math.floor(hit.x) - RIGHT_IN, (int) Math.floor(hit.y)};
			}
		}

		return new int[] {-1, -1};
	}

	/** Where a point of the spread is on the screen, as the pages were last drawn; for tests. */
	double[] onScreen(int x, int y) {
		int side = x < WIDTH ? 0 : 1;
		Vector3f p = this.eyes[side].transformPosition(new Vector3f(local(side, x), y, 0.0F));
		var window = Minecraft.getInstance().getWindow();
		double h = window.getGuiScaledHeight() * 0.5;
		double k = h / (-p.z * this.halfView);
		return new double[] {window.getGuiScaledWidth() * 0.5 + p.x * k, h - p.y * k};
	}

	// ---- The book's own paper ---------------------------------------------------------------------------------------------

	/** A page's parchment, darker towards the binding, with hairlines and gold corners; kept clear of the bookmarks. */
	private static SheetInk paper(int side, double shown) {
		SheetInk ink = new SheetInk(shown).paper(WIDTH, HEIGHT, OVER);
		for (int i = 0; i < 12; i++) {
			int x = side == 0 ? WIDTH - 1 - i : i;
			ink.fill(x, OVER, x + 1, HEIGHT + OVER, (12 - i) * 7 << 24 | 0x794019);
		}

		int edge = side == 0 ? 6 : 191;
		ink.fill(edge, 7 + OVER, edge + 1, 193 + OVER, RULE);
		for (int y : new int[] {7, 192}) {
			ink.fill(6, y + OVER, 192, y + 1 + OVER, RULE);
			ink.fill(edge - 2, y - 2 + OVER, edge + 3, y + 3 + OVER, GOLD);
			ink.fill(edge - 1, y - 1 + OVER, edge + 2, y + 2 + OVER, 0xFFFFF1D4);
		}

		ink.fill(18, 175 + OVER, 184, 176 + OVER, RULE);
		ink.fill(93, 182 + OVER, 109, 183 + OVER, GOLD);
		ink.fill(99, 180 + OVER, 103, 185 + OVER, RUSSET);
		return ink;
	}

	private static Matrix4f rotate(float x, float y, float z, float pitch, float yaw, float roll) {
		return new Matrix4f().translate(x, y, z)
			.rotateZYX((float) Math.toRadians(roll), (float) Math.toRadians(yaw), (float) Math.toRadians(pitch))
			.translate(-x, -y, -z);
	}

	private static Matrix4f pageAxes() {
		return new Matrix4f(0, 0, 8.75F / WIDTH, 0, -14.5F / HEIGHT, 0, 0, 0, 0, 1 / 12F, 0, 0, 0, 0, 0, 1);
	}

	private static SheetInk notes() {
		SheetInk ink = new SheetInk(1);
		ink.fill(0, 0, WIDTH, HEIGHT, 0xFFAA8054);
		ink.fill(1, 1, WIDTH - 1, HEIGHT - 1, 0xFFDEC698);
		ink.fill(5, 6, WIDTH - 5, 7, GOLD);
		for (int y = 12; y < 190; y += 9) {
			ink.fill(8, y, WIDTH - 9, y + 1, 0xFFCAB185);
			ink.fill(14, y - 3, 24 + y % 8, y - 2, 0xFFAE8D60);
		}

		return ink.flattened(WIDTH, HEIGHT, true);
	}

	private static SheetInk ribbon() {
		SheetInk ink = new SheetInk(1);
		ink.fill(0, 0, 20, 290, 0xFF712332);
		ink.fill(3, 0, 17, 290, 0xFFA53736);
		for (int y = 3; y < 287; y += 7) {
			ink.fill(2, y, 3, y + 4, GOLD);
			ink.fill(17, y, 18, y + 4, GOLD);
		}

		return ink.flattened(20, 290, true);
	}
}
