package com.vvvlg.fairtrade.client.ledger;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.HandMath;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * How the open ledger moves in the hand while the plan is read (see {@link LedgerInHand}), so that it lives as a book
 * held by a hand does: it breathes, sways with the steps, dips when the other hand puts a block down, and now and then,
 * standing still, the player does something with it: lets it sink as the hand tires, brings it closer, half shuts it and
 * opens it again, turns it over to the cover, riffles its pages, takes it in a better grip, checks the plan against
 * the list, squares the loose sheets or tilts them to the light. Only on this client, on its own clock.
 */
final class LedgerMotion {
	/** Something the player does with the book now and then, and how long it takes. */
	enum Fidget {
		TIRED(1900L), CLOSER(2200L), SHUT(1800L), COVER(2400L), RIFFLE(1000L), REGRIP(1700L),
		COMPARE(2800L), SQUARE(1350L), LIGHT(2350L);

		final long length;

		Fidget(long length) {
			this.length = length;
		}
	}

	/** A breath, in milliseconds; a step's sway for a block walked. */
	private static final double BREATH = 3200.0;
	private static final double STEP = 0.75 * Math.PI;
	/** The dip when a block is put down, in milliseconds. */
	private static final long NUDGE = 320L;
	/** Between two fidgets, at least this long and up to this much more. */
	private static final long FIDGET_GAP = 22000L;
	private static final int FIDGET_SPREAD = 25000;
	/** A walk faster than this (of the most) and the player is busy walking: no fidget. */
	private static final double BUSY = 0.3;
	private static final Random RANDOM = new Random();

	private static double walked;
	private static double walkedBefore;
	private static double walking;
	private static double walkingBefore;
	private static boolean tracking;
	private static boolean grounded;
	private static float lastYaw;
	private static float lastPitch;
	private static float lagX, lagY, beforeX, beforeY;
	private static float landing;
	private static long landedAt;
	private static long releasedAt;
	private static long tickedAt;
	private static long nudgedAt = Long.MIN_VALUE / 2;
	private static boolean usedBefore;
	private static @Nullable Fidget fidget;
	private static @Nullable Fidget last;
	private static long fidgetAt;
	private static long nextFidgetAt;
	private static boolean riffledTwice;

	private LedgerMotion() {
	}

	/** Where the book is moved to now, in the eyes' space, and how it is turned more (radians), all for this share. */
	record Pose(Vector3f offset, float pitch, float yaw, float roll, float spin) {
	}

	private static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	/** Each client tick, with the book open for the plan or not; the main hand holds the book or something else. */
	static void tick(Minecraft minecraft, boolean open, boolean inMainHand) {
		long now = now();
		Player player = minecraft.player;
		if (!open || player == null) {
			fidget = null;
			tracking = false;
			landing = 0;
			lagX = lagY = beforeX = beforeY = 0;
			usedBefore = false;
			nudgedAt = Long.MIN_VALUE / 2;
			walkingBefore = 0;
			walking = 0.0;
			nextFidgetAt = now + FIDGET_GAP / 2;
			return;
		}

		// Inertia in the wrist. Sample at game ticks, interpolate at the display's frame rate.
		beforeX = lagX;
		beforeY = lagY;
		if (tracking) {
			lagX += (Math.clamp(Mth.wrapDegrees(player.getYRot() - lastYaw) / 14, -1, 1) - lagX) * 0.43F;
			lagY += (Math.clamp((player.getXRot() - lastPitch) / 12, -1, 1) - lagY) * 0.43F;
			if (!grounded && player.onGround()) {
				landing = Math.clamp((float) (player.yo - player.getY()) * 3, 0.25F, 1.0F);
				landedAt = now;
			}
		}
		lastYaw = player.getYRot();
		lastPitch = player.getXRot();
		grounded = player.onGround();
		tracking = true;
		walkingBefore = walking;
		walkedBefore = walked;
		tickedAt = now;
		double step = Math.hypot(player.getX() - player.xo, player.getZ() - player.zo);
		if (grounded && step < 1.5) {
			walked += step;
		}

		walking += ((grounded && step < 1.5 ? Math.min(1.0, step * 5.0) : 0) - walking) * 0.3;
		// The other hand puts a block down or breaks one: the book dips a little with the push.
		boolean used = minecraft.options.keyUse.isDown() || minecraft.options.keyAttack.isDown();
		if (used && !usedBefore && !inMainHand && minecraft.gui.screen() == null) {
			nudgedAt = now;
		}

		usedBefore = used;
		boolean busy = used || walking >= BUSY || !grounded || minecraft.gui.screen() != null;
		if (fidget != null) {
			long into = now - fidgetAt;
			if (releasedAt == 0 && (busy || !ConfigManager.get().client.ledgerFidgets)) {
				releasedAt = now;
			}
			if (fidget == Fidget.RIFFLE && !riffledTwice && into > 420L && releasedAt == 0) {
				riffledTwice = true;
				LedgerInHand.turnPage();
			}

			if (into >= fidget.length || releasedAt != 0 && now - releasedAt >= 260L) {
				fidget = null;
				nextFidgetAt = now + FIDGET_GAP + RANDOM.nextInt(FIDGET_SPREAD);
			}
		} else if (now >= nextFidgetAt && !busy && ConfigManager.get().client.ledgerFidgets) {
			Fidget[] all = Fidget.values();
			Fidget next;
			do {
				next = all[RANDOM.nextInt(all.length)];
			} while (next == last);
			start(next);
		}
	}

