package com.vvvlg.fairtrade.client.union;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.vvvlg.fairtrade.FairTrade;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * The bell module on the tablet in the hand, 26.x only: a little bell on a short chain from an arm out of the frame's
 * edge, low on its right as the tablet is read (on its side), so it hangs along the frame; held upright or tilted, it
 * hangs from the bottom edge, under the frame. A pendulum: it hangs
 * towards the ground however the tablet is turned, swings as the player walks, turns and moves the hand, and settles;
 * when the village gets worse ({@link #ring}) it is knocked hard. It never goes through the board.
 *
 * <p>The hand's pose has the camera's turn in it (the game starts it from the view's rotation, 26.2 and 26.3 alike), so
 * its frame lies along the world: down is down. The swing is worked out there, in blocks, from the eye.
 */
public final class TabletBell {
	private static final Identifier WHITE = FairTrade.id("textures/misc/white.png");
	/**
	 * On the model, in its pixels: the pin it hangs from, on a little arm out of the rim's edge, and the board it must not
	 * go into. The edge there is the frame's right as the tablet is read, low on it, by rim pixel 110 down (see
	 * TabletFittings); held upright it is the frame's bottom edge.
	 */
	private static final Vector3f PIN = new Vector3f(-0.05F, 0.42F, 3.25F);
	private static final float EDGE = 0.5F;
	private static final float FACE = 0.85F;
	private static final float[] BOARD = {0.5F, 0.0F, -0.375F, 14.75F, FACE, 10.125F};
	/** From the pin to the middle of the bell, and how round it is there. */
	private static final float REACH = 1.2F;
	private static final float RADIUS = 0.5F;

	private static final double GRAVITY = 9.8;
	/** The swing loses this much of its speed a second; the walk moves the pin this share of the way. */
	private static final double DAMPING = 1.8;
	private static final double WALK_SHARE = 0.6;
	/** A knock when the village gets worse: about this far it swings out, in radians. */
	private static final double KNOCK = 0.8;
	/** Never further round than this from hanging down (the chain is no rod), as the cosine. */
	private static final double HIGHEST = -0.6;
	private static final double STEP = 1.0 / 240.0;
	private static final int MOST_STEPS = 30;
	private static final long FORGET_MS = 250L;

	private static final int BRASS = 0xFFBE8036;
	private static final int GOLD = 0xFFFFCE60;
	private static final int DARK = 0xFF7A4E22;
	private static final int CLAPPER = 0xFF4A3018;

	private static final Map<HumanoidArm, TabletBell> BELLS = new EnumMap<>(HumanoidArm.class);
	private static long knockedAt;

	/** Where the bell is and was, in blocks, and where the pin was: from the world's origin, walk scaled down. */
	private final Vector3d bob = new Vector3d();
	private final Vector3d before = new Vector3d();
	private final Vector3d pin = new Vector3d();
	private long drawnAt;
	private long knocked;
	/** Time not yet stepped through, in seconds. */
	private double owed;
	private double tilt;

	private TabletBell() {
	}

	/** The village got worse: every bell in a hand gets a knock. */
	static void ring(long at) {
		knockedAt = at;
	}

	/** How far from straight down the bell in this hand hangs, in degrees; -1 when it isn't drawn. For tests. */
	public static double tilt(HumanoidArm arm) {
		TabletBell bell = BELLS.get(arm);
		return bell == null || now() - bell.drawnAt > FORGET_MS ? -1.0 : bell.tilt;
	}

	private static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	/** Draws it with the pose of the model in its pixels, as the fittings are; shake moves the clapper. */
	static void draw(PoseStack poseStack, SubmitNodeCollector collector, HumanoidArm arm, int light, float shake) {
		TabletBell bell = BELLS.computeIfAbsent(arm, key -> new TabletBell());
		Matrix4f model = new Matrix4f(poseStack.last().pose());
		Vector3f way = bell.swing(model);
		bracket(poseStack, collector, light);
		poseStack.pushPose();
		poseStack.translate(PIN.x, PIN.y, PIN.z);
		poseStack.mulPose(hanging(way));
		collector.order(3).submitCustomGeometry(poseStack, RenderTypes.text(WHITE), (pose, buffer) -> {
			Boxes boxes = new Boxes(pose, buffer, light);
			// A short chain of two links, the second across the first.
			for (int link = 0; link < 2; link++) {
				float top = -0.3F * link;
				boolean across = link % 2 == 1;
				boxes.add(across ? 0.04F : 0.1F, top - 0.34F, across ? 0.1F : 0.04F, top, DARK);
			}
			boxes.add(0.12F, -0.75F, 0.12F, -0.6F, BRASS);
			boxes.add(0.28F, -0.95F, 0.28F, -0.75F, GOLD);
			boxes.add(0.4F, -1.5F, 0.4F, -0.95F, GOLD);
			boxes.add(0.52F, -1.68F, 0.52F, -1.5F, BRASS);
			boxes.at(shake * 0.5F, 0.0F);
			boxes.add(0.1F, -1.82F, 0.1F, -1.68F, CLAPPER);
		});
		poseStack.popPose();
	}

	/** The little arm out of the rim's edge the chain hangs from, with a plate on the edge; it stays with the board. */
	private static void bracket(PoseStack poseStack, SubmitNodeCollector collector, int light) {
		poseStack.pushPose();
		poseStack.translate((EDGE + PIN.x) / 2.0F, PIN.y, PIN.z);
		collector.order(3).submitCustomGeometry(poseStack, RenderTypes.text(WHITE), (pose, buffer) -> {
			Boxes boxes = new Boxes(pose, buffer, light);
			float half = (EDGE - PIN.x) / 2.0F;
			boxes.add(half + 0.06F, -0.07F, 0.07F, 0.07F, BRASS);
			boxes.at(half - 0.02F, 0.0F);
			boxes.add(0.04F, -0.36F, 0.24F, 0.36F, DARK);
		});
		poseStack.popPose();
	}

	/** Turns the bell's own down (-y) to the way it hangs, its front as near the board's face as it can. */
	private static Matrix4f hanging(Vector3f way) {
		Vector3f up = new Vector3f(way).negate();
		Vector3f side = new Vector3f(0.0F, 1.0F, 0.0F).cross(up);
		if (side.lengthSquared() < 1.0E-4F) {
			side.set(1.0F, 0.0F, 0.0F).cross(up);
		}

		side.normalize();
		Vector3f front = new Vector3f(side).cross(up).normalize();
		return new Matrix4f(side.x, side.y, side.z, 0.0F, up.x, up.y, up.z, 0.0F, front.x, front.y, front.z, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F);
	}

	/** One frame of the pendulum; gives the way the bell hangs, on the model. */
	private Vector3f swing(Matrix4f model) {
		Minecraft minecraft = Minecraft.getInstance();
		Vec3 eye = minecraft.gameRenderer.mainCamera().position();
		Vector3f near = model.transformPosition(new Vector3f(PIN));
		Vector3d pinNow = new Vector3d(eye.x * WALK_SHARE + near.x, eye.y * WALK_SHARE + near.y, eye.z * WALK_SHARE + near.z);
		float pixel = model.transformDirection(new Vector3f(1.0F, 0.0F, 0.0F)).length();
		double reach = REACH * pixel;
		Matrix4f toModel = new Matrix4f(model).invert();

		long now = now();
		double seconds = (now - this.drawnAt) / 1000.0;
		if (now - this.drawnAt > FORGET_MS || this.pin.distance(pinNow) > 4.0 || reach <= 0.0) {
			// Taken up again, or moved far at once: it hangs still.
			this.bob.set(pinNow.x, pinNow.y - reach, pinNow.z);
			this.before.set(this.bob);
			this.pin.set(pinNow);
			this.knocked = knockedAt;
			this.owed = 0.0;
			seconds = 0.0;
		}

		this.drawnAt = now;
		if (this.knocked != knockedAt) {
			this.knocked = knockedAt;
			this.knock(model, pinNow, reach);
		}

		this.owed = Math.min(this.owed + seconds, MOST_STEPS * STEP);
		int steps = (int) (this.owed / STEP);
		this.owed -= steps * STEP;
		Vector3d from = new Vector3d(this.pin);
		double keep = Math.exp(-DAMPING * STEP);
		for (int i = 1; i <= steps; i++) {
			Vector3d at = new Vector3d(from).lerp(pinNow, i / (double) steps);
			Vector3d moved = new Vector3d(this.bob).sub(this.before).mul(keep);
			this.before.set(this.bob);
			this.bob.add(moved).add(0.0, -GRAVITY * STEP * STEP, 0.0);
			this.hold(at, reach, toModel);
		}

		this.pin.set(pinNow);
		this.hold(pinNow, reach, toModel);
		Vector3d hangs = new Vector3d(this.bob).sub(pinNow).normalize();
		this.tilt = Math.toDegrees(Math.acos(Math.clamp(-hangs.y, -1.0, 1.0)));
		return toModel.transformDirection(new Vector3f((float) hangs.x, (float) hangs.y, (float) hangs.z)).normalize();
	}

	/** Sends it swinging across the way it hangs: along the board if it can, else out of the board's face. */
	private void knock(Matrix4f model, Vector3d at, double reach) {
		Vector3d hangs = new Vector3d(this.bob).sub(at).normalize();
		Vector3d across = null;
		for (Vector3f axis : new Vector3f[] {new Vector3f(1.0F, 0.0F, 0.0F), new Vector3f(0.0F, 0.0F, 1.0F), new Vector3f(0.0F, 1.0F, 0.0F)}) {
			Vector3f world = model.transformDirection(axis).normalize();
			Vector3d candidate = new Vector3d(world.x, world.y, world.z);
			candidate.fma(-candidate.dot(hangs), hangs);
			if (candidate.length() > 0.5) {
				across = candidate.normalize();
				break;
			}
		}

		if (across != null) {
			this.before.fma(-KNOCK * Math.sqrt(GRAVITY * reach) * STEP, across);
		}
	}

	/** On its chain from the pin, not too high, and off the board. */
	private void hold(Vector3d at, double reach, Matrix4f toModel) {
		Vector3d hangs = new Vector3d(this.bob).sub(at);
		if (hangs.lengthSquared() < 1.0E-12) {
			hangs.set(0.0, -1.0, 0.0);
		}

		hangs.normalize();
		if (hangs.y > -HIGHEST) {
			double flat = Math.sqrt(hangs.x * hangs.x + hangs.z * hangs.z);
			double side = Math.sqrt(1.0 - HIGHEST * HIGHEST);
			hangs.set(flat < 1.0E-6 ? side : hangs.x / flat * side, -HIGHEST, flat < 1.0E-6 ? 0.0 : hangs.z / flat * side);
		}

		Vector3f way = toModel.transformDirection(new Vector3f((float) hangs.x, (float) hangs.y, (float) hangs.z)).normalize();
		Vector3f middle = new Vector3f(way).mul(REACH).add(PIN);
		if (offBoard(middle)) {
			way.set(middle).sub(PIN).normalize();
			Matrix4f toWorld = new Matrix4f(toModel).invert();
			Vector3f back = toWorld.transformDirection(new Vector3f(way)).normalize();
			hangs.set(back.x, back.y, back.z);
			// Against the board it stops, mostly.
			this.before.lerp(this.bob, 0.3);
		}

		this.bob.set(at).add(hangs.mul(reach));
	}

	/** Pushes the bell's middle out of the board; whether it had to. */
	private static boolean offBoard(Vector3f middle) {
		float x = Math.clamp(middle.x, BOARD[0], BOARD[3]);
		float y = Math.clamp(middle.y, BOARD[1], BOARD[4]);
		float z = Math.clamp(middle.z, BOARD[2], BOARD[5]);
		Vector3f out = new Vector3f(middle).sub(x, y, z);
		float distance = out.length();
		if (distance >= RADIUS) {
			return false;
		}

		if (distance > 1.0E-4F) {
			middle.set(x, y, z).add(out.mul(RADIUS / distance));
			return true;
		}

		// Inside: out the nearest face.
		float[] gaps = {middle.x - BOARD[0], BOARD[3] - middle.x, middle.y - BOARD[1], BOARD[4] - middle.y, middle.z - BOARD[2], BOARD[5] - middle.z};
		int nearest = 0;
		for (int i = 1; i < gaps.length; i++) {
			if (gaps[i] < gaps[nearest]) {
				nearest = i;
			}
		}

		float push = gaps[nearest] + RADIUS;
		switch (nearest) {
			case 0 -> middle.x -= push;
			case 1 -> middle.x += push;
			case 2 -> middle.y -= push;
			case 3 -> middle.y += push;
			case 4 -> middle.z -= push;
			default -> middle.z += push;
		}

		return true;
	}

	/** Coloured boxes around the bell's own up axis, each face a little darker by the way it looks, both ways round. */
	private static final class Boxes {
		private static final float[] SHADES = {0.62F, 1.0F, 0.8F, 0.8F, 0.7F, 0.7F};
		private final PoseStack.Pose pose;
		private final VertexConsumer buffer;
		private final int light;
		private float shiftX;
		private float shiftZ;

		Boxes(PoseStack.Pose pose, VertexConsumer buffer, int light) {
			this.pose = pose;
			this.buffer = buffer;
			this.light = light;
		}

		void at(float x, float z) {
			this.shiftX = x;
			this.shiftZ = z;
		}

		/** A box half this wide each way across, from bottom to top. */
		void add(float halfX, float bottom, float halfZ, float top, int argb) {
			float x0 = this.shiftX - halfX;
			float x1 = this.shiftX + halfX;
			float z0 = this.shiftZ - halfZ;
			float z1 = this.shiftZ + halfZ;
			float[][][] faces = {
				{{x0, bottom, z0}, {x1, bottom, z0}, {x1, bottom, z1}, {x0, bottom, z1}},
				{{x0, top, z0}, {x0, top, z1}, {x1, top, z1}, {x1, top, z0}},
				{{x0, bottom, z0}, {x0, top, z0}, {x1, top, z0}, {x1, bottom, z0}},
				{{x0, bottom, z1}, {x1, bottom, z1}, {x1, top, z1}, {x0, top, z1}},
				{{x0, bottom, z0}, {x0, bottom, z1}, {x0, top, z1}, {x0, top, z0}},
				{{x1, bottom, z0}, {x1, top, z0}, {x1, top, z1}, {x1, bottom, z1}}};
			for (int face = 0; face < faces.length; face++) {
				int color = shaded(argb, SHADES[face]);
				for (int corner = 0; corner < 8; corner++) {
					float[] at = faces[face][corner < 4 ? corner : 7 - corner];
					this.buffer.addVertex(this.pose, at[0], at[1], at[2]).setColor(color).setUv(0.5F, 0.5F).setLight(this.light);
				}
			}
		}

		private static int shaded(int argb, float shade) {
			int red = (int) ((argb >> 16 & 0xFF) * shade);
			int green = (int) ((argb >> 8 & 0xFF) * shade);
			int blue = (int) ((argb & 0xFF) * shade);
			return argb & 0xFF000000 | red << 16 | green << 8 | blue;
		}
	}
}
