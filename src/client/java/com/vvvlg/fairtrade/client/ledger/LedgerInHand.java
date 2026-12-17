package com.vvvlg.fairtrade.client.ledger;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.blueprint.BlueprintMaterials;
import com.vvvlg.fairtrade.client.HandAnimations;
import com.vvvlg.fairtrade.client.blueprint.BlueprintGhost;
import com.vvvlg.fairtrade.client.union.SheetInk;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.HandMath;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.EmptyBlockGetter;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * The ledger in the hand while the player's blueprint ghost is shown: it lies open, low before the eyes, with the plan
 * of the ghost's layer on the left page (north up, as the ghost last checked the world: done blocks pale, missing ones
 * in their colors, wrong ones red, the player a dark dot) and on the right what that layer still needs. A page turns
 * when the layer does. The open model's frames come from {@link HandAnimations}; 26.x only, like them.
 */
public final class LedgerInHand {
	/** A page's pixel, in the model's: the pages are 8.75 by 14.5 of the model's. */
	private static final float PIXEL = 1.0F / 12.0F;
	private static final int PAGE_W = 105;
	private static final int PAGE_H = 174;
	/** The open model's pages (open.json): the edge at the top, the face, the left edge, and how each is tilted. */
	private static final float PAGE_TOP = 15.25F;
	private static final Page LEFT_PAGE = new Page(-1.75F, 3.5F, tilt(20.0F, 1.25F, 0.5F));
	private static final Page RIGHT_PAGE = new Page(8.0F, 2.0F, tilt(-17.5F, -0.25F, 10.25F));
	/** The middle of the open book, where the item renderer has it (its pixels / 16, less half a block). */
	private static final Vector3f BOOK = new Vector3f(8.0F / 16.0F - 0.5F, 2.0F / 16.0F - 0.5F, 7.5F / 16.0F - 0.5F);
	/** The model lying open with its spine up and down before the eyes: x up, its face towards them, z to the right. */
	private static final Quaternionfc FACING_EYES = new Matrix3f(0.0F, 1.0F, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 0.0F, 0.0F)
		.getNormalizedRotation(new Quaternionf());
	/** Where it is held, before the eyes (x to the right, y up, -z ahead) and how big. */
	private static final float AT_SIDE = 0.245F;
	private static final float AT_HEIGHT = -0.11F;
	private static final float AWAY = 0.62F;
	private static final float SCALE = 0.33F;
	private static final float TILT = (float) Math.toRadians(40.0);
	private static final float TURN_IN = (float) Math.toRadians(14.0);
	/** The first-person displays of the frames up to open (closed, opening_1 to 3, open), as the game applies them. */
	private static final float[] RIGHT_UP = {5.0F, 5.22F, 5.48F, 5.76F, 6.0F};
	private static final float[] LEFT_ACROSS = {0.0F, 0.275F, 0.6F, 0.95F, 1.25F};
	private static final float[] LEFT_UP = {5.0F, 5.11F, 5.24F, 5.38F, 5.5F};

	private static final int INK = 0xFF3B2A1A;
	private static final int MUTED = 0xFF7A6A4A;
	private static final int RED = 0xFFB0301E;
	private static final int BAR = 0xFFD8CCAA;
	private static final int BAR_DONE = 0xFF6F9A3A;
	private static final int YOU = 0xFF1E1A16;
	private static final int LINES = 8;
	/** A page's margin at its outer edge, and the wider one by the spine. */
	private static final int OUTER = 6;
	private static final int INNER = 14;

