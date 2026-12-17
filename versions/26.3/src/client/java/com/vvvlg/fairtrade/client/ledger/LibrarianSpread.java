package com.vvvlg.fairtrade.client.ledger;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen.Page;
import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen.Placed;
import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen.Tab;
import com.vvvlg.fairtrade.client.union.SheetInk;
import com.vvvlg.fairtrade.core.HandMath;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** First profession spread on the two faces of the open ledger. Prototype for 26.3. */
public final class LibrarianSpread implements LedgerBookScreen.Paper {
	private static final int WIDTH = LedgerBookScreen.SPREAD_W / 2;
	private static final int HEIGHT = LedgerBookScreen.SPREAD_H;
	private static final int INK = 0xFF422D20;
	private static final int RUSSET = 0xFF913C28;
	private static final int TEAL = 0xFF245F56;
	private static final int GOLD = 0xFFB88A49;
	private static final int RULE = 0xFFDABF8F;
	private static final int MUTED = 0xFF755637;
	private static final Matrix4f LEFT = LedgerInHand.pageFrame(false);
	private static final Matrix4f RIGHT = LedgerInHand.pageFrame(true);
	// Loose sheets and the bookmark in open.json, in model coordinates.
	private static final Matrix4f NOTE_LEFT = rotate(1.5F, 2.25F, 0, 17.79112F, 6.63886F, 2.36501F)
		.translate(16, 3.25F, -2.25F).mul(pageAxes());
	private static final Matrix4f NOTE_RIGHT = rotate(2.75F, 0.5F, 10.25F, -15, -2.5F, 0)
		.translate(17.25F, 1.5F, 8).mul(pageAxes());
	private static final Matrix4f RIBBON = rotate(1, 1, 7, 1.3378F, -14.94159F, -90.17544F)
		.translate(0.75F, 15.5F, 7).rotateY((float) -Math.PI / 2).scale(0.05F, -0.05F, 0.05F);
	private static final SheetInk NOTES = notes();
	private static final SheetInk SILK = ribbon();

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

	private final LedgerBookScreen screen;
	private final Font font;
	private final SheetInk[] art = new SheetInk[2];
	private final SheetInk[] text = new SheetInk[2];
	private final SheetInk tabs;
	private long turnedAt = System.nanoTime();
	private boolean backwards;
	private final Matrix4f[] eyes = {new Matrix4f(), new Matrix4f()};
	private float halfView;
	private int deskY;
	private ItemStack desk = ItemStack.EMPTY;

	private LibrarianSpread(LedgerBookScreen screen, List<Page> pages) {
		this.screen = screen;
		this.font = screen.font();
		this.tabs = bookmarks();
		for (int side = 0; side < 2; side++) {
			SheetInk ink = paper(side);
			for (Placed line : pages.get(side).elements()) {
				print(ink, line, side);
			}
			int x = side == 0 ? 44 : 155;
			ink.letter(font, Component.literal(Integer.toString(side + 1)), x, 180, MUTED);
			if (side == 1 && pages.size() > 2) {
				arrow(ink, TEAL);
			}
			art[side] = ink.flattened(WIDTH, HEIGHT, true);
			text[side] = ink.letters();
		}
	}

	/** Any unsupported layout (e.g. a different data pack) keeps the complete normal screen. */
	private static boolean supported(List<Page> pages) {
		if (pages.size() < 2) {
			return false;
		}
		for (Page page : pages.subList(0, 2)) {
			for (Placed placed : page.elements()) {
				switch (placed.element()) {
					case LedgerPages.Link link when link.icon() == null -> {}
					case LedgerPages.PhotoBlock _, LedgerPages.Heading _, LedgerPages.SubHeading _,
						LedgerPages.Line _, LedgerPages.Bullet _ -> {}
					default -> { return false; }
				}
			}
		}
		return true;
	}

