package com.vvvlg.fairtrade.client.union;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.HandAnimations;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * The bell antenna (module LINK) on the tablet in the hand: a copper mast on a hinge over the frame's corner across from
 * the compass, the top right as the tablet is read. Held, it lies folded along the frame's top edge towards the compass;
 * as the tablet comes up before the eyes it swings out and stands up out of that edge, leaning a little off the board and
 * out to the side, an amethyst at its tip that glows faintly. Springy: the tip lags as it unfolds, as the player walks,
 * turns and moves the hand, and settles back (worked out from the eye in blocks, as TabletBell's swing). Drawn in the
 * model's pixels, as the fittings are (see TabletFittings: the top edge is at z 10.125, the face at y 0.85).
 */
final class TabletAntenna {
	/** Where the mast stands on its hinge, the frame's corner by rim pixel 226 across and 2 down. */
	private static final Vector3f BASE = new Vector3f(0.65F, 1.05F, 9.975F);
	private static final float LENGTH = 3.0F;
	/** Standing: how far off the board's face it leans, and out from the frame's top towards its side, in degrees. */
	private static final double LEAN = 12.0;
	private static final double OUT = 15.0;
	/** Folded: along the frame's top edge towards the compass, just off the board. */
	private static final Vector3f FOLDED = new Vector3f(1.0F, 0.08F, 0.0F).normalize();
	/** How far up before the eyes the tablet is when the antenna starts to swing out, and when it stands. */
	private static final double UNFOLDS_FROM = 0.4;
	private static final double UNFOLDS_TO = 0.9;
	private static final float LOWEST = 0.06F;
	/** The most it bends from rest, as the cosine: about 35 degrees standing, about 5 folded. */
	private static final double FURTHEST = 0.82;
	private static final double FURTHEST_FOLDED = 0.996;

	/** The spring: how hard it pulls back (per second squared) and how much speed it loses a second. */
	private static final double STIFFNESS = 700.0;
	private static final double DAMPING = 7.0;
	private static final double WALK_SHARE = 0.6;
	private static final double STEP = 1.0 / 240.0;
	private static final int MOST_STEPS = 30;
	private static final long FORGET_MS = 250L;

	private static final int COPPER = 0xFFB26740;
	private static final int EDGE = 0xFFEEAB6A;
	private static final int DARK = 0xFF7A4526;
	private static final int AMETHYST = 0xFF8A55C2;
	private static final int AMETHYST_LIGHT = 0xFFC9A2EE;
	private static final int AMETHYST_DARK = 0xFF5B3A86;

	private static final Map<HumanoidArm, TabletAntenna> ANTENNAS = new EnumMap<>(HumanoidArm.class);

	/** The tip and where it was, and the foot: in blocks, from the world's origin, walk scaled down. */
	private final Vector3d tip = new Vector3d();
	private final Vector3d before = new Vector3d();
	private final Vector3d foot = new Vector3d();
	private long drawnAt;
	private double owed;

	private TabletAntenna() {
	}

	private static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	/** Draws it with the pose of the model in its pixels. */
	static void draw(PoseStack poseStack, SubmitNodeCollector collector, HumanoidArm arm, int light) {
		TabletAntenna antenna = ANTENNAS.computeIfAbsent(arm, key -> new TabletAntenna());
		Vector3f way = antenna.sway(new Matrix4f(poseStack.last().pose()));
		int glow = LightCoordsUtil.withBlock(light, Math.max(9, LightCoordsUtil.block(light)));
		poseStack.pushPose();
		poseStack.translate(BASE.x, BASE.y, BASE.z);
		// The plate on the rim, a hinge on it.
		collector.order(3).submitCustomGeometry(poseStack, RenderTypes.text(GearBoxes.WHITE), (pose, buffer) -> {
			GearBoxes boxes = new GearBoxes(pose, buffer, light);
			boxes.box(-0.3F, -0.2F, -0.4F, 0.4F, 0.04F, 0.3F, COPPER);
			boxes.box(-0.3F, 0.04F, -0.4F, -0.15F, 0.08F, 0.3F, EDGE);
			boxes.box(-0.15F, 0.04F, 0.15F, 0.4F, 0.08F, 0.3F, EDGE);
			boxes.box(-0.24F, 0.0F, -0.24F, 0.24F, 0.3F, 0.24F, DARK);
		});
		poseStack.mulPose(along(way));
		collector.order(3).submitCustomGeometry(poseStack, RenderTypes.text(GearBoxes.WHITE), (pose, buffer) -> {
			GearBoxes boxes = new GearBoxes(pose, buffer, light);
			// The mast: a sleeve, the rod, a ring half way up, a cap under the stone.
			boxes.round(0.2F, 0.0F, 0.7F, DARK);
			boxes.round(0.1F, 0.7F, LENGTH, COPPER);
			boxes.round(0.17F, LENGTH * 0.55F, LENGTH * 0.55F + 0.14F, EDGE);
			boxes.round(0.22F, LENGTH, LENGTH + 0.18F, COPPER);
			// The amethyst: a cluster of points, lit by itself a little.
			boxes.light(glow);
			boxes.round(0.32F, LENGTH + 0.18F, LENGTH + 0.75F, AMETHYST);
			boxes.round(0.2F, LENGTH + 0.75F, LENGTH + 1.05F, AMETHYST_LIGHT);
			boxes.round(0.08F, LENGTH + 1.05F, LENGTH + 1.25F, AMETHYST_LIGHT);
			boxes.at(0.24F, 0.05F);
			boxes.round(0.12F, LENGTH + 0.3F, LENGTH + 0.95F, AMETHYST_DARK);
			boxes.at(-0.2F, -0.12F);
			boxes.round(0.1F, LENGTH + 0.25F, LENGTH + 0.85F, AMETHYST_LIGHT);
		});
		poseStack.popPose();
	}

	/** Turns the mast's own up (+y) to the way it points, its sides as near the board's as they can be. */
	private static Matrix4f along(Vector3f way) {
		Vector3f side = new Vector3f(0.0F, 1.0F, 0.0F).cross(way);
		if (side.lengthSquared() < 1.0E-4F) {
			side.set(1.0F, 0.0F, 0.0F);
		}

		side.normalize();
		Vector3f front = new Vector3f(side).cross(way).normalize();
		return new Matrix4f(side.x, side.y, side.z, 0.0F, way.x, way.y, way.z, 0.0F, front.x, front.y, front.z, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F);
	}

	/** How far it has swung out: 0 folded, 1 standing, eased, as far as the tablet has come up before the eyes. */
	static double unfolded() {
		double share = Math.clamp((HandAnimations.tabletRaised() - UNFOLDS_FROM) / (UNFOLDS_TO - UNFOLDS_FROM), 0.0, 1.0);
		return share * share * (3.0 - 2.0 * share);
	}

	/** Where the mast points at rest, on the model: swung from folded to standing as far as it is out. */
	private static Vector3f rest(double out) {
		double lean = Math.toRadians(LEAN);
		double side = Math.toRadians(OUT);
		Vector3f standing = new Vector3f((float) (-Math.cos(lean) * Math.sin(side)), (float) Math.sin(lean),
			(float) (Math.cos(lean) * Math.cos(side))).normalize();
		return new Vector3f(FOLDED).lerp(standing, (float) out).normalize();
	}

	/** One frame of the spring; gives the way the mast points, on the model. */
	private Vector3f sway(Matrix4f model) {
		Minecraft minecraft = Minecraft.getInstance();
		Vec3 eye = minecraft.gameRenderer.mainCamera().position();
		Vector3f near = model.transformPosition(new Vector3f(BASE));
		Vector3d footNow = new Vector3d(eye.x * WALK_SHARE + near.x, eye.y * WALK_SHARE + near.y, eye.z * WALK_SHARE + near.z);
		double out = unfolded();
		Vector3f rest = rest(out);
		double furthest = FURTHEST_FOLDED + (FURTHEST - FURTHEST_FOLDED) * out;
		Vector3f reach = model.transformDirection(new Vector3f(rest).mul(LENGTH));
		double length = reach.length();
		Matrix4f toModel = new Matrix4f(model).invert();

		long now = now();
		double seconds = (now - this.drawnAt) / 1000.0;
		if (now - this.drawnAt > FORGET_MS || this.foot.distance(footNow) > 4.0 || length <= 0.0) {
			// Taken up again, or moved far at once: it stands at rest.
			this.tip.set(footNow.x + reach.x, footNow.y + reach.y, footNow.z + reach.z);
			this.before.set(this.tip);
			this.foot.set(footNow);
			this.owed = 0.0;
			seconds = 0.0;
		}

		this.drawnAt = now;
		this.owed = Math.min(this.owed + seconds, MOST_STEPS * STEP);
		int steps = (int) (this.owed / STEP);
		this.owed -= steps * STEP;
		Vector3d from = new Vector3d(this.foot);
		double keep = Math.exp(-DAMPING * STEP);
		for (int i = 1; i <= steps; i++) {
			Vector3d at = new Vector3d(from).lerp(footNow, i / (double) steps);
			Vector3d pull = new Vector3d(at).add(reach.x, reach.y, reach.z).sub(this.tip).mul(STIFFNESS * STEP * STEP);
			Vector3d moved = new Vector3d(this.tip).sub(this.before).mul(keep);
			this.before.set(this.tip);
			this.tip.add(moved).add(pull);
			this.hold(at, length);
		}

		this.foot.set(footNow);
		this.hold(footNow, length);
		Vector3d points = new Vector3d(this.tip).sub(footNow);
		Vector3f way = toModel.transformDirection(new Vector3f((float) points.x, (float) points.y, (float) points.z)).normalize();
		if (!Float.isFinite(way.x)) {
			return rest;
		}

		float dot = way.dot(rest);
		if (dot < furthest) {
			// Bent too far: as far as it bends, the way it was going.
			Vector3f across = new Vector3f(way).sub(new Vector3f(rest).mul(dot));
			if (across.lengthSquared() < 1.0E-6F) {
				return rest;
			}

			across.normalize().mul((float) Math.sqrt(1.0 - furthest * furthest));
			way = new Vector3f(rest).mul((float) furthest).add(across);
		}

		way.y = Math.max(way.y, LOWEST);
		return way.normalize();
	}

	/** The mast doesn't stretch: the tip stays its length from the foot. */
	private void hold(Vector3d foot, double length) {
		Vector3d out = new Vector3d(this.tip).sub(foot);
		double distance = out.length();
		if (distance > 1.0E-9) {
			this.tip.set(foot).add(out.mul(length / distance));
		}
	}
}