	/** Where the hand holds it, in the model's pixels: under the spine, at its bottom end, behind the cover. */
	private static final float GRIP_UP = 1.5F;
	private static final float GRIP_BEHIND = -1.5F;
	private static final float SPINE = 7.5F;
	/** The way the arm goes from the shoulder up to the hand: inwards, up, away from the eyes; and its size. */
	private static final float ARM_OUT = 0.25F;
	private static final float ARM_UP = 1.0F;
	private static final float ARM_TOWARDS = 0.6F;
	private static final float ARM_SCALE = 0.55F;
	/** The arm's size with the book up before the eyes for its screen, where the hand is nearer. */
	private static final float READ_ARM_SCALE = 0.69F;
	/**
	 * The open model's outline as the eyes see it lying open (open.json, in its pixels): up the spine, and across from
	 * the left page's outer edge to the right one's, its thin loose sheets with them. Brought up for the screen, it is
	 * stretched to the screen's spread.
	 */
	private static final float OUTLINE_BOTTOM = 0.5F;
	private static final float OUTLINE_TOP = 17.25F;
	private static final float OUTLINE_LEFT = -2.6F;
	private static final float OUTLINE_RIGHT = 17.0F;
	/** How far before the eyes the book is held for its screen, in blocks, and how thick it is kept then, of its size. */
	private static final float READ_AWAY = 0.6F;
	private static final float READ_DEPTH = 0.5F;
	/** A little smaller than the screen's spread, so that none of it shows round the paper drawn over it. */
	private static final float READ_FIT = 0.92F;
	/** On its way up or down it leans back this much more, at the most. */
	private static final float READ_LEAN = (float) Math.toRadians(40.0);
	/** Up for the screen it leans back a little, its pages lit as a book read in the hand is. */
	private static final Quaternionfc READ_FACING = new Quaternionf().rotationX((float) Math.toRadians(-12.0)).mul(FACING_EYES);
	/** It comes up for the screen in less than the hand takes to open it, so is there when the screen comes; down slower. */
	private static final long RAISING = 280L;
	private static final long LOWERING = 380L;
	private static boolean raising;
	private static long raisedSince = Long.MIN_VALUE / 2;
	private static double raisedBefore;
	private static float lookAcross;
	private static float lookDown;
	private static long lookedAt;

	/** The book as placed last, before the eyes, and by which arm. */
	private static final Matrix4f HELD = new Matrix4f();
	private static @Nullable HumanoidArm heldBy;
	private static long grippedAt = Long.MIN_VALUE / 2;

	private static @Nullable Identifier shownGhost;
	private static int shownLayer = -1;
	private static long turnedAt = Long.MIN_VALUE / 2;
	private static boolean backwards;

	private LedgerInHand() {
	}

	/** Map a 198 by 200 half-spread onto the corresponding tilted face of open.json. */
	static Matrix4f pageFrame(boolean right) {
		Matrix4f frame = new Matrix4f();
		(right ? RIGHT_PAGE : LEFT_PAGE).frame(0, 0, frame);
		return frame.scale(PAGE_W / 198.0F, PAGE_H / 200.0F, 1.0F);
	}

	static Matrix4f modelToEye() {
		return new Matrix4f(HELD).translate(-0.5F, -0.5F, -0.5F).scale(1.0F / 16);
	}

	/** A page of the open model: where its pixel x, y is, lying on its tilted face. */
	private record Page(float left, float face, Matrix4fc tilt) implements SheetInk.Surface {
		@Override
		public void frame(float x, float y, Matrix4f into) {
			into.set(0.0F, 0.0F, PIXEL, 0.0F, -PIXEL, 0.0F, 0.0F, 0.0F, 0.0F, PIXEL, 0.0F, 0.0F, PAGE_TOP - y * PIXEL, this.face, this.left + x * PIXEL, 1.0F);
			this.tilt.mul(into, into);
		}
	}

	private static Matrix4f tilt(float degrees, float originY, float originZ) {
		return new Matrix4f().translate(0.0F, originY, originZ).rotateX((float) Math.toRadians(degrees)).translate(0.0F, -originY, -originZ);
	}

	private static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	/** Whether the ledger in a hand should lie open for the plan: a ghost of the player's own is shown. */
	public static boolean wanted(Minecraft minecraft) {
		Player player = minecraft.player;
		return player != null && BlueprintGhost.current() != null && ConfigManager.get().client.handAnimations
			&& ConfigManager.get().client.blueprintInHand
			&& (FairTradeContent.isLedger(player.getMainHandItem()) || FairTradeContent.isLedger(player.getOffhandItem()));
	}