	public static void draw(PoseStack pose, SubmitNodeCollector nodes, HumanoidArm arm, ItemStack stack, int light) {
		Minecraft mc = Minecraft.getInstance();
		if (!(mc.gui.screen() instanceof LedgerBookScreen book) || !LedgerInHand.moves(arm, stack) || LedgerInHand.raised() < 1) {
			return;
		}
		List<Page> pages = book.librarianPages();
		if (pages == null) {
			return;
		}
		if (book.paper == null && supported(pages)) {
			book.paper = new LibrarianSpread(book, pages);
		}
		if (book.paper instanceof LibrarianSpread spread) {
			pose.pushPose();
			pose.mulPose(LedgerInHand.display(arm, HandMath.LEDGER_OPEN));
			pose.translate(-0.5F, -0.5F, -0.5F);
			pose.scale(1.0F / 16, 1.0F / 16, 1.0F / 16);
			spread.submit(mc, pose, nodes, (x, z) -> light);
			pose.popPose();
		}
	}

	private static SheetInk.Surface face(Matrix4f page, float top) {
		return (x, y, frame) -> frame.set(page).translate(x, y + top, 0);
	}

	private void submit(Minecraft mc, PoseStack pose, SubmitNodeCollector nodes, SheetInk.Light light) {
		halfView = (float) Math.tan(Math.toRadians(mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.hudFov) / 2);
		Matrix4f held = LedgerInHand.modelToEye();
		NOTES.submit(pose, nodes, face(NOTE_LEFT, 0), 1, light);
		NOTES.submit(pose, nodes, face(NOTE_RIGHT, 0), 1, light);
		SILK.submit(pose, nodes, face(RIBBON, 0), 4, light);
		for (int side = 0; side < 2; side++) {
			Matrix4f page = side == 0 ? LEFT : RIGHT;
			held.mul(page, eyes[side]);
			SheetInk.Surface surface = face(page, 0);
			art[side].submit(pose, nodes, surface, 2, light);
			text[side].submit(pose, nodes, surface, 3, light);
		}
		tabs.submit(pose, nodes, face(LEFT, -22), 3, light);
		double turn = (System.nanoTime() - turnedAt) / 360_000_000.0;
		if (turn < 1) {
			LedgerInHand.leaf(pose, nodes, backwards ? 1 - turn : turn, light.at(0, 0));
		}
		var window = mc.getWindow();
		int[] hit = pointer(mc.mouseHandler.getScaledXPos(window), mc.mouseHandler.getScaledYPos(window));
		SheetInk over = new SheetInk(1);
		if (screen.over(hit[0], hit[1], 364, 178, 18, 11)) {
			arrow(over, RUSSET);
			over.submit(pose, nodes, face(RIGHT, 0), 5, light);
		} else if (screen.over(hit[0], hit[1], 20, 17, 164, 12)) {
			over.fill(20, 28, 20 + font.width(Component.translatable("fairtrade.ledger.back")), 29, TEAL);
			over.submit(pose, nodes, face(LEFT, 0), 5, light);
		}
	}

	@Override
	public void turnBack() {
		backwards = true;
		turnedAt = System.nanoTime();
	}

	@Override
	public int[] pointer(double mouseX, double mouseY) {
		var window = Minecraft.getInstance().getWindow();
		float h = Math.max(1, window.getGuiScaledHeight());
		float u = (float) ((2 * mouseX - window.getGuiScaledWidth()) / h) * halfView;
		float v = (float) (1 - 2 * mouseY / h) * halfView;
		for (int side = 0; side < 2; side++) {
			Matrix4f inverse = new Matrix4f(eyes[side]).invert();
			Vector3f origin = inverse.transformPosition(new Vector3f());
			Vector3f ray = inverse.transformDirection(new Vector3f(u, v, -1));
			if (Math.abs(ray.z) < 1e-5F || origin.z * ray.z >= 0) {
				continue;
			}
			Vector3f hit = origin.fma(-origin.z / ray.z, ray);
			if (hit.x >= 0 && hit.x < WIDTH && hit.y >= (side == 0 ? -22 : 0) && hit.y < HEIGHT) {
				return new int[] {side * WIDTH + (int) hit.x, (int) Math.floor(hit.y)};
			}
		}
		return new int[] {-1, -1};
	}

