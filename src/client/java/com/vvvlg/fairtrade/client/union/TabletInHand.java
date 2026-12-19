package com.vvvlg.fairtrade.client.union;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.HandAnimations;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.TabletModule;
import com.vvvlg.fairtrade.content.TabletModules;
import com.vvvlg.fairtrade.content.TabletSheets;
import com.vvvlg.fairtrade.core.HandMath;
import com.vvvlg.fairtrade.core.PageCurl;
import com.vvvlg.fairtrade.network.TabletMapPayload;
import com.vvvlg.fairtrade.network.UnionGlancePayload;
import com.vvvlg.fairtrade.network.UnionTabletPayload;
import com.vvvlg.fairtrade.union.ChalkMath;
import com.vvvlg.fairtrade.union.ChalkSchedule;
import com.vvvlg.fairtrade.union.TabletChart;
import com.vvvlg.fairtrade.union.TabletWords;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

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
	private static final float BOARD_LENGTH = 14.25F / 16.0F;
	private static final float BOARD_WIDTH = 10.5F / 16.0F;
	/** The board's middle, from the middle of the block, in blocks. */
	private static final Vector3f BOARD = new Vector3f(7.625F / 16.0F - 0.5F, 0.75F / 16.0F - 0.5F, 4.875F / 16.0F - 0.5F);
	/** On its side and facing the player, the clip at the left. */
	private static final Quaternionf ON_ITS_SIDE = new Quaternionf()
		.setFromNormalized(new Matrix3f(-1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F, 1.0F, 0.0F));
	/** How the model is held (its firstperson_righthand and firstperson_lefthand display, as the game applies them). */
	private static final Matrix4fc RIGHT = held(6.25F, 6.25F, 0.0F, 2.57F, 69.71F, 59.1F);
	private static final Matrix4fc LEFT = held(-0.25F, 3.25F, -1.25F, -178.29F, 69.65F, -100.0F);

	/** Of the view's height or width, the board fills this much; with the detail page, its sheet and this round it does. */
	private static final float FILLS = 0.87F;
	private static final float HELD_SCALE = 0.86F;
	private static final float SHEET_MARGIN = 0.4F / 16.0F;
	/** It leans after the mouse by this much at the window's edge, and gets there in about this many milliseconds. */
	private static final float LEAN_X = (float) Math.toRadians(4.0);
	private static final float LEAN_Y = (float) Math.toRadians(3.0);
	private static final double LEAN_MS = 90.0;
	/** Where the lamps are on the board, and how much of their light is lost over a pixel of the model. */
	private static final float LAMP_FADES = 0.35F;
	private static final int BOARD_LESS = 3;
	private static final float NEEDLE = 0.47F;
	private static long rangAt;
	/** A paper in the hand is written smaller than the union's sheet: this many pixels, and a map this much of its width. */
	private static final int PAPER_W = 112;
	private static final int PAPER_H = 154;
	private static final int PAPER_TOP = 19;
	private static final int PAPER_EDGE = 6;
	private static final float MAP_SHARE = 0.92F;
	/** With the setting that it needs no light: a page being read is lit at least this well. */
	private static final int READING_LIGHT = 11;

	/** The sheet in the hand, in pixels of its own: 8 by 11 of the model's. The chart under the clip, the words under it. */
	private static final int GLANCE_W = 80;
	private static final int GLANCE_H = 110;
	private static final int GLANCE_TOP = 14;
	private static final int GLANCE_CHART = 24;
	/** Where the village's name starts, just under the clips. */
	private static final int NAME_TOP = 11;
	private static final int GLANCE_LINE = 10;
	/** Put down on its map: the map's box on the sheet (its sides' edge; its top under the clip), a shop's sign, a block's pixels. */
	private static final int HELD_MAP_EDGE = 3;
	private static final int HELD_MAP_SIGN = 9;
	private static final double HELD_MAP_BLOCK = 1.5;

	/** The papers on the tablet last drawn, and the top one laid out. */
	private static @Nullable Object paperOf;
	private static ItemStack paper = ItemStack.EMPTY;
	private static List<ChalkSketch.Mark> paperMarks = List.of();
	private static final MapRenderState MAP = new MapRenderState();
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
	/** The tablet was put down on its map: the village it shows, held, while the player is near (null: the glance). */
	private static @Nullable UnionTabletPayload onMap;
	/** The held map as laid out: for which village and map, with the player at which of its pixels. */
	private static @Nullable UnionTabletPayload heldData;
	private static @Nullable TabletMapPayload heldMap;
	private static long heldAt = Long.MIN_VALUE;
	private static List<ChalkSketch.Mark> heldMarks = List.of();
	/** How the item was held when it was last drawn raised: from its model (in blocks, from its middle) to the view. */
	private static final Matrix4f RAISED = new Matrix4f();
	/** On the modules screen the board is held this much farther than for its short pages. */
	private static final float MODULES_AWAY = 1.45F;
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

	public static void ring() {
		rangAt = now();
		TabletBell.ring(rangAt);
	}

	/** How the bell's clapper shakes after it rang, also sampled by the in-game test. */
	public static float swing() {
		double seconds = (now() - rangAt) / 1000.0;
		return rangAt == 0 || seconds >= 1.2 || seconds < 0 ? 0 : (float) (0.48 * Math.sin(seconds * 22) * Math.exp(-3.2 * seconds));
	}

	private static int visibleLight(ItemStack stack) {
		Player player = Minecraft.getInstance().player;
		if (player != null && TabletModules.has(stack, TabletModule.LAMP) && !TabletModules.dark(player)) {
			return 0;
		}
		return TabletModules.light(stack);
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
		rangAt = 0;
		glance = null;
		pages = null;
		onMap = null;
		heldData = null;
		heldMarks = List.of();
		paperOf = null;
		paper = ItemStack.EMPTY;
		paperMarks = List.of();
		holding = false;
	}

	/** For tests: whether the tablet was put down on its map, and shows it held. */
	public static boolean putDownOnMap() {
		return onMap != null;
	}

	/** The tablet's screen was closed: on its map (that village's places), or on another page (null). */
	static void putDown(@Nullable UnionTabletPayload map) {
		onMap = map;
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
		if (minecraft.player == null || pages == null && !(minecraft.gui.screen() instanceof TabletModulesScreen) || HandAnimations.tabletRaised() <= 0.0) {
			return false;
		}

		return FairTradeContent.isUnionTablet(minecraft.player.getMainHandItem()) == (arm == minecraft.player.getMainArm());
	}

	/** Just before the hand's renderer draws this item: takes it up before the eyes, as far as it has got. Gives the light to draw it in. */
	public static int place(PoseStack poseStack, HumanoidArm arm, ItemStack stack, int light) {
		Minecraft minecraft = Minecraft.getInstance();
		UnionTabletScreen read = pages;
		if (!FairTradeContent.isUnionTablet(stack)) {
			return light;
		}

		// The board is lit by its own lamp, a little less than the sheet by it.
		int lit = LightCoordsUtil.withBlock(light, Math.max(LightCoordsUtil.block(light), visibleLight(stack) - BOARD_LESS));
		Matrix4fc display = arm == HumanoidArm.RIGHT ? RIGHT : LEFT;
		// Keep the bottom rim and the supporting hand inside the view when walking.
		poseStack.mulPose(new Matrix4f(display).translate(BOARD).translate(0.06F, -0.02F, arm == HumanoidArm.RIGHT ? -0.08F : 0.08F)
			.scale(HELD_SCALE).translate(-BOARD.x, -BOARD.y, -BOARD.z).mul(new Matrix4f(display).invert()));
		if (!reads(minecraft, arm)) {
			return lit;
		}

		float share = (float) HandMath.smooth(HandAnimations.tabletRaised());
		Matrix4f camera = new Matrix4f().rotation(minecraft.gameRenderer.mainCamera().rotation());
		// Where the hand holds it: the middle of the board and how it is turned, as the eyes see it.
		Matrix4f inHand = new Matrix4f(camera).invert().mul(poseStack.last().pose()).mul(display);
		Vector3f at = inHand.transformPosition(new Vector3f(BOARD));
		Quaternionf turned = inHand.getNormalizedRotation(new Quaternionf());

		halfView = (float) Math.tan(Math.toRadians(minecraft.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.hudFov) / 2.0);
		float aspect = minecraft.getWindow().getWidth() / (float) Math.max(1, minecraft.getWindow().getHeight());
		float board = Math.max(BOARD_WIDTH, BOARD_LENGTH / aspect) / FILLS;
		float sheet = Math.max(SheetInk.WIDTH / 16.0F + SHEET_MARGIN, (SheetInk.LENGTH / 16.0F + SHEET_MARGIN) / aspect);
		// For the modules screen it is held a little farther, leaving room for the sockets each side.
		float away = read == null ? board * MODULES_AWAY / (2.0F * halfView) : (board + (sheet - board) * (float) read.near()) / (2.0F * halfView);
		lean(minecraft);
		Quaternionf facing = new Quaternionf().rotationYXZ((float) leanX * LEAN_X, (float) leanY * LEAN_Y, 0.0F).mul(ON_ITS_SIDE);
		RAISED.translation(at.lerp(new Vector3f(0.0F, 0.0F, -away), share)).rotate(turned.slerp(facing, share))
			.scale(HELD_SCALE + (1 - HELD_SCALE) * share).translate(-BOARD.x, -BOARD.y, -BOARD.z);
		poseStack.mulPose(new Matrix4f(poseStack.last().pose()).invert().mul(camera).mul(RAISED).mul(new Matrix4f(display).invert()));
		return ConfigManager.get().rallies.tabletNeedsLight ? lit
			: LightCoordsUtil.withBlock(lit, Math.max(LightCoordsUtil.block(lit), Math.round(READING_LIGHT * share)));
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

	/**
	 * Where a place on the frame (its pixels as it is read, 228 by 168) is on the screen, for the modules screen's lines;
	 * null unless the tablet is held all the way up before the eyes in the first person.
	 */
	public static double @Nullable [] rimOnScreen(double rimX, double rimY) {
		Minecraft minecraft = Minecraft.getInstance();
		if (HandAnimations.tabletRaised() < 0.98 || !minecraft.options.getCameraType().isFirstPerson()) {
			return null;
		}

		// As in TabletFittings' RIM: model x falls and z falls as the rim's x and y grow, on the board's face.
		Vector3f at = RAISED.transformPosition(new Vector3f((14.75F - (float) rimX / 16.0F) / 16.0F - 0.5F, SheetInk.TOP / 16.0F - 0.5F,
			(10.125F - (float) rimY / 16.0F) / 16.0F - 0.5F));
		if (at.z >= -0.01F) {
			return null;
		}

		double half = minecraft.getWindow().getGuiScaledHeight() / 2.0;
		return new double[] {minecraft.getWindow().getGuiScaledWidth() / 2.0 + at.x / -at.z / halfView * half, half - at.y / -at.z / halfView * half};
	}

	// ---- Drawing ---------------------------------------------------------------------------------------------------------

	/** Put the end of the player's sleeve under the rim, following the board as it turns to landscape. */
	public static boolean grip(PoseStack pose, HumanoidArm arm, ItemStack stack) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!FairTradeContent.isUnionTablet(stack) || minecraft.player == null || minecraft.player.isInvisible()) {
			return false;
		}
		float raised = reads(minecraft, arm) ? (float) HandMath.smooth(HandAnimations.tabletRaised()) : 0;
		float side = arm == HumanoidArm.RIGHT ? 1 : -1;
		pose.pushPose();
		pose.mulPose(arm == HumanoidArm.RIGHT ? RIGHT : LEFT);
		pose.translate(BOARD.x, -0.5F, BOARD.z);
		pose.mulPose(new Matrix4f().rotationY((1 - raised) * (float) Math.PI / 2));
		pose.translate(-side * (4.7F + raised * 1.6F) / 16, -1.85F / 16, (-3.5F + 1.5F * raised) / 16);
		pose.mulPose(new Matrix4f().rotationY(side * 0.55F).rotateX(1.65F));
		pose.scale(0.82F, 0.82F, 0.82F);
		pose.translate(side * 7.0F / 16, -12.0F / 16, 0);
		return true;
	}

	/** Right after the hand's renderer drew this item, with its pose: draws on its sheet. */
	public static void draw(PoseStack poseStack, SubmitNodeCollector collector, HumanoidArm arm, ItemStack stack, int light) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!FairTradeContent.isUnionTablet(stack)) {
			return;
		}

		UnionTabletScreen read = reads(minecraft, arm) ? pages : null;
		double raised = read != null ? HandAnimations.tabletRaised() : 0.0;
		int lamp = visibleLight(stack);
		int block = LightCoordsUtil.block(light);
		SheetInk.Light lit = lamp <= 0.0F ? (x, z) -> light
			: (x, z) -> LightCoordsUtil.withBlock(light, Math.max(block, Math.round(lamp - LAMP_FADES * (float) Math.hypot(x - TabletFittings.LAMP_X, z - TabletFittings.LAMP_Z))));
		ItemStack top = read == null ? top(stack) : ItemStack.EMPTY;
		poseStack.pushPose();
		poseStack.mulPose(arm == HumanoidArm.RIGHT ? RIGHT : LEFT);
		poseStack.translate(-0.5F, -0.5F, -0.5F);
		poseStack.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
		TabletFittings.draw(poseStack, collector, arm, stack, light, lamp, swing());
		if (TabletModules.has(stack, TabletModule.COMPASS)) {
			drawNeedle(minecraft, poseStack, collector, HandMath.smooth(raised), light);
		}
		if (!ConfigManager.get().client.handAnimations) {
			poseStack.popPose();
			return;
		}
		// The short sheet goes as the tablet turns on its side, the page comes when it is nearly up.
		if (!top.isEmpty()) {
			drawPaper(minecraft, top, poseStack, collector, lit, light);
		} else if (read == null || raised < 0.5) {
			if (glance != null || onMap != null) {
				drawGlance(minecraft.font, poseStack, collector, 1.0 - HandMath.smooth(raised / 0.4), lit);
			}
		} else {
			drawPages(minecraft, read, poseStack, collector, HandMath.smooth((raised - 0.6) / 0.4), lit);
		}

		poseStack.popPose();
	}

	private static void drawPages(Minecraft minecraft, UnionTabletScreen read, PoseStack poseStack, SubmitNodeCollector collector, double shown, SheetInk.Light light) {
		int width = read.sheet()[0];
		int height = read.sheet()[1];
		float across = SheetInk.LENGTH / width;
		float down = SheetInk.WIDTH / height;
		SheetInk.Surface flat = new SheetInk.OnItsSide(across, down);
		SheetInk.blank(width, height).submit(poseStack, collector, flat, 1, light);
		// The map a layer under the rest of the page, the signs on it over it.
		SheetInk under = new SheetInk(shown);
		SheetInk page = new SheetInk(shown);
		read.drawPage(under, page);
		under.submit(poseStack, collector, flat, 2, light);
		page.submit(poseStack, collector, flat, 3, light);
		if (minecraft.gui.screen() == read) {
			double[] at = finger(minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()), minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()));
			SheetInk over = new SheetInk(shown);
			read.drawOver(over, at[0] * width, at[1] * height);
			over.submit(poseStack, collector, flat, 5, light);
		}

		// The sheets of the pages before hang thrown back over the clip, each over the one before, under the one being
		// turned now; on the way to the first page they all come back.
		int thrown = read.thrownBack();
		for (int before = 0; before < thrown; before++) {
			SheetInk.turned(poseStack, collector, new PageCurl(1.0, SheetInk.LENGTH, before), 6, light, false);
		}

		double returning = read.returning();
		int sheets = read.returningSheets();
		for (int before = 0; returning >= 0.0 && before < sheets; before++) {
			SheetInk.turned(poseStack, collector, new PageCurl(1.0 - returning, SheetInk.LENGTH, before), 6, light, before == sheets - 1);
		}

		double turning = read.turning();
		if (turning >= 0.0) {
			PageCurl curl = new PageCurl(turning, SheetInk.LENGTH, thrown);
			SheetInk.turned(poseStack, collector, curl, 7, light, true);
			SheetInk before = new SheetInk(1.0);
			read.drawTurned(before);
			before.submit(poseStack, collector, new SheetInk.Curled(across, down, curl), 9, light);
		}
	}

	/** The compass's needle turns to the bell as the player turns: up on the board is ahead. */
	private static void drawNeedle(Minecraft minecraft, PoseStack poseStack, SubmitNodeCollector collector, double onSide, int light) {
		BlockPos bell = glance != null ? glance.compass().orElse(null) : null;
		if (bell == null || minecraft.player == null) {
			return;
		}

		double east = bell.getX() + 0.5 - minecraft.player.getX();
		double south = bell.getZ() + 0.5 - minecraft.player.getZ();
		double yaw = Math.toRadians(minecraft.player.getYRot());
		double ahead = -Math.sin(yaw) * east + Math.cos(yaw) * south;
		double right = -Math.cos(yaw) * east - Math.sin(yaw) * south;
		double turn = Math.PI / 2.0 * onSide + Math.atan2(right, ahead);
		SheetInk.needle(poseStack, collector, TabletFittings.COMPASS_X, SheetInk.TOP + 4 * SheetInk.ABOVE, TabletFittings.COMPASS_Z,
			(float) Math.cos(turn), (float) Math.sin(turn), NEEDLE, light);
	}

	// ---- A paper on top ----------------------------------------------------------------------------------------------------

	/** The paper on top of the tablet; EMPTY for the union's sheet. Looked up only when the papers have changed. */
	private static ItemStack top(ItemStack tablet) {
		Object papers = tablet.get(DataComponents.CONTAINER);
		if (papers == null) {
			return ItemStack.EMPTY;
		}

		if (papers != paperOf) {
			paperOf = papers;
			paper = TabletSheets.top(tablet);
			ChalkSketch sketch = new ChalkSketch(10L);
			layOutPaper(sketch, Minecraft.getInstance().font, paper);
			paperMarks = sketch.marks();
		}

		return paper;
	}

	/** The paper for tests: how many marks are drawn on it. */
	public static int paperMarks() {
		return paperMarks.size();
	}

	private static void drawPaper(Minecraft minecraft, ItemStack paper, PoseStack poseStack, SubmitNodeCollector collector, SheetInk.Light lit, int light) {
		SheetInk.Surface sheet = new SheetInk.Upright(SheetInk.WIDTH / PAPER_W);
		SheetInk.blank(PAPER_W, PAPER_H).submit(poseStack, collector, sheet, 1, lit);
		MapId id = paper.get(DataComponents.MAP_ID);
		MapItemSavedData map = id != null && minecraft.level != null ? MapItem.getSavedData(id, minecraft.level) : null;
		if (map != null) {
			Matrix4f frame = new Matrix4f();
			float pixel = SheetInk.WIDTH * MAP_SHARE / 128.0F;
			float edge = (1.0F - MAP_SHARE) / 2.0F * PAPER_W;
			sheet.frame(edge, PAPER_TOP - 4, frame);
			poseStack.pushPose();
			poseStack.mulPose(frame);
			float scale = pixel / (SheetInk.WIDTH / PAPER_W);
			// The game draws a map towards the eye on its far side.
			poseStack.translate(0.0F, 0.0F, 2.0F * SheetInk.ABOVE / (SheetInk.WIDTH / PAPER_W));
			poseStack.scale(scale, scale, -scale);
			minecraft.getMapRenderer().extractRenderState(id, map, MAP);
			minecraft.getMapRenderer().render(MAP, poseStack, collector, false, lit.at(8.0F, 5.0F));
			poseStack.popPose();
			return;
		}

		SheetInk ink = new SheetInk(1.0);
		Chalk pencil = Chalk.pencil(ink, minecraft.font);
		paperMarks.forEach(mark -> mark.draw().draw(pencil, 1.0));
		ink.submit(poseStack, collector, sheet, 2, lit);
	}

	/** What the paper says of itself: its name, a line under it, and the lines of its tooltip but the dark ones, how to use it. */
	private static void layOutPaper(ChalkSketch sketch, Font font, ItemStack paper) {
		if (paper.isEmpty() || paper.is(Items.PAPER) && paper.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().isEmpty() && !paper.has(DataComponents.CUSTOM_NAME)) {
			return;
		}

		ToIntFunction<String> width = text -> font.width(Component.literal(text));
		int y = PAPER_TOP;
		for (String line : ChalkMath.wrap(paper.getHoverName().getString(), PAPER_W - 2 * PAPER_EDGE, width)) {
			sketch.text(line, (PAPER_W - width.applyAsInt(line)) / 2, y, PaperBoard.PENCIL);
			y += GLANCE_LINE;
		}

		sketch.stroke(PAPER_EDGE, y + 1, PAPER_W - PAPER_EDGE, y + 1, PaperBoard.PENCIL);
		y += 6;
		for (Component lore : paper.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
			TextColor color = lore.getStyle().getColor();
			int rgb = color != null ? color.getValue() : 0xFFFFFF;
			if (rgb == DARK_GRAY) {
				continue;
			}

			int red = rgb >> 16 & 0xFF;
			int green = rgb >> 8 & 0xFF;
			int ink = red > green * 3 / 2 ? PaperBoard.RED : green > red * 3 / 2 ? PaperBoard.GREEN : PaperBoard.PENCIL;
			for (String line : ChalkMath.wrap(lore.getString(), PAPER_W - 2 * PAPER_EDGE, width)) {
				if (y + GLANCE_LINE > PAPER_H - 2) {
					return;
				}

				sketch.text(line, PAPER_EDGE, y, ink);
				y += GLANCE_LINE;
			}

			y += 3;
		}
	}

	private static final int DARK_GRAY = 0x555555;

	// ---- At a glance -----------------------------------------------------------------------------------------------------

	private static void drawGlance(Font font, PoseStack poseStack, SubmitNodeCollector collector, double shown, SheetInk.Light light) {
		SheetInk.Surface sheet = new SheetInk.Upright(SheetInk.WIDTH / GLANCE_W);
		SheetInk.blank(GLANCE_W, GLANCE_H).submit(poseStack, collector, sheet, 1, light);
		Player player = minecraftPlayer();
		UnionTabletPayload village = onMap;
		if (village != null && player != null && nearMap(village, player)) {
			drawHeldMap(font, poseStack, collector, sheet, shown, light, village, player);
			return;
		}

		if (glance != laidOut) {
			ChalkSketch sketch = new ChalkSketch(9L);
			if (glance != null && !glance.blank()) {
				layOut(sketch, font, glance);
			} else if (glance != null && glance.compass().isPresent() && minecraftPlayer() != null) {
				far(sketch, font, glance, glance.compass().get(), minecraftPlayer());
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

	private static @Nullable Player minecraftPlayer() {
		return Minecraft.getInstance().player;
	}

	/** Whether the player is still on the map the tablet was put down on (or near the village, with no map of it). */
	private static boolean nearMap(UnionTabletPayload village, Player player) {
		TabletMapPayload map = TabletMapView.of(village.bell());
		int reach = map != null ? map.radius() : TabletMapPayload.MOST_RADIUS;
		return Math.abs(player.getX() - village.bell().getX() - 0.5) <= reach && Math.abs(player.getZ() - village.bell().getZ() - 0.5) <= reach;
	}

	/**
	 * Put down on its map, the tablet held shows the map round the player as they walk, the player in the middle (but by
	 * the map's edges), as the map page draws it, whole at once; laid out again as the player gets to another pixel of it.
	 */
	private static void drawHeldMap(Font font, PoseStack poseStack, SubmitNodeCollector collector, SheetInk.Surface sheet, double shown,
		SheetInk.Light light, UnionTabletPayload village, Player player) {
		TabletMapPayload map = TabletMapView.of(village.bell());
		int width = GLANCE_W - 2 * HELD_MAP_EDGE;
		// Under the clip, as the chart is.
		int height = GLANCE_H - GLANCE_TOP - HELD_MAP_EDGE;
		double[] middle = {player.getX() - village.bell().getX() - 0.5, player.getZ() - village.bell().getZ() - 0.5};
		long at = (long) Math.floor(middle[0] * HELD_MAP_BLOCK) << 32 ^ (long) Math.floor(middle[1] * HELD_MAP_BLOCK) & 0xFFFFFFFFL;
		if (village != heldData || map != heldMap || at != heldAt) {
			ChalkSketch sketch = new ChalkSketch(5L);
			double zoom = map != null ? HELD_MAP_BLOCK * map.size() / (width - 2) : 1.0;
			UnionTabletScreen.drawMap(sketch, font, village.bell(), village.places(), player, HELD_MAP_EDGE, GLANCE_TOP, width, height, middle, zoom,
				HELD_MAP_SIGN);
			heldMarks = sketch.marks();
			heldData = village;
			heldMap = map;
			heldAt = at;
		}

		// The map a layer under the rest, as on the page.
		SheetInk under = new SheetInk(shown);
		SheetInk ink = new SheetInk(shown);
		Chalk below = Chalk.pencil(under, font);
		Chalk pencil = Chalk.pencil(ink, font);
		for (ChalkSketch.Mark mark : heldMarks) {
			mark.draw().draw(mark.under() ? below : pencil, 1.0);
		}

		under.submit(poseStack, collector, sheet, 2, light);
		ink.submit(poseStack, collector, sheet, 3, light);
	}

	/** No bell near, but the compass knows a village: which, and how far off it was when the tablet was taken up. */
	private static void far(ChalkSketch sketch, Font font, UnionGlancePayload glance, BlockPos bell, Player player) {
		int blocks = (int) Math.round(Math.hypot(bell.getX() + 0.5 - player.getX(), bell.getZ() + 0.5 - player.getZ()));
		int y = centered(sketch, font, glance.village(), GLANCE_TOP + 20, 4, PaperBoard.PENCIL);
		centered(sketch, font, Component.translatable("fairtrade.tablet.villages.blocks", blocks), y + 2, 4, PaperBoard.PENCIL);
	}

	/** A text in the middle of the sheet, in as many lines as it takes, this many at most; returns the y under it. */
	private static int centered(ChalkSketch sketch, Font font, Component text, int y, int most, int rgb) {
		List<String> parts = ChalkMath.wrap(text.getString(), GLANCE_W - 8, part -> font.width(Component.literal(part)));
		for (String part : parts.subList(0, Math.min(most, parts.size()))) {
			if (y + GLANCE_LINE > GLANCE_H) {
				break;
			}

			sketch.text(part, (GLANCE_W - font.width(Component.literal(part))) / 2, y, rgb);
			y += GLANCE_LINE;
		}

		return y;
	}

	/** Which village, the week as a line and the two levels in red, then in a few words: who the player is there, the mood, a rally. */
	private static void layOut(ChalkSketch sketch, Font font, UnionGlancePayload glance) {
		int left = 8;
		int right = GLANCE_W - 8;
		int top = centered(sketch, font, glance.village(), NAME_TOP, 2, PaperBoard.PENCIL) + 2;
		TabletChart chart = TabletChart.of(glance.history(), glance.murmur(), glance.rally(), left, top, right - left, GLANCE_CHART);
		int bottom = chart.bottom();
		sketch.stroke(left, bottom, left, top - 2, PaperBoard.PENCIL);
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

		int y = bottom + 5;
		for (Line line : lines) {
			y = centered(sketch, font, Component.translatable(line.key()), y, 4, line.rgb()) + 1;
		}
	}

	private record Line(String key, int rgb) {
	}
}
