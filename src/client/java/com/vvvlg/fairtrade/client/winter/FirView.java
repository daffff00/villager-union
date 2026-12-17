package com.vvvlg.fairtrade.client.winter;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * The camera while a fir is dressed ({@link FirScreen}): it leaves the eyes and flies to stand before the fir, looking at
 * its middle, and goes round it as the mouse drags, nearer or farther with the wheel; closed, it flies back to the eyes.
 * The game places its camera at the eyes every frame and {@code FirCameraMixin} then asks {@link #camera} where it is
 * to be instead. Only the view moves: the player stays where it stands, and is not drawn (the camera is not detached).
 *
 * <p>Where the camera was put last is kept, so that the screen can find on it the places it draws and the mouse points
 * at ({@link #project}).
 */
public final class FirView {
	/** How long the flight to the fir and back takes, in milliseconds. */
	private static final double FLY_IN = 520.0;
	private static final double FLY_OUT = 380.0;
	private static final float LOWEST = -12.0F;
	private static final float HIGHEST = 55.0F;

	/** Where the camera is put, and how it looks. */
	public record Pose(Vec3 position, float yaw, float pitch) {
	}

	private static @Nullable BlockPos foot;
	private static int height;
	/** Round the fir (radians, as Ornaments' angles: x by sine, z by cosine) and up (degrees), how far (a share of the usual). */
	private static double around;
	private static float up = 12.0F;
	private static double zoom = 1.0;
	private static boolean leaving;
	private static long changedAt;
	/** How far along the flight it was when it turned back. */
	private static double flownWhenTurned;
	private static @Nullable Pose last;

	private FirView() {
	}

	/** Flies the camera to this fir, from the side the player is on. */
	public static void start(BlockPos fir, int tall, Vec3 eyes) {
		double flown = foot != null && leaving ? flown() : 0.0;
		foot = fir;
		height = tall;
		Vec3 middle = middle();
		around = Math.atan2(eyes.x - middle.x, eyes.z - middle.z);
		up = 12.0F;
		zoom = 1.0;
		leaving = false;
		flownWhenTurned = flown;
		changedAt = now();
	}

	/** Flies it back to the eyes. */
	public static void stop() {
		if (foot != null && !leaving) {
			flownWhenTurned = flown();
			leaving = true;
			changedAt = now();
		}
	}

	/** Whether the camera is away from the eyes, or on its way. */
	public static boolean active() {
		return foot != null;
	}

	/** Whether it stands before the fir (not leaving it): for the screen's places to be drawn. */
	public static boolean settled() {
		return foot != null && !leaving && flown() >= 1.0;
	}

	public static void turn(double dx, double dy) {
		around -= Math.toRadians(dx * 0.6);
		up = Mth.clamp(up + (float) dy * 0.35F, LOWEST, HIGHEST);
	}

	public static void zoom(double steps) {
		zoom = Mth.clamp(zoom - steps * 0.1, 0.55, 1.6);
	}

	/** For tests: turns to look at the fir from this side (radians, as an ornament's angle). */
	public static void lookFrom(double angle, float degreesUp) {
		around = angle;
		up = Mth.clamp(degreesUp, LOWEST, HIGHEST);
	}

	/** How far along the flight, 0 at the eyes and 1 before the fir. */
	private static double flown() {
		double time = now() - changedAt;
		if (leaving) {
			return Math.max(0.0, flownWhenTurned - time / FLY_OUT);
		}

		return Math.min(1.0, flownWhenTurned + time / FLY_IN);
	}

	private static Vec3 middle() {
		return new Vec3(foot.getX() + 0.5, foot.getY() + height * 0.5 + 0.05, foot.getZ() + 0.5);
	}

	/** Where the camera is to be this frame, given where the game put it (at the eyes); null to leave it there. */
	public static @Nullable Pose camera(Vec3 eyes, float eyesYaw, float eyesPitch) {
		if (foot == null) {
			return null;
		}

		double flown = flown();
		if (leaving && flown <= 0.0) {
			foot = null;
			last = null;
			return null;
		}

		Vec3 middle = middle();
		double distance = (0.75 + height * 0.92) * zoom;
		double pitch = Math.toRadians(up);
		Vec3 out = new Vec3(Math.sin(around) * Math.cos(pitch), Math.sin(pitch), Math.cos(around) * Math.cos(pitch));
		Vec3 wanted = middle.add(out.scale(distance));
		// Not into a wall: from just outside the fir out towards the camera, stop short of what is in the way.
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level != null && minecraft.player != null) {
			Vec3 from = middle.add(out.scale(0.8));
			BlockHitResult hit = minecraft.level.clip(new ClipContext(from, wanted, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, minecraft.player));
			if (hit.getType() == HitResult.Type.BLOCK) {
				wanted = middle.add(out.scale(Math.max(0.9, hit.getLocation().distanceTo(middle) - 0.25)));
			}
		}

		Vec3 look = middle.subtract(wanted);
		float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
		float lookPitch = (float) Math.toDegrees(-Math.atan2(look.y, Math.hypot(look.x, look.z)));
		// Eased, both ways.
		float t = (float) (flown * flown * (3.0 - 2.0 * flown));
		Pose pose = new Pose(eyes.lerp(wanted, t), eyesYaw + Mth.wrapDegrees(yaw - eyesYaw) * t, Mth.lerp(t, eyesPitch, lookPitch));
		last = pose;
		return pose;
	}

	/**
	 * Where a point of the world is on the screen (in the screen's scaled pixels) as the camera saw it last, and how far
	 * it is; null behind the camera or with no camera yet.
	 */
	public static double @Nullable [] project(Vec3 point, int screenWidth, int screenHeight) {
		Pose pose = last;
		if (pose == null) {
			return null;
		}

		double yaw = Math.toRadians(pose.yaw());
		double pitch = Math.toRadians(pose.pitch());
		Vec3 forward = new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
		Vec3 right = new Vec3(-Math.cos(yaw), 0.0, -Math.sin(yaw));
		Vec3 upward = right.cross(forward);
		Vec3 d = point.subtract(pose.position());
		double depth = d.dot(forward);
		if (depth < 0.05) {
			return null;
		}

		double half = Math.tan(Math.toRadians(fov()) / 2.0);
		double aspect = screenWidth / (double) Math.max(1, screenHeight);
		double x = d.dot(right) / (depth * half * aspect);
		double y = d.dot(upward) / (depth * half);
		return new double[] {(x + 1.0) / 2.0 * screenWidth, (1.0 - y) / 2.0 * screenHeight, depth};
	}

	/** Whether a place on the fir faces the camera (one on the far side is hidden by the fir). */
	public static boolean facing(double angle) {
		return Math.cos(angle - around) > -0.2;
	}

	/** The world's field of view (the option; the game widens it a little when sprinting, not while dressing a fir). */
	private static double fov() {
		return Minecraft.getInstance().options.fov().get();
	}

	private static long now() {
		return System.nanoTime() / 1_000_000L;
	}
}