	@Override
	public double[] onScreen(int x, int y) {
		Vector3f p = eyes[x / WIDTH].transformPosition(new Vector3f(x % WIDTH, y, 0));
		var window = Minecraft.getInstance().getWindow();
		double h = window.getGuiScaledHeight() * 0.5;
		double k = h / (-p.z * halfView);
		return new double[] {window.getGuiScaledWidth() * 0.5 + p.x * k, h - p.y * k};
	}

	@Override
	public List<Component> tooltip(int x, int y) {
		for (Tab tab : Tab.values()) {
			if (screen.overTab(tab, x, y)) {
				return List.of(Component.translatable("fairtrade.ledger.tab." + tab.key));
			}
		}
		return screen.over(x, y, 90, deskY, 18, 18) ? screen.itemTooltip(desk) : List.of();
	}

	private static SheetInk paper(int side) {
		SheetInk ink = SheetInk.blank(WIDTH, HEIGHT);
		// Darken the fold towards the binding, keeping all type inside the hairlines.
		for (int i = 0; i < 12; i++) {
			int x = side == 0 ? WIDTH - 1 - i : i;
			ink.fill(x, 0, x + 1, HEIGHT, (12 - i) * 7 << 24 | 0x794019);
		}
		int edge = side == 0 ? 6 : 191;
		ink.fill(edge, 7, edge + 1, 193, RULE);
		for (int y : new int[] {7, 192}) {
			ink.fill(6, y, 192, y + 1, RULE);
			ink.fill(edge - 2, y - 2, edge + 3, y + 3, GOLD);
			ink.fill(edge - 1, y - 1, edge + 2, y + 2, 0xFFFFF1D4);
		}
		ink.fill(18, 175, 184, 176, RULE);
		ink.fill(93, 182, 109, 183, GOLD);
		ink.fill(99, 180, 103, 185, RUSSET);
		return ink;
	}

	private static void arrow(SheetInk ink, int color) {
		ink.fill(166, 182, 178, 185, color);
		for (int i = 0; i < 6; i++) {
			ink.fill(175 + i, 178 + i, 178 + i, 189 - i, color);
		}
	}

	private void print(SheetInk ink, Placed placed, int side) {
		int y = LedgerBookScreen.TEXT_TOP + placed.y();
		int x = side == 0 ? LedgerBookScreen.LEFT_TEXT_X : 25;
		switch (placed.element()) {
			case LedgerPages.Link link -> ink.letter(font, link.text(), x, y + 2, TEAL);
			case LedgerPages.PhotoBlock photo -> photo(ink, photo, y);
			case LedgerPages.Heading heading -> {
				ink.letter(font, heading.text(), x, y + 1, RUSSET);
				ink.fill(x, y + 11, 184, y + 12, GOLD);
			}
			case LedgerPages.SubHeading heading -> ink.letter(font, heading.text(), x, y + 1, RUSSET);
			case LedgerPages.Line line -> ink.letter(font, LedgerInHand.sequence(line.text()), x, y, color(line.color()));
			case LedgerPages.Bullet bullet -> {
				if (bullet.prefix() != null) {
					ink.letter(font, bullet.prefix(), x, y, color(bullet.prefixColor()));
				}
				ink.letter(font, LedgerInHand.sequence(bullet.text()), x + bullet.indent(), y, color(bullet.color()));
			}
			default -> throw new IllegalStateException("Unsupported ledger element");
		}
	}

	private static int color(int original) {
		return switch (original) {
			case LedgerBookScreen.INK -> INK;
			case LedgerBookScreen.INK_MUTED -> MUTED;
			case LedgerBookScreen.GOOD -> TEAL;
			case LedgerBookScreen.MUST -> RUSSET;
			default -> original;
		};
	}