	/**
	 * How far the ledger in the hand has come up before the eyes for its screen, 0 in the hand to 1 where the screen's
	 * spread lies: while it is opened for the screen and read there, held, the hand seen. Then the screen shows the world
	 * round the book, only dimmed.
	 */
	public static double raised() {
		Minecraft minecraft = Minecraft.getInstance();
		Player player = minecraft.player;
		boolean up = player != null && ConfigManager.get().client.handAnimations && ConfigManager.get().client.ledgerRaised
			&& HandAnimations.ledgerBook() && HandAnimations.seesHand(minecraft)
			&& (FairTradeContent.isLedger(player.getMainHandItem()) || FairTradeContent.isLedger(player.getOffhandItem()));
		if (up != raising) {
			raisedBefore = raisedNow();
			raising = up;
			raisedSince = now();
		}

		return raisedNow();
	}

	private static double raisedNow() {
		return HandMath.opened(raisedBefore, raising, now() - raisedSince, raising ? RAISING : LOWERING);
	}

	/** The frame the player has shut the book to, in the hand: LEDGER_OPEN while it is open. */
	public static int shutFrame() {
		return HandMath.LEDGER_OPEN - Math.round(LedgerMotion.shut() * (HandMath.LEDGER_OPEN - 1));
	}

	/** When the page last turned for another layer. */
	public static long turnedAt() {
		return turnedAt;
	}

	public static void tick(Minecraft minecraft) {
		BlueprintGhost ghost = BlueprintGhost.current();
		Identifier id = ghost == null ? null : ghost.id();
		int layer = ghost == null ? -1 : ghost.layer();
		if (id != null && id.equals(shownGhost) && layer != shownLayer && HandAnimations.ledgerPlan()) {
			backwards = layer < shownLayer;
			turnedAt = now();
		}

		shownGhost = id;
		shownLayer = layer;
		LedgerMotion.tick(minecraft, HandAnimations.ledgerPlan() && HandAnimations.ledgerOpened() >= 1.0,
			minecraft.player != null && FairTradeContent.isLedger(minecraft.player.getMainHandItem()));
	}

	/** A page turns over, with no other layer: the player riffles them. */
	static void turnPage() {
		backwards = false;
		turnedAt = now();
	}

	/** Starts one of the player's movements with the book now, for tests. */
	public static void fidget(String name) {
		LedgerMotion.start(LedgerMotion.Fidget.valueOf(name.toUpperCase(java.util.Locale.ROOT)));
	}

	/** The movement under way, lower case, or null; for tests. */
	public static @Nullable String fidget() {
		LedgerMotion.Fidget doing = LedgerMotion.fidget();
		return doing == null ? null : doing.name().toLowerCase(java.util.Locale.ROOT);
	}

	public static void clear() {
		shownGhost = null;
		shownLayer = -1;
		turnedAt = Long.MIN_VALUE / 2;
		heldBy = null;
		LedgerMotion.clear();
	}

	/** The ledger in this arm's hand is the one open for the plan: the main hand's, if there is one in each. */
	private static boolean shows(HumanoidArm arm, ItemStack stack) {
		return HandAnimations.ledgerPlan() && moves(arm, stack);
	}

	/** The ledger in this arm's hand is the one held open, for the plan or the screen. */
	static boolean moves(HumanoidArm arm, ItemStack stack) {
		Player player = Minecraft.getInstance().player;
		if (player == null || !FairTradeContent.isLedger(stack)) {
			return false;
		}

		return FairTradeContent.isLedger(player.getMainHandItem()) == (arm == player.getMainArm());
	}

	static Matrix4f display(HumanoidArm arm, int frame) {
		int at = Math.clamp(frame, 0, HandMath.LEDGER_OPEN);
		if (arm == HumanoidArm.RIGHT) {
			return turned(0.0F, RIGHT_UP[at], 0.0F, -28.0F, 65.0F, 84.0F);
		}

		// The left hand's display is mirrored by the game: x, and the turns about y and z.
		return turned(LEFT_ACROSS[at], LEFT_UP[at], 0.0F, -34.0F, 121.0F, 77.0F);
	}