	/** Starts one now: for the tick, and for tests. */
	static void start(Fidget next) {
		fidget = next;
		last = next;
		fidgetAt = now();
		releasedAt = 0;
		riffledTwice = false;
		if (next == Fidget.RIFFLE) {
			LedgerInHand.turnPage();
		}
	}

	/** How far the book is shut by the player now, 0 open to 1 at the most (the first frame of its opening). */
	static float shut() {
		Fidget doing = fidget;
		if (doing != Fidget.SHUT) {
			return 0.0F;
		}

		long now = now();
		return swell(Math.clamp((now - fidgetAt) / (double) doing.length, 0.0, 1.0), 0.39) * release(now);
	}

	private static float release(long now) {
		return releasedAt == 0 ? 1 : (float) HandMath.smooth(1 - (now - releasedAt) / 260.0);
	}

	static @Nullable Fidget fidget() {
		return fidget;
	}

	static void clear() {
		fidget = null;
		tracking = false;
		landing = 0;
		lagX = lagY = beforeX = beforeY = 0;
		walked = 0.0;
		walkedBefore = 0.0;
		walking = 0.0;
		nudgedAt = Long.MIN_VALUE / 2;
	}

	/** Comes in softly, stays, goes softly: 0 to 1 to 0 over the share of a fidget done. */
	private static float swell(double done, double edge) {
		return (float) (done < edge ? HandMath.smooth(done / edge) : done > 1.0 - edge ? HandMath.smooth((1.0 - done) / edge) : 1.0);
	}