	private void photo(SheetInk ink, LedgerPages.PhotoBlock photo, int y) {
		LibrarianPhoto.print(ink, 18, y + 2);
		int lineY = y + 9;
		for (FormattedCharSequence line : font.split(photo.title(), 94)) {
			ink.letter(font, LedgerInHand.sequence(line), 90, lineY, RUSSET);
			lineY += 10;
		}
		ink.fill(90, lineY + 2, 181, lineY + 3, GOLD);
		ink.letter(font, Component.translatable("fairtrade.ledger.workstation"), 90, lineY + 9, MUTED);
		desk = photo.workstation();
		deskY = lineY + 20;
		ink.fill(90, deskY, 108, deskY + 18, RULE);
		ink.fill(91, deskY + 1, 107, deskY + 17, 0xFFF9EACA);
		book(ink, 93, deskY + 4, RUSSET);
		int nameY = deskY + 4;
		for (FormattedCharSequence line : font.split(desk.getHoverName(), 72).stream().limit(2).toList()) {
			ink.letter(font, LedgerInHand.sequence(line), 112, nameY, INK);
			nameY += 9;
		}
		// The library's seal, pressed into the paper just below the workstation.
		for (int r = 13; r >= 10; r--) {
			for (int row = -r; row <= r; row++) {
				int span = (int) Math.sqrt(r * r - row * row);
				int shade = r == 11 || r == 13 ? RUSSET : 0xFFF9E6C7;
				ink.fill(152 - span, y + 65 + row, 153 + span, y + 66 + row, shade);
			}
		}
		book(ink, 146, y + 60, RUSSET);
	}

	private static void book(SheetInk ink, int x, int y, int color) {
		ink.fill(x, y, x + 5, y + 9, color);
		ink.fill(x + 7, y, x + 12, y + 9, color);
		ink.fill(x + 4, y + 1, x + 8, y + 10, color);
		ink.fill(x + 5, y, x + 7, y + 9, 0xFFD9AD65);
	}

	private static SheetInk bookmarks() {
		SheetInk ink = new SheetInk(1);
		int[] cloth = {0xFF76513A, TEAL, 0xFFA14430, 0xFF415476};
		int thread = 0xFFFFE6AC;
		for (Tab tab : Tab.values()) {
			int x = LedgerBookScreen.TAB_LEFT + tab.ordinal() * LedgerBookScreen.TAB_STEP;
			int y = tab == Tab.PROFESSIONS ? 0 : 3;
			ink.fill(x, y, x + 26, 24, 0xFF4E3023);
			ink.fill(x + 1, y + 1, x + 25, 23, cloth[tab.ordinal()]);
			ink.fill(x + 2, y + 2, x + 24, y + 3, GOLD);
			x += 7;
			y += 6;
			switch (tab) {
				case GUIDE -> book(ink, x, y, thread);
				case PROFESSIONS -> {
					for (int i = 0; i < 6; i++) {
						ink.fill(x + 5 - i, y + i, x + 7 + i, y + 12 - i, thread);
					}
					ink.fill(x + 5, y + 3, x + 7, y + 9, TEAL);
				}
				case VILLAGE -> {
					ink.fill(x + 2, y + 2, x + 10, y + 9, thread);
					ink.fill(x, y + 8, x + 12, y + 10, thread);
					ink.fill(x + 5, y, x + 7, y + 12, thread);
				}
				case BLUEPRINTS -> {
					ink.fill(x, y + 1, x + 12, y + 11, thread);
					ink.fill(x + 2, y + 3, x + 10, y + 9, cloth[tab.ordinal()]);
					ink.fill(x + 5, y + 2, x + 6, y + 10, thread);
				}
			}
		}
		return ink.flattened(WIDTH, 25, true);
	}
}
