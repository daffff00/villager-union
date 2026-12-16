package com.vvvlg.fairtrade.trust;

import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.AffinityMath;
import com.vvvlg.fairtrade.core.GreetingMath;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.holiday.Holiday;
import com.vvvlg.fairtrade.holiday.HolidayGifts;
import com.vvvlg.fairtrade.holiday.Holidays;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.speech.Speech;
import com.vvvlg.fairtrade.speech.SpeechLines;
import com.vvvlg.fairtrade.union.Union;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * A villager meets a player who comes near with a gesture, by what the village thinks of the player: a bow for one of
 * its own, a nod for a regular or a friend, a head shake and a turned back for an outcast. No words, in either speech
 * style. The sparkles are the greeted player's alone; everybody sees the head move and hears the villager. On a holiday
 * ({@link Holidays}) everyone but an outcast is greeted, a stranger with a nod, in the holiday's words, and the elder
 * hands the holiday's gift ({@link HolidayGifts}).
 *
 * <p>Who was greeted when is kept in memory only: after a restart a villager may greet once more.
 */
public final class Greetings {
	/** The gesture a villager is making now. */
	private static final Map<Villager, Gesture> GESTURES = new WeakHashMap<>();
	/** When each villager last greeted each player, in game ticks. */
	private static final Map<Villager, Map<UUID, Long>> GREETED = new WeakHashMap<>();

	private Greetings() {
	}

	private record Gesture(GreetingMath.Gesture kind, UUID player, long start) {
	}

	private static FairTradeConfig.Greetings config() {
		return ConfigManager.get().greetings;
	}

	public static boolean enabled() {
		return ConfigManager.get().enabled && config().enabled;
	}

	public static void clear() {
		GESTURES.clear();
		GREETED.clear();
	}

	/** Every tick of a villager: carries on a gesture; once a second, looks out for players to greet. */
	public static void tick(Villager villager, ServerLevel level) {
		Gesture gesture = GESTURES.get(villager);
		if (gesture != null) {
			gesture(villager, level, gesture);
			return;
		}

		if (!enabled() || villager.isBaby() || (villager.tickCount + villager.getId()) % 20 != 0 || busy(villager)) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		if (bell == null) {
			return;
		}

		FairTradeConfig.Greetings config = config();
		long now = level.getGameTime();
		for (ServerPlayer player : level.players()) {
			if (player.isSpectator() || player.distanceToSqr(villager) > config.radius * config.radius || !villager.hasLineOfSight(player)
				|| greetedLately(villager, player.getUUID(), now)) {
				continue;
			}

			GreetingMath.Gesture kind = choose(villager, level, bell, player);
			if (kind != GreetingMath.Gesture.NONE) {
				start(villager, level, player, kind);
				if (kind != GreetingMath.Gesture.COLD) {
					HolidayGifts.greeted(villager, level, bell, player);
				}

				return;
			}
		}
	}

	/** What this villager does for this player. */
	public static GreetingMath.Gesture choose(Villager villager, ServerLevel level, BlockPos bell, ServerPlayer player) {
		VillageTrust.View view = VillageTrust.view(level, bell, player);
		TrustMath.Step step = view != null ? view.step() : null;
		boolean friend = Affinity.enabled() && Affinity.band(villager, player.getUUID()).ordinal() >= AffinityMath.Band.FRIEND.ordinal();
		return Holidays.active() != null ? GreetingMath.chooseOnHoliday(step, friend, config().bowFrom, config().nodFrom)
			: GreetingMath.choose(step, friend, config().bowFrom, config().nodFrom);
	}

	/** The gesture the villager is making now, or null; for tests and the debug panel. */
	public static GreetingMath.@Nullable Gesture current(Villager villager) {
		Gesture gesture = GESTURES.get(villager);
		return gesture != null ? gesture.kind() : null;
	}

	/** Forgets whom this villager has greeted, so it greets again: for tests. */
	public static void forget(Villager villager) {
		GREETED.remove(villager);
	}

	private static boolean busy(Villager villager) {
		return !villager.isAlive() || villager.isSleeping() || villager.isPassenger() || villager.getTradingPlayer() != null
			|| villager.getBrain().isActive(Activity.PANIC) || villager.getBrain().isActive(Activity.RAID)
			|| villager.getBrain().isActive(Activity.PRE_RAID) || Union.rallying(villager) != null;
	}