	/** The book's movement now, for the hand on this side (1 right, -1 left). */
	static Pose pose(float side) {
		long now = now();
		Vector3f offset = new Vector3f();
		float pitch = 0.0F;
		float yaw = 0.0F;
		float roll = 0.0F;
		float spin = 0.0F;

		// Breathing.
		float breath = (float) Math.sin(now / BREATH * 2.0 * Math.PI);
		offset.y += 0.004F * breath;
		pitch += (float) Math.toRadians(0.8) * breath;

		// Steps: from side to side, and down at each.
		double partial = Math.clamp((now - tickedAt) / 50.0, 0.0, 1.0);
		double phase = (walkedBefore + (walked - walkedBefore) * partial) * STEP;
		float amount = (float) (walkingBefore + (walking - walkingBefore) * partial);
		float horizontal = beforeX + (lagX - beforeX) * (float) partial;
		float vertical = beforeY + (lagY - beforeY) * (float) partial;
		offset.x -= 0.026F * horizontal;
		offset.y += 0.023F * vertical;
		yaw -= 0.095F * horizontal;
		pitch += 0.080F * vertical;
		roll -= 0.050F * horizontal;
		offset.x += 0.012F * amount * (float) Math.sin(phase);
		offset.y -= 0.008F * amount * (float) (1 + Math.cos(2 * phase));
		pitch += 0.032F * amount * (float) Math.sin(2 * phase - 0.55);
		roll += (float) Math.toRadians(2.0) * amount * (float) Math.sin(phase);
		float landed = (now - landedAt) / 490.0F;
		if (landed >= 0 && landed < 1) {
			float bounce = impulse(landed) * landing;
			offset.y -= 0.044F * bounce;
			pitch -= 0.12F * bounce;
			roll += side * 0.042F * bounce;
		}

		// A push from the other hand.
		long pushed = now - nudgedAt;
		if (pushed >= 0L && pushed < NUDGE) {
			float push = impulse(pushed / (float) NUDGE);
			offset.y -= 0.022F * push;
			offset.z -= 0.009F * push;
			roll -= side * 0.045F * push;
			pitch -= (float) Math.toRadians(5.0) * push;
		}

		Fidget doing = fidget;
		if (doing != null) {
			double done = Math.clamp((now - fidgetAt) / (double) doing.length, 0.0, 1.0);
			float at = swell(done, 0.45) * release(now);
			float sweep = at * (float) Math.sin(2 * Math.PI * done);
			switch (doing) {
				case TIRED -> {
					// The hand tires: the book sinks and leans out, trembling a little, then comes up again.
					offset.y -= 0.07F * at;
					offset.x += side * 0.025F * at;
					roll -= side * (float) Math.toRadians(11.0) * at;
					pitch -= (float) Math.toRadians(9.0) * at;
					offset.z -= 0.018F * sweep;
					pitch += 0.026F * sweep;
				}
				case CLOSER -> {
					// Brought up to the eyes to see the plan better, standing more upright.
					offset.z += 0.105F * at;
					roll += side * 0.045F * sweep;
					offset.y += 0.05F * at;
					offset.x -= side * 0.014F * at;
					pitch += (float) Math.toRadians(16.0) * at;
					yaw += side * (float) Math.toRadians(8.0) * at;
				}
				case SHUT -> {
					// Half shut, the finger keeping the place, as if to look at something else, then open again
					// (the frames, see shut()); the book comes down a little meanwhile.
					offset.y -= 0.02F * at;
					pitch -= (float) Math.toRadians(6.0) * at;
				}
				case COVER -> {
					// Turned over to look at the cover, and back.
					spin = side * 2.45F * at;
					offset.x -= side * 0.046F * at;
					offset.y += 0.016F * sweep;
					pitch += 0.16F * at;
				}
				case RIFFLE -> {
					// Pages riffled with the thumb: the book tips towards the eyes and shakes a little.
					pitch += (float) Math.toRadians(7.0) * at;
					roll += side * 0.036F * at * (float) Math.sin(done * 4 * Math.PI);
				}
				case REGRIP -> {
					// A better grip: the book goes in towards the middle, tips, and settles back.
					offset.x -= side * 0.062F * at;
					offset.y -= 0.032F * sweep;
					roll += side * (0.13F * at - 0.09F * sweep);
					yaw -= side * 0.12F * at;
				}
				case COMPARE -> {
					// Bring the drawing, then the list of materials, towards the centre of the view.
					float scan = (float) (1 - 2 * HandMath.smooth((done - 0.32) / 0.36)) * at;
					offset.x += 0.035F * scan + side * 0.016F * at;
					offset.z += 0.066F * at;
					offset.y += 0.025F * at;
					pitch += 0.25F * at;
					yaw -= 0.21F * scan;
					roll += 0.054F * scan;
				}
				case SQUARE -> {
					// A pair of light taps on the lower edge to settle the loose sheets.
					float tap = impulse((done - 0.17) / 0.37) + 0.68F * impulse((done - 0.48) / 0.36);
					offset.y += (0.023F - 0.045F * tap) * at;
					roll += side * (0.11F - 0.055F * tap) * at;
					pitch += (0.17F - 0.15F * tap) * at;
				}
				case LIGHT -> {
					// Turn the spread to catch the light; the leading edge rises first.
					offset.x -= side * 0.032F * at;
					offset.y += 0.031F * at;
					yaw += side * (0.3F * at - 0.09F * sweep);
					pitch += 0.14F * sweep;
					roll -= side * 0.17F * at;
				}
			}
		}

		return new Pose(offset, pitch, yaw, roll, spin);
	}

	/** Smooth compression, a smaller rebound and a still endpoint. */
	private static float impulse(double t) {
		return (float) (HandMath.smooth(t / 0.26) - 1.22 * HandMath.smooth((t - 0.26) / 0.39)
			+ 0.22 * HandMath.smooth((t - 0.65) / 0.35));
	}
}