	private static Matrix4f turned(float x, float y, float z, float turnX, float turnY, float turnZ) {
		return new Matrix4f().translate(x / 16.0F, y / 16.0F, z / 16.0F)
			.rotate(new Quaternionf().rotationXYZ((float) Math.toRadians(turnX), (float) Math.toRadians(turnY), (float) Math.toRadians(turnZ)))
			.scale(0.73F);
	}

	/** Just before the hand's renderer draws this item: brings the open book from the hand to where it is read. */
	public static void place(PoseStack poseStack, HumanoidArm arm, ItemStack stack) {
		if (!moves(arm, stack)) {
			return;
		}

		float share = HandAnimations.ledgerPlan() ? (float) HandMath.smooth(HandAnimations.ledgerOpened()) : 0.0F;
		float read = (float) HandMath.smooth(raised());
		if (share <= 0.0F && read <= 0.0F) {
			return;
		}

		Minecraft minecraft = Minecraft.getInstance();
		Matrix4f display = display(arm, HandAnimations.frame(HandAnimations.Track.LEDGER));
		Matrix4f camera = new Matrix4f().rotation(minecraft.gameRenderer.mainCamera().rotation());
		Matrix4f inHand = new Matrix4f(camera).invert().mul(poseStack.last().pose()).mul(display);
		Vector3f at = inHand.transformPosition(new Vector3f(BOOK));
		Quaternionf turned = inHand.getNormalizedRotation(new Quaternionf());
		float before = inHand.getScale(new Vector3f()).x;
		float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
		// It lives in the hand: breathes, sways, now and then the player does something with it.
		LedgerMotion.Pose moved = LedgerMotion.pose(side);
		Quaternionf facing = new Quaternionf().rotationZ(moved.roll() * share).rotateY(-side * TURN_IN + moved.yaw() * share)
			.rotateX(-TILT + moved.pitch() * share).mul(FACING_EYES);
		Vector3f where = new Vector3f(side * AT_SIDE, AT_HEIGHT, -AWAY).add(moved.offset().mul(share));
		Vector3f position = at.lerp(where, share);
		Quaternionf rotation = turned.slerp(facing, share);
		Vector3f size = new Vector3f(before + (SCALE - before) * share);
		float spin = moved.spin() * share;
		if (read > 0.0F) {
			// Up before the eyes for the screen, its spread lying where the screen's is.
			Vector3f readSize = new Vector3f();
			position.lerp(reading(minecraft, readSize), read);
			// Lift from below in an arc, letting the far edge follow the wrist.
			float arc = (float) Math.sin(Math.PI * read);
			position.add(side * 0.016F * arc, -0.024F * arc, -0.038F * arc);
			rotation.slerp(new Quaternionf().rotationZ(-side * 0.11F * arc)
				.rotateX(-READ_LEAN * (1.0F - read)).mul(READ_FACING), read);
			if (minecraft.gui.screen() instanceof LedgerBookScreen book && book.printed()) {
				followEyes(minecraft, rotation, position);
			} else {
				lookAcross = lookDown = 0;
				lookedAt = now();
			}
			size.lerp(readSize, read);
			spin *= 1.0F - read;
		}

		Matrix4f held = new Matrix4f().translation(position).rotate(rotation).scale(size).rotateX(spin)
			.translate(-BOOK.x, -BOOK.y, -BOOK.z);
		poseStack.mulPose(new Matrix4f(poseStack.last().pose()).invert().mul(camera).mul(held).mul(new Matrix4f(display).invert()));
		HELD.set(held);
		heldBy = arm;
	}

