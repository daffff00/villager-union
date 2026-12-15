package com.vvvlg.fairtrade.client.ledger;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.HandMath;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * How the open ledger moves in the hand while the plan is read (see {@link LedgerInHand}), so that it lives as a book
 * held by a hand does: it breathes, sways with the steps, dips when the other hand puts a block down, and now and then,
 * standing still, the player does something with it: lets it sink as the hand tires, brings it closer, half shuts it and
 * opens it again, turns it over to the cover, riffles its pages, takes it in a better grip. Only on this client, in its
 * own clock.
 */
final class LedgerMotion {
	/** Something the player does with the book now and then, and how long it takes. */
	enum Fidget {
		TIRED(1900L), CLOSER(2200L), SHUT(1800L), COVER(2400L), RIFFLE(1000L), REGRIP(1700L);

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
			walking = 0.0;
			nextFidgetAt = now + FIDGET_GAP / 2;
			return;
		}

		walkedBefore = walked;
		tickedAt = now;
		double step = Math.hypot(player.getX() - player.xo, player.getZ() - player.zo);
		if (player.onGround()) {
			walked += step;
		}

		walking += (Math.min(1.0, step * 5.0) - walking) * 0.3;
		// The other hand puts a block down or breaks one: the book dips a little with the push.
		boolean used = minecraft.options.keyUse.isDown() || minecraft.options.keyAttack.isDown();
		if (used && !usedBefore && !inMainHand && minecraft.gui.screen() == null) {
			nudgedAt = now;
		}

		usedBefore = used;
		if (fidget != null) {
			long into = now - fidgetAt;
			if (fidget == Fidget.RIFFLE && !riffledTwice && into > 420L) {
				riffledTwice = true;
				LedgerInHand.turnPage();
			}

			if (into >= fidget.length) {
				fidget = null;
				nextFidgetAt = now + FIDGET_GAP + RANDOM.nextInt(FIDGET_SPREAD);
			}
		} else if (now >= nextFidgetAt && walking < BUSY && minecraft.gui.screen() == null && ConfigManager.get().client.ledgerFidgets) {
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

		return swell(Math.clamp((now() - fidgetAt) / (double) doing.length, 0.0, 1.0), 0.3);
	}

	static @Nullable Fidget fidget() {
		return fidget;
	}

	static void clear() {
		fidget = null;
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
		float amount = (float) walking;
		offset.x += 0.012F * amount * (float) Math.sin(phase);
		offset.y -= 0.016F * amount * (float) Math.abs(Math.cos(phase));
		roll += (float) Math.toRadians(2.0) * amount * (float) Math.sin(phase);

		// A push from the other hand.
		long pushed = now - nudgedAt;
		if (pushed >= 0L && pushed < NUDGE) {
			float push = (float) Math.sin(Math.PI * pushed / NUDGE);
			offset.y -= 0.022F * push;
			pitch -= (float) Math.toRadians(5.0) * push;
		}

		Fidget doing = fidget;
		if (doing != null) {
			double done = Math.clamp((now - fidgetAt) / (double) doing.length, 0.0, 1.0);
			float at = swell(done, 0.3);
			switch (doing) {
				case TIRED -> {
					// The hand tires: the book sinks and leans out, trembling a little, then comes up again.
					offset.y -= 0.07F * at;
					offset.x += side * 0.025F * at;
					roll -= side * (float) Math.toRadians(11.0) * at;
					pitch -= (float) Math.toRadians(9.0) * at;
					offset.y += 0.002F * at * (float) Math.sin(now / 45.0);
				}
				case CLOSER -> {
					// Brought up to the eyes to see the plan better, standing more upright.
					offset.z += 0.13F * at;
					offset.y += 0.05F * at;
					offset.x -= side * 0.09F * at;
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
					spin = (float) Math.PI * swell(done, 0.35);
					offset.y += 0.02F * at;
				}
				case RIFFLE -> {
					// Pages riffled with the thumb: the book tips towards the eyes and shakes a little.
					pitch += (float) Math.toRadians(7.0) * at;
					roll += (float) Math.toRadians(1.5) * at * (float) Math.sin(now / 35.0);
				}
				case REGRIP -> {
					// A better grip: the book goes in towards the middle, tips, and settles back.
					offset.x -= side * 0.12F * at;
					offset.y -= 0.035F * at;
					roll += side * (float) Math.toRadians(13.0) * at;
					yaw -= side * (float) Math.toRadians(10.0) * at;
				}
			}
		}

		return new Pose(offset, pitch, yaw, roll, spin);
	}
}