	private static boolean greetedLately(Villager villager, UUID player, long now) {
		Map<UUID, Long> greeted = GREETED.get(villager);
		Long last = greeted != null ? greeted.get(player) : null;
		return last != null && now >= last && now - last < config().cooldownMinutes * 1200L;
	}

	private static void start(Villager villager, ServerLevel level, ServerPlayer player, GreetingMath.Gesture kind) {
		long now = level.getGameTime();
		GREETED.computeIfAbsent(villager, ignored -> new HashMap<>()).put(player.getUUID(), now);
		GESTURES.put(villager, new Gesture(kind, player.getUUID(), now));
		// It stops for the gesture; its brain sends it on afterwards.
		villager.getNavigation().stop();
		villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		double eyes = villager.getEyeY() + 0.4;
		switch (kind) {
			case BOW -> {
				villager.makeSound(SoundEvents.VILLAGER_CELEBRATE);
				sparkle(level, player, ParticleTypes.HAPPY_VILLAGER, villager, eyes, 6);
			}
			case NOD -> {
				villager.makeSound(SoundEvents.VILLAGER_YES);
				sparkle(level, player, ParticleTypes.HAPPY_VILLAGER, villager, eyes, 2);
			}
			case COLD -> {
				villager.setUnhappyCounter(40);
				villager.makeSound(SoundEvents.VILLAGER_NO);
				sparkle(level, player, ParticleTypes.ANGRY_VILLAGER, villager, eyes, 1);
			}
			case NONE -> {
			}
		}

		// On a holiday a warm greeting is the holiday's, with a spark of fireworks.
		Holiday holiday = Holidays.active();
		SpeechLines.Family festive = holiday != null && kind != GreetingMath.Gesture.COLD
			? holiday.greetingLines(snowy(villager), villager.getRandom()) : null;
		if (holiday != null && kind != GreetingMath.Gesture.COLD) {
			sparkle(level, player, ParticleTypes.FIREWORK, villager, eyes, kind == GreetingMath.Gesture.BOW ? 8 : 4);
		}

		// In words too, for a player who hears them; without words the gesture says it all.
		SpeechLines.Family words = festive != null ? festive : switch (kind) {
			case BOW -> SpeechLines.GREET_BOW;
			case NOD -> SpeechLines.GREET_NOD;
			case COLD -> SpeechLines.GREET_COLD;
			case NONE -> null;
		};
		if (words != null) {
			Speech.sayTo(player, Speech.line(villager, Speech.pick(words, villager.getRandom())).overlay());
		}
	}

	/** A villager of a snowy or taiga village: one to ask a player in to warm up. */
	private static boolean snowy(Villager villager) {
		return villager.getVillagerData().type().is(VillagerType.SNOW) || villager.getVillagerData().type().is(VillagerType.TAIGA);
	}

	private static void sparkle(ServerLevel level, ServerPlayer player, ParticleOptions particle, Villager villager, double y, int count) {
		level.sendParticles(player, particle, false, false, villager.getX(), y, villager.getZ(), count, 0.3, 0.2, 0.3, 0.0);
	}

	private static void gesture(Villager villager, ServerLevel level, Gesture gesture) {
		int tick = (int) (level.getGameTime() - gesture.start());
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(gesture.player());
		if (tick < 0 || tick >= gesture.kind().ticks() || player == null || player.level() != level || !villager.isAlive()) {
			GESTURES.remove(villager);
			return;
		}

		Vec3 to = player.getEyePosition().subtract(villager.getEyePosition());
		Vec3 flat = new Vec3(to.x, 0.0, to.z);
		Vec3 ahead = flat.lengthSqr() < 1.0E-4 ? Vec3.ZERO : flat.normalize();
		switch (GreetingMath.look(gesture.kind(), tick)) {
			case EYES -> villager.getLookControl().setLookAt(player);
			// Half a block ahead, at its feet: the head bends low.
			case DOWN -> villager.getLookControl().setLookAt(villager.getX() + ahead.x * 0.5, villager.getY(), villager.getZ() + ahead.z * 0.5);
			// Its back to the player.
			case AWAY -> villager.getLookControl().setLookAt(villager.getX() - ahead.x * 4.0, villager.getEyeY(), villager.getZ() - ahead.z * 4.0);
		}
	}
}