	/** Follow the reader from one margin to the other without chasing the pointer. */
	private static void followEyes(Minecraft minecraft, Quaternionf rotation, Vector3f position) {
		var window = minecraft.getWindow();
		long time = now();
		float step = (float) (1 - Math.exp(-Math.clamp(time - lookedAt, 0L, 80L) / 180.0));
		lookedAt = time;
		double x = minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()) * 2 / Math.max(1, window.getGuiScaledWidth()) - 1;
		double y = minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()) * 2 / Math.max(1, window.getGuiScaledHeight()) - 1;
		// A window with no size yet (minimised, or a test's hidden one) gives no mouse position.
		if (!Double.isFinite(x) || !Double.isFinite(y)) {
			x = 0.0;
			y = 0.0;
		}

		lookAcross += ((float) Math.clamp(x, -1, 1) - lookAcross) * step;
		lookDown += ((float) Math.clamp(y, -1, 1) - lookDown) * step;
		double phase = time * 2 * Math.PI / 5100.0;
		rotation.rotateLocalZ((float) Math.sin(phase) * 0.004F).rotateLocalY(-lookAcross * 0.059F).rotateLocalX(-lookDown * 0.033F);
		position.y += (float) Math.cos(phase) * 0.0016F;
	}

	/**
	 * Where the book is held for its screen, so that the open model's outline lies on the screen's spread as the hand's
	 * view sees it (its own field of view, not the world's): its middle (BOOK) before the eyes, its size into size.
	 */
	private static Vector3f reading(Minecraft minecraft, Vector3f size) {
		float halfView = (float) Math.tan(Math.toRadians(minecraft.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.hudFov) / 2.0);
		int width = minecraft.getWindow().getGuiScaledWidth();
		int height = Math.max(1, minecraft.getWindow().getGuiScaledHeight());
		float[] spread = LedgerBookScreen.spread(width, height);
		float spreadW = LedgerBookScreen.SPREAD_W * spread[2];
		float spreadH = LedgerBookScreen.SPREAD_H * spread[2];
		// A pixel of the screen, so far away.
		float unit = 2.0F * READ_AWAY * halfView / height;
		Vector3f middle = new Vector3f((spread[0] + spreadW / 2.0F - width / 2.0F) * unit, -(spread[1] + spreadH / 2.0F - height / 2.0F) * unit, -READ_AWAY);
		float up = READ_FIT * spreadH * unit / ((OUTLINE_TOP - OUTLINE_BOTTOM) / 16.0F);
		float across = READ_FIT * spreadW * unit / ((OUTLINE_RIGHT - OUTLINE_LEFT) / 16.0F);
		size.set(up, Math.min(up, across) * READ_DEPTH, across);
		// From BOOK to the outline's middle, as it is turned and sized: BOOK goes that much the other way.
		Vector3f off = new Vector3f((OUTLINE_BOTTOM + OUTLINE_TOP) / 32.0F - 0.5F - BOOK.x, 0.0F,
			(OUTLINE_LEFT + OUTLINE_RIGHT) / 32.0F - 0.5F - BOOK.z).mul(size);
		return middle.sub(READ_FACING.transform(off));
	}

	/**
	 * After the book is drawn: the player's own hand under its spine, the arm coming up from below the
	 * view, as the tablet is held. Pushes a pose for the hand's renderer, which the caller pops; false for no hand.
	 */
	public static boolean grip(PoseStack poseStack, HumanoidArm arm, ItemStack stack) {
		Minecraft minecraft = Minecraft.getInstance();
		if (heldBy != arm || !moves(arm, stack) || minecraft.player == null || minecraft.player.isInvisible()) {
			return false;
		}

		float read = (float) HandMath.smooth(raised());
		if (read <= 0.0F && (!HandAnimations.ledgerPlan() || HandAnimations.ledgerOpened() <= 0.0)) {
			return false;
		}

		float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
		Vector3f hand = HELD.transformPosition(new Vector3f((GRIP_UP - 1.6F * read) / 16.0F - 0.5F, GRIP_BEHIND / 16.0F - 0.5F,
			SPINE / 16.0F - 0.5F));
		Vector3f face = HELD.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F)).normalize();
		// The arm's own y runs from the shoulder to the hand; its z is turned to the book's face.
		Vector3f along = new Vector3f(-side * ARM_OUT, ARM_UP, -ARM_TOWARDS).normalize();
		Vector3f facing = new Vector3f(face).sub(new Vector3f(along).mul(face.dot(along)));
		if (facing.lengthSquared() < 1.0E-4F) {
			// Turned edge on to the arm, as it spins: the arm keeps facing the eyes.
			facing.set(0.0F, 0.0F, 1.0F).sub(new Vector3f(along).mul(along.z));
		}

		facing.normalize();
		Vector3f across = new Vector3f(along).cross(facing);
		Matrix4f camera = new Matrix4f().rotation(minecraft.gameRenderer.mainCamera().rotation());
		Matrix4f at = new Matrix4f().translation(hand)
			.mul(new Matrix4f(across.x, across.y, across.z, 0.0F, along.x, along.y, along.z, 0.0F, facing.x, facing.y, facing.z, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F))
			.scale(ARM_SCALE + (READ_ARM_SCALE - ARM_SCALE) * read).translate(side * 7.0F / 16.0F, -12.0F / 16.0F, 0.0F);
		poseStack.pushPose();
		poseStack.mulPose(new Matrix4f(poseStack.last().pose()).invert().mul(camera).mul(at));
		grippedAt = now();
		return true;
	}

	/** When the hand was last drawn holding the book, for tests. */
	public static long grippedAt() {
		return grippedAt;
	}

	/** Right after the hand's renderer drew this item, with its pose: the plan and what is needed, on the open pages. */
	public static void draw(PoseStack poseStack, SubmitNodeCollector collector, HumanoidArm arm, ItemStack stack, int light) {
		Minecraft minecraft = Minecraft.getInstance();
		int frame = HandAnimations.frame(HandAnimations.Track.LEDGER);
		// Up for its screen, the book carries the screen's spread instead of the plan.
		if (minecraft.gui.screen() instanceof LedgerBookScreen book && book.printable() && moves(arm, stack)) {
			if (frame >= HandMath.LEDGER_OPEN && raised() > 0.7) {
				book.ink().submit(poseStack, collector, arm, light, book.turnedAt(), book.turnedBack());
			}

			return;
		}

		BlueprintGhost ghost = BlueprintGhost.current();
		if (ghost == null || frame < HandMath.LEDGER_OPEN || !shows(arm, stack) || minecraft.player == null) {
			return;
		}

		int layer = Math.clamp(ghost.layer(), 0, ghost.height() - 1);
		SheetInk plan = SheetInk.blank(PAGE_W, PAGE_H);
		drawPlan(minecraft, ghost, layer, plan);
		SheetInk needs = SheetInk.blank(PAGE_W, PAGE_H);
		drawNeeds(minecraft.font, ghost, layer, needs);
		poseStack.pushPose();
		poseStack.mulPose(display(arm, frame));
		poseStack.translate(-0.5F, -0.5F, -0.5F);
		poseStack.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
		// The plan's cells, frame and marks baked into one flat picture: drawn over each other they would flicker.
		plan.flattened(PAGE_W, PAGE_H, true).submit(poseStack, collector, LEFT_PAGE, 1, (x, z) -> light);
		plan.letters().submit(poseStack, collector, LEFT_PAGE, 2, (x, z) -> light);
		needs.flattened(PAGE_W, PAGE_H, true).submit(poseStack, collector, RIGHT_PAGE, 1, (x, z) -> light);
		needs.letters().submit(poseStack, collector, RIGHT_PAGE, 2, (x, z) -> light);
		double turned = (now() - turnedAt) / 390.0;
		if (turned >= 0 && turned < 1) {
			leaf(poseStack, collector, backwards ? 1 - turned : turned, light);
		}
		poseStack.popPose();
	}

	/** A flexible leaf around the spine. Its tip lags behind the base and catches up on landing. */
	static void leaf(PoseStack pose, SubmitNodeCollector nodes, double t, int light) {
		float lift = (float) Math.sin(Math.PI * t);
		float angle = (float) Math.toRadians(17.5 + 142.5 * HandMath.smooth(t));
		float[] height = new float[PAGE_W + 1];
		float[] across = new float[PAGE_W + 1];
		height[0] = 1.32F;
		across[0] = 7.4F;
		SheetInk front = new SheetInk(Math.min(1, lift * 4));
		SheetInk back = new SheetInk(Math.min(1, lift * 4));
		for (int x = 0; x < PAGE_W; x++) {
			float bend = angle + lift * (0.32F - 0.77F * x / PAGE_W);
			height[x + 1] = height[x] + PIXEL * (float) Math.sin(bend);
			across[x + 1] = across[x] + PIXEL * (float) Math.cos(bend);
			int shade = Math.round(44 * lift * (1 - 0.7F * x / PAGE_W));
			int paper = 0xFFFFEFCE - shade * 0x010101;
			front.fill(x, 0, x + 1, PAGE_H, paper);
			back.fill(PAGE_W - x - 1, 0, PAGE_W - x, PAGE_H, paper);
		}
		for (int side : new int[] {1, -1}) {
			SheetInk.Surface curved = (u, v, frame) -> {
				int i = side == 1 ? (int) u : PAGE_W - (int) u;
				frame.set(0, 0, side * PIXEL, 0, -PIXEL, 0, 0, 0, 0, 1, 0, 0,
					PAGE_TOP - v * PIXEL, height[i], across[i], 1);
			};
			(side == 1 ? front : back).submit(pose, nodes, curved, 5, (x, z) -> light);
		}
	}

	// ---- The pages -------------------------------------------------------------------------------------------------------

	/** The left page: the layer from above, north up, and how much of it is done. */
	private static void drawPlan(Minecraft minecraft, BlueprintGhost ghost, int layer, SheetInk page) {
		Font font = minecraft.font;
		centered(font, page, Component.translatable("fairtrade.ledger.blueprint.layer", layer + 1, ghost.height()), 6, INK);
		var placement = ghost.placement();
		int width = Math.max(1, placement.turnedWidth());
		int depth = Math.max(1, placement.turnedDepth());
		int area = PAGE_W - OUTER - INNER;
		int cell = Math.max(1, Math.min(10, area / Math.max(width, depth)));
		int gridX = OUTER + (area - cell * width) / 2;
		int gridY = 18 + (area - cell * depth) / 2;
		page.fill(gridX - 1, gridY - 1, gridX + cell * width + 1, gridY + cell * depth + 1, 0x603B3326);
		page.fill(gridX, gridY, gridX + cell * width, gridY + cell * depth, 0xFFEFE6CF);
		for (BlueprintGhost.PlanCell below : ghost.plan(layer - 1)) {
			page.fill(gridX + below.x() * cell, gridY + below.z() * cell, gridX + (below.x() + 1) * cell, gridY + (below.z() + 1) * cell,
				0x30000000 | mapColor(below.state()) & 0xFFFFFF);
		}

		int wrong = 0;
		for (BlueprintGhost.PlanCell at : ghost.plan(layer)) {
			int x0 = gridX + at.x() * cell;
			int y0 = gridY + at.z() * cell;
			int color = switch (at.mark()) {
				case DONE -> 0x50000000 | mapColor(at.state()) & 0xFFFFFF;
				case MISSING -> mapColor(at.state());
				case WRONG -> RED;
			};
			if (at.mark() == BlueprintGhost.Mark.WRONG) {
				wrong++;
			}

			page.fill(x0, y0, x0 + cell, y0 + cell, color);
			if (at.mark() == BlueprintGhost.Mark.MISSING && cell >= 4) {
				// A missing block is outlined, so it reads as still to do next to a pale one in place.
				page.fill(x0, y0 + cell - 1, x0 + cell, y0 + cell, 0x60000000);
				page.fill(x0 + cell - 1, y0, x0 + cell, y0 + cell - 1, 0x60000000);
			}
		}

		you(minecraft.player, ghost.origin(), gridX, gridY, cell, width, depth, page);
		int all = ghost.count(layer);
		int left = ghost.left(layer);
		int barY = gridY + cell * depth + 6;
		page.fill(OUTER, barY, OUTER + area, barY + 4, BAR);
		page.fill(OUTER, barY, OUTER + (all == 0 ? area : area * (all - left) / all), barY + 4, BAR_DONE);
		Component status = ghost.following() ? Component.translatable("fairtrade.ledger.hand.placing")
			: left == 0 ? Component.translatable("fairtrade.ledger.hand.layer_done") : Component.translatable("fairtrade.ledger.hand.left", left);
		centered(font, page, status, barY + 8, ghost.following() ? MUTED : INK);
		if (wrong > 0) {
			centered(font, page, Component.translatable("fairtrade.ledger.hand.wrong", wrong), barY + 19, RED);
		}
	}

	/** The player on the plan: a dark dot with a tick the way they look, kept on the page's edge when outside. */
	private static void you(Player player, BlockPos origin, int gridX, int gridY, int cell, int width, int depth, SheetInk page) {
		double x = (player.getX() - origin.getX()) * cell;
		double z = (player.getZ() - origin.getZ()) * cell;
		int px = (int) Math.round(Math.clamp(gridX + x, gridX - 3.0, gridX + width * cell + 2.0));
		int pz = (int) Math.round(Math.clamp(gridY + z, gridY - 3.0, gridY + depth * cell + 2.0));
		page.fill(px - 2, pz - 2, px + 2, pz + 2, 0xFFF4E8CC);
		page.fill(px - 1, pz - 1, px + 1, pz + 1, YOU);
		double yaw = Math.toRadians(player.getYRot());
		int tipX = (int) Math.round(px - Math.sin(yaw) * 3.0);
		int tipZ = (int) Math.round(pz + Math.cos(yaw) * 3.0);
		page.fill(tipX - 1, tipZ - 1, tipX + 1, tipZ + 1, YOU);
	}

	/** The right page: the blueprint's name, and the items the layer still needs, the most first. */
	private static void drawNeeds(Font font, BlueprintGhost ghost, int layer, SheetInk page) {
		// Away from the spine on the left, where the ribbon lies.
		int x = INNER;
		int room = PAGE_W - INNER - OUTER;
		int y = 6;
		for (FormattedCharSequence line : font.split(ghost.name(), room).stream().limit(2).toList()) {
			page.letter(font, sequence(line), x, y, INK);
			y += 10;
		}

		y += 6;
		List<BlueprintMaterials.Material> needed = ghost.stillNeeded(layer);
		if (needed.isEmpty()) {
			for (FormattedCharSequence line : font.split(Component.translatable("fairtrade.ledger.hand.nothing"), room)) {
				page.letter(font, sequence(line), x, y, MUTED);
				y += 10;
			}
		} else {
			page.letter(font, Component.translatable("fairtrade.ledger.hand.needed"), x, y, MUTED);
			y += 13;
			int shown = needed.size() > LINES ? LINES - 1 : needed.size();
			for (BlueprintMaterials.Material material : needed.subList(0, shown)) {
				String count = String.valueOf(material.count());
				page.letter(font, Component.literal(count), x, y, INK);
				String name = new ItemStack(material.item()).getHoverName().getString();
				int nameX = x + Math.max(font.width(count), font.width("00")) + 4;
				page.letter(font, Component.literal(font.plainSubstrByWidth(name, PAGE_W - OUTER - nameX)), nameX, y, INK);
				y += 11;
			}

			if (shown < needed.size()) {
				page.letter(font, Component.translatable("fairtrade.ledger.hand.more", needed.size() - shown), x, y, MUTED);
			}
		}

		Component keys = Component.translatable("fairtrade.ledger.hand.keys", Component.keybind("key.fairtrade.ghost_layer_down"),
			Component.keybind("key.fairtrade.ghost_layer_up"));
		List<FormattedCharSequence> lines = font.split(keys, room).stream().limit(2).toList();
		for (int i = 0; i < lines.size(); i++) {
			page.letter(font, sequence(lines.get(i)), x, PAGE_H - 6 - (lines.size() - i) * 10, MUTED);
		}
	}

	static Component sequence(FormattedCharSequence line) {
		StringBuilder text = new StringBuilder();
		line.accept((index, style, codePoint) -> {
			text.appendCodePoint(codePoint);
			return true;
		});
		return Component.literal(text.toString());
	}

	/** Centered on the left page, between its outer edge and the spine's margin. */
	private static void centered(Font font, SheetInk page, Component text, int y, int color) {
		page.letter(font, text, OUTER + (PAGE_W - OUTER - INNER - font.width(text)) / 2, y, color);
	}

	private static int mapColor(BlockState state) {
		MapColor color = state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		// Glass and the like have no map color: a pale blue-grey.
		return 0xFF000000 | (color == MapColor.NONE ? 0xB4C4CC : color.col);
	}
}
