package com.vvvlg.fairtrade.village;

import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.RankMath.Rank;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.holiday.Holiday;
import com.vvvlg.fairtrade.holiday.Rockets;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.union.Union;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.Vec3;

/**
 * A village's rank has changed. Risen, it celebrates: the bell rings three times, fireworks go up over it, the villagers
 * are glad and players near read what the village is now. Fallen, only a quiet line. The village's own near it get the
 * advancement of its rank.
 */
public final class RankFeast {
	/** Players this close to the bell read the news. */
	private static final double NEWS_RADIUS = 48.0;
	private static final int PEALS = 3;
	private static final int PEAL_TICKS = 16;
	private static final int ROCKETS = 4;
	/** The bells still ringing. */
	private static final List<Peal> RINGING = new ArrayList<>();

	private record Peal(GlobalPos bell, int left, long next) {
	}

	private RankFeast() {
	}

	/** The village has risen to this rank. */
	static void rose(ServerLevel level, BlockPos bell, Rank rank) {
		RINGING.removeIf(peal -> peal.bell().equals(GlobalPos.of(level.dimension(), bell)));
		RINGING.add(new Peal(GlobalPos.of(level.dimension(), bell.immutable()), PEALS, level.getGameTime()));
		if (ConfigManager.get().ranks.fireworks) {
			Rockets.launch(level, bell, Holiday.FESTIVE, ROCKETS);
		}

		for (Villager villager : Union.villagersOf(level, bell)) {
			if (!villager.isSleeping()) {
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getEyeY() + 0.3, villager.getZ(), 5, 0.3, 0.2, 0.3, 0.0);
			}
		}

		Component line = ServerText.tr("fairtrade.village.rank.rose", Villages.called(level, bell), ServerText.tr(rank.name())).withStyle(ChatFormatting.GOLD);
		for (ServerPlayer player : near(level, bell)) {
			player.sendSystemMessage(line);
			if (ConfigManager.get().villages.announce) {
				Arrivals.greet(player, level, bell);
			}
		}
	}

	/** The village has fallen from this rank to that one. */
	static void fell(ServerLevel level, BlockPos bell, Rank from, Rank to) {
		Component line = ServerText.tr("fairtrade.village.rank.went_down", Villages.called(level, bell), ServerText.tr(to.name())).withStyle(ChatFormatting.GRAY);
		for (ServerPlayer player : near(level, bell)) {
			player.sendSystemMessage(line);
			if (own(level, bell, player)) {
				award(player, from.fallAdvancement());
			}
		}
	}

	/** The village's own near it get the advancements of its rank and of those below. */
	static void awards(ServerLevel level, BlockPos bell, List<Rank> ranks, int place) {
		for (ServerPlayer player : near(level, bell)) {
			if (own(level, bell, player)) {
				for (int i = 0; i <= place; i++) {
					award(player, ranks.get(i).advancement());
				}
			}
		}
	}

	private static void award(ServerPlayer player, String advancement) {
		Identifier id = advancement.isEmpty() ? null : Identifier.tryParse(advancement);
		if (id != null) {
			FairTradeAdvancements.award(player, id);
		}
	}

	/** One of the village's own or more; with trust off, everyone is. */
	private static boolean own(ServerLevel level, BlockPos bell, ServerPlayer player) {
		VillageTrust.View view = VillageTrust.enabled() ? VillageTrust.view(level, bell, player) : null;
		return !VillageTrust.enabled() || view != null && view.step().ordinal() >= TrustMath.Step.ONE_OF_US.ordinal();
	}

	private static List<ServerPlayer> near(ServerLevel level, BlockPos bell) {
		Vec3 center = Vec3.atCenterOf(bell);
		return level.players().stream().filter(player -> !player.isSpectator() && player.position().closerThan(center, NEWS_RADIUS)).toList();
	}

	/** Every tick: the bells ring on. Only the sound: a real ring would send the villagers hiding as from a raid. */
	public static void serverTick(MinecraftServer server) {
		if (RINGING.isEmpty()) {
			return;
		}

		List<Peal> on = new ArrayList<>();
		for (Iterator<Peal> peals = RINGING.iterator(); peals.hasNext(); ) {
			Peal peal = peals.next();
			ServerLevel level = server.getLevel(peal.bell().dimension());
			if (level == null) {
				peals.remove();
				continue;
			}

			long now = level.getGameTime();
			if (now < peal.next()) {
				continue;
			}

			peals.remove();
			level.playSound(null, peal.bell().pos(), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0F, 1.0F + 0.1F * (PEALS - peal.left()));
			if (peal.left() > 1) {
				on.add(new Peal(peal.bell(), peal.left() - 1, now + PEAL_TICKS));
			}
		}

		RINGING.addAll(on);
	}

	public static void clear() {
		RINGING.clear();
	}
}
