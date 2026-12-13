package com.vvvlg.fairtrade.client.union;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.HandAnimations;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.TabletSheets;
import com.vvvlg.fairtrade.core.HandMath;
import com.vvvlg.fairtrade.core.PageCurl;
import com.vvvlg.fairtrade.network.UnionGlancePayload;
import com.vvvlg.fairtrade.union.ChalkMath;
import com.vvvlg.fairtrade.union.ChalkSchedule;
import com.vvvlg.fairtrade.union.TabletChart;
import com.vvvlg.fairtrade.union.TabletWords;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * The union tablet alive in the player's own hand, 26.x only. Held, its sheet is drawn on the model itself: the week, the
 * mood, a rally ({@link UnionGlancePayload}). Read, the item comes up before the eyes and turns on its side, and the
 * pages of {@link UnionTabletScreen} are drawn on it; that screen is only there for the mouse, which is found on the sheet
 * by the way the item is held at that moment ({@link #finger}). The hand's renderer calls {@link #place} before it
 * draws the item and {@link #draw} after (a mixin for each version).
 *
 * <p>The numbers of the model (models/item/tablet/*.json) are copied here and in {@link SheetInk}: change one, change both.
 */
public final class TabletInHand {
	private static final float BOARD_LENGTH = 14.0F / 16.0F;
	private static final float BOARD_WIDTH = 10.0F / 16.0F;
	/** The board's middle, from the middle of the block, in blocks. */
	private static final Vector3f BOARD = new Vector3f(7.0F / 16.0F - 0.5F, 0.75F / 16.0F - 0.5F, 5.0F / 16.0F - 0.5F);
	/** On its side and facing the player, the clip at the left. */
	private static final Quaternionf ON_ITS_SIDE = new Quaternionf()
		.setFromNormalized(new Matrix3f(-1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F, 1.0F, 0.0F));
	/** How the model is held (its firstperson_righthand and firstperson_lefthand display, as the game applies them). */
	private static final Matrix4fc RIGHT = held(6.25F, 6.25F, 0.0F, 2.57F, 69.71F, 59.1F);
	private static final Matrix4fc LEFT = held(-0.25F, 3.25F, -1.25F, -178.29F, 69.65F, -100.0F);

	/** Of the view's height or width, the board fills this much; with the detail page, its sheet and this round it does. */
	private static final float FILLS = 0.96F;
	private static final float SHEET_MARGIN = 0.4F / 16.0F;
	/** It leans after the mouse by this much at the window's edge, and gets there in about this many milliseconds. */
	private static final float LEAN_X = (float) Math.toRadians(4.0);
	private static final float LEAN_Y = (float) Math.toRadians(3.0);
	private static final double LEAN_MS = 90.0;
	/** A page being read is lit at least this well, or it couldn't be read at night. */
	private static final int READING_LIGHT = 11;

	/** The sheet in the hand, in pixels of its own: 8 by 11 of the model's. The chart under the clip, the words under it. */
	private static final int GLANCE_W = 80;
	private static final int GLANCE_H = 110;
	private static final int GLANCE_TOP = 14;
	private static final int GLANCE_CHART = 32;
	private static final int GLANCE_LINE = 10;

	private static @Nullable UnionGlancePayload glance;
	/** What the marks below say. */
	private static @Nullable UnionGlancePayload laidOut;
	private static List<ChalkSketch.Mark> marks = List.of();
	private static ChalkSchedule schedule = new ChalkSchedule(List.of());
	/** When the tablet was taken up: its sheet is drawn from then on. */
	private static long since;
	private static boolean holding;
	/** The pages being read, or just put down. */
	private static @Nullable UnionTabletScreen pages;
	/** How the item was held when it was last drawn raised: from its model (in blocks, from its middle) to the view. */
	private static final Matrix4f RAISED = new Matrix4f();
	/** Half the height the hand's view sees a block away. */
	private static float halfView = (float) Math.tan(Math.toRadians(35.0));
	private static double leanX;
	private static double leanY;
	private static long leanedAt;

	private TabletInHand() {
	}

	private static Matrix4f held(float x, float y, float z, float turnX, float turnY, float turnZ) {
		return new Matrix4f().translate(x / 16.0F, y / 16.0F, z / 16.0F).rotate(new Quaternionf().rotationXYZ((float) Math.toRadians(turnX),
			(float) Math.toRadians(turnY), (float) Math.toRadians(turnZ)));
	}

	private static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	// ---- What is on it ---------------------------------------------------------------------------------------------------

	/** The server told what the sheet says. */
	public static void receive(UnionGlancePayload payload) {
		if (glance == null || glance.blank()) {
			since = now();
		}

		glance = payload;
	}

	public static void tick(Minecraft minecraft) {
		boolean holds = minecraft.player != null && (FairTradeContent.isUnionTablet(minecraft.player.getMainHandItem())
			|| FairTradeContent.isUnionTablet(minecraft.player.getOffhandItem()));
		if (holds && !holding) {
			since = now();
		}

		holding = holds;
		if (HandAnimations.tabletRaised() <= 0.0 && minecraft.gui.screen() != pages) {
			pages = null;
		}
	}

	public static void clear() {
		glance = null;
		pages = null;
		holding = false;
	}

	/** Reads these pages on the item in the hand. */
	public static UnionTabletScreen read(UnionTabletScreen screen) {
		pages = screen.inHand(TabletInHand::finger);
		return screen;
	}

	/** What the sheet in the hand says, for tests. */
	public static @Nullable UnionGlancePayload glance() {
		return glance;
	}

	// ---- How it is held --------------------------------------------------------------------------------------------------

	/** Whether the tablet being read is the one in this arm's hand: the main hand's, if there is one in each. */
	private static boolean reads(Minecraft minecraft, HumanoidArm arm) {
		if (minecraft.player == null || pages == null || HandAnimations.tabletRaised() <= 0.0) {
			return false;
		}

		return FairTradeContent.isUnionTablet(minecraft.player.getMainHandItem()) == (arm == minecraft.player.getMainArm());
	}

	/** Just before the hand's renderer draws this item: takes it up before the eyes, as far as it has got. Gives the light to draw it in. */
	public static int place(PoseStack poseStack, HumanoidArm arm, ItemStack stack, int light) {
		Minecraft minecraft = Minecraft.getInstance();
		UnionTabletScreen read = pages;
		if (read == null || !FairTradeContent.isUnionTablet(stack) || !reads(minecraft, arm)) {
			return light;
		}

		float share = (float) HandMath.smooth(HandAnimations.tabletRaised());
		Matrix4fc display = arm == HumanoidArm.RIGHT ? RIGHT : LEFT;
		Matrix4f camera = new Matrix4f().rotation(minecraft.gameRenderer.mainCamera().rotation());
		// Where the hand holds it: the middle of the board and how it is turned, as the eyes see it.
		Matrix4f inHand = new Matrix4f(camera).invert().mul(poseStack.last().pose()).mul(display);
		Vector3f at = inHand.transformPosition(new Vector3f(BOARD));
		Quaternionf turned = inHand.getNormalizedRotation(new Quaternionf());

		halfView = (float) Math.tan(Math.toRadians(minecraft.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.hudFov) / 2.0);
		float aspect = minecraft.getWindow().getWidth() / (float) Math.max(1, minecraft.getWindow().getHeight());
		float board = Math.max(BOARD_WIDTH, BOARD_LENGTH / aspect) / FILLS;
		float sheet = Math.max(SheetInk.WIDTH / 16.0F + SHEET_MARGIN, (SheetInk.LENGTH / 16.0F + SHEET_MARGIN) / aspect);
		float away = (board + (sheet - board) * (float) read.near()) / (2.0F * halfView);
		lean(minecraft);
		Quaternionf facing = new Quaternionf().rotationYXZ((float) leanX * LEAN_X, (float) leanY * LEAN_Y, 0.0F).mul(ON_ITS_SIDE);
		RAISED.translation(at.lerp(new Vector3f(0.0F, 0.0F, -away), share)).rotate(turned.slerp(facing, share)).translate(-BOARD.x, -BOARD.y, -BOARD.z);
		poseStack.mulPose(new Matrix4f(poseStack.last().pose()).invert().mul(camera).mul(RAISED).mul(new Matrix4f(display).invert()));
		return LightCoordsUtil.withBlock(light, Math.max(LightCoordsUtil.block(light), Math.round(READING_LIGHT * share)));
	}

	/** Turned a little towards the mouse, softly. */
	private static void lean(Minecraft minecraft) {
		long now = now();
		double part = 1.0 - Math.exp(-Math.clamp(now - leanedAt, 0L, 1000L) / LEAN_MS);
		leanedAt = now;
		double x = 0.0;
		double y = 0.0;
		if (minecraft.gui.screen() == pages) {
			x = minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()) / minecraft.getWindow().getGuiScaledWidth() * 2.0 - 1.0;
			y = minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()) / minecraft.getWindow().getGuiScaledHeight() * 2.0 - 1.0;
		}

		leanX += (Math.clamp(x, -1.0, 1.0) - leanX) * part;
		leanY += (Math.clamp(y, -1.0, 1.0) - leanY) * part;
	}

	/** Where on the sheet the mouse is, 0 to 1 across and down the page: from the eye through the mouse onto the sheet. */
	private static double[] finger(double mouseX, double mouseY) {
		Minecraft minecraft = Minecraft.getInstance();
		double width = minecraft.getWindow().getGuiScaledWidth();
		double height = Math.max(1, minecraft.getWindow().getGuiScaledHeight());
		Matrix4f toModel = new Matrix4f(RAISED).invert();
		Vector3f eye = toModel.transformPosition(new Vector3f());
		Vector3f way = toModel.transformDirection(new Vector3f((float) ((mouseX * 2.0 - width) / height * halfView),
			(float) ((1.0 - mouseY * 2.0 / height) * halfView), -1.0F));
		if (Math.abs(way.y) < 1.0E-5F) {
			return new double[] {-1.0, -1.0};
		}

		float far = (SheetInk.TOP / 16.0F - 0.5F - eye.y) / way.y;
		float x = (eye.x + way.x * far + 0.5F) * 16.0F;
		float z = (eye.z + way.z * far + 0.5F) * 16.0F;
		return new double[] {(SheetInk.CLIP_END - x) / SheetInk.LENGTH, (SheetInk.SIDE + SheetInk.WIDTH - z) / SheetInk.WIDTH};
	}

	/** Where on the screen a place on the sheet is, for tests: the other way round from {@link #finger}. */
	public static double[] onScreen(double across, double down) {
		Minecraft minecraft = Minecraft.getInstance();
		Vector3f at = RAISED.transformPosition(new Vector3f((float) (SheetInk.CLIP_END - across * SheetInk.LENGTH) / 16.0F - 0.5F, SheetInk.TOP / 16.0F - 0.5F,
			(float) (SheetInk.SIDE + SheetInk.WIDTH - down * SheetInk.WIDTH) / 16.0F - 0.5F));
		double half = minecraft.getWindow().getGuiScaledHeight() / 2.0;
		return new double[] {minecraft.getWindow().getGuiScaledWidth() / 2.0 + at.x / -at.z / halfView * half, half - at.y / -at.z / halfView * half};
	}

	// ---- Drawing ---------------------------------------------------------------------------------------------------------

	/** Right after the hand's renderer drew this item, with its pose: draws on its sheet. */
	public static void draw(PoseStack poseStack, SubmitNodeCollector collector, HumanoidArm arm, ItemStack stack, int light) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!FairTradeContent.isUnionTablet(stack) || !ConfigManager.get().client.handAnimations) {
			return;
		}

		UnionTabletScreen read = reads(minecraft, arm) ? pages : null;
		if (read == null && (glance == null || stack.has(DataComponents.CONTAINER) && !TabletSheets.top(stack).isEmpty())) {
			return;
		}

		double raised = read != null ? HandAnimations.tabletRaised() : 0.0;
		poseStack.pushPose();
		poseStack.mulPose(arm == HumanoidArm.RIGHT ? RIGHT : LEFT);
		poseStack.translate(-0.5F, -0.5F, -0.5F);
		poseStack.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
		// The short sheet goes as the tablet turns on its side, the page comes when it is nearly up.
		if (read == null || raised < 0.5) {
			drawGlance(minecraft.font, poseStack, collector, 1.0 - HandMath.smooth(raised / 0.4), light);
		} else {
			drawPages(minecraft, read, poseStack, collector, HandMath.smooth((raised - 0.6) / 0.4), light);
		}

		poseStack.popPose();
	}

	private static void drawPages(Minecraft minecraft, UnionTabletScreen read, PoseStack poseStack, SubmitNodeCollector collector, double shown, int light) {
		int width = read.sheet()[0];
		int height = read.sheet()[1];
		float across = SheetInk.LENGTH / width;
		float down = SheetInk.WIDTH / height;
		SheetInk.Surface flat = new SheetInk.OnItsSide(across, down);
		SheetInk.blank(width, height).submit(poseStack, collector, flat, 1, light);
		SheetInk page = new SheetInk(shown);
		read.drawPage(page);
		page.submit(poseStack, collector, flat, 2, light);
		if (minecraft.gui.screen() == read) {
			double[] at = finger(minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()), minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()));
			SheetInk over = new SheetInk(shown);
			read.drawOver(over, at[0] * width, at[1] * height);
			over.submit(poseStack, collector, flat, 4, light);
		}

		double turning = read.turning();
		if (turning >= 0.0) {
			PageCurl curl = new PageCurl(turning, SheetInk.LENGTH);
			SheetInk.turned(poseStack, collector, curl, 6, light);
			SheetInk before = new SheetInk(1.0);
			read.drawTurned(before);
			before.submit(poseStack, collector, new SheetInk.Curled(across, down, curl), 8, light);
		}
	}

	// ---- At a glance -----------------------------------------------------------------------------------------------------

	private static void drawGlance(Font font, PoseStack poseStack, SubmitNodeCollector collector, double shown, int light) {
		SheetInk.Surface sheet = new SheetInk.Upright(SheetInk.WIDTH / GLANCE_W);
		SheetInk.blank(GLANCE_W, GLANCE_H).submit(poseStack, collector, sheet, 1, light);
		if (glance != laidOut) {
			ChalkSketch sketch = new ChalkSketch(9L);
			if (glance != null && !glance.blank()) {
				layOut(sketch, font, glance);
			}

			marks = sketch.marks();
			schedule = new ChalkSchedule(sketch.weights());
			laidOut = glance;
		}

		SheetInk ink = new SheetInk(shown);
		Chalk pencil = Chalk.pencil(ink, font);
		double drawMs = now() - since;
		for (int i = 0; i < marks.size(); i++) {
			double progress = schedule.progress(i, drawMs);
			if (progress <= 0.0) {
				break;
			}

			marks.get(i).draw().draw(pencil, progress);
		}

		ink.submit(poseStack, collector, sheet, 2, light);
	}

	/** The week as a line and the two levels in red, then in a few words: who the player is there, the mood, a rally. */
	private static void layOut(ChalkSketch sketch, Font font, UnionGlancePayload glance) {
		int left = 8;
		int right = GLANCE_W - 8;
		TabletChart chart = TabletChart.of(glance.history(), glance.murmur(), glance.rally(), left, GLANCE_TOP, right - left, GLANCE_CHART);
		int bottom = chart.bottom();
		sketch.stroke(left, bottom, left, GLANCE_TOP - 2, PaperBoard.PENCIL);
		sketch.stroke(left, bottom, right + 2, bottom, PaperBoard.PENCIL);
		if (glance.murmur() < glance.rally()) {
			sketch.dashed(left + 1, chart.y(glance.murmur()), right + 1, chart.y(glance.murmur()), PaperBoard.RED);
		}

		sketch.dashed(left + 1, chart.y(glance.rally()), right + 1, chart.y(glance.rally()), PaperBoard.RED);
		List<int[]> points = chart.points(glance.history());
		for (int i = 1; i < points.size(); i++) {
			sketch.stroke(points.get(i - 1)[0], points.get(i - 1)[1], points.get(i)[0], points.get(i)[1], PaperBoard.PENCIL);
		}

		if (!points.isEmpty()) {
			sketch.picture(ChalkPictures.DOT, points.getLast()[0] - 1, points.getLast()[1] - 1, PaperBoard.PENCIL);
		}

		List<Line> lines = new ArrayList<>();
		if (!glance.step().isEmpty()) {
			lines.add(new Line("fairtrade.trust.step." + glance.step(), PaperBoard.PENCIL));
		}

		boolean calm = glance.mood().equals(TabletWords.Mood.CALM.key());
		lines.add(new Line("fairtrade.tablet.glance." + glance.mood(), calm ? PaperBoard.GREEN : PaperBoard.RED));
		if (!glance.when().equals(TabletWords.When.NOT_PLANNED.key())) {
			lines.add(new Line("fairtrade.tablet.word." + glance.when(), PaperBoard.RED));
		}

		int y = bottom + 7;
		for (Line line : lines) {
			for (String part : ChalkMath.wrap(Component.translatable(line.key()).getString(), GLANCE_W - 8, text -> font.width(Component.literal(text)))) {
				if (y + GLANCE_LINE > GLANCE_H) {
					return;
				}

				sketch.text(part, (GLANCE_W - font.width(Component.literal(part))) / 2, y, line.rgb());
				y += GLANCE_LINE;
			}

			y += 2;
		}
	}

	private record Line(String key, int rgb) {
	}
}
