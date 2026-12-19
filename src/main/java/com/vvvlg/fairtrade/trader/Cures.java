package com.vvvlg.fairtrade.trader;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.DataFormat;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.mixin.ZombieVillagerAccessor;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.union.Union;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;

/** A villager keeps a separate cure window for each healer, across both kinds of conversion. */
public final class Cures {
	private record Visit(long until, boolean repeated) {
		static final Codec<Visit> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.fieldOf("until").forGetter(Visit::until),
			Codec.BOOL.fieldOf("repeated").forGetter(Visit::repeated)
		).apply(i, Visit::new));
	}

	/**
	 * @param greedy the healers who have cured this villager again too soon: for good, only one cure's worth of its
	 *               gratitude counts for them (none in what was kept before this was)
	 */
	private record History(UUID villager, Map<UUID, Visit> visits, List<UUID> greedy) {
		static final Codec<History> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			UUIDUtil.CODEC.fieldOf("villager").forGetter(History::villager),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Visit.CODEC).fieldOf("visits").forGetter(History::visits),
			UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("greedy", List.of()).forGetter(History::greedy)
		).apply(i, (format, villager, visits, greedy) -> new History(villager, Map.copyOf(visits), List.copyOf(greedy))));
	}

	private static final Attachment<History> HISTORY = Platform.INSTANCE.attachment(FairTrade.id("cures"), History.CODEC);

	private Cures() {
	}

	public static void init() {
	}

	public static void converted(Mob from, Mob to) {
		if (!(to.level() instanceof ServerLevel level)) {
			return;
		}

		if (from instanceof Villager && to instanceof ZombieVillager) {
			HISTORY.set(to, HISTORY.get(from));
			return;
		}
		if (!(from instanceof ZombieVillager zombie) || !(to instanceof Villager villager)) {
			return;
		}

		History history = HISTORY.get(zombie);
		UUID healer = ((ZombieVillagerAccessor) zombie).fairtrade$healer();
		FairTradeConfig config = ConfigManager.get();
		if (healer == null || !config.enabled || config.pricing.repeatCureDays == 0) {
			HISTORY.set(villager, history);
			return;
		}

		long today = Days.today(level);
		long until = today + config.pricing.repeatCureDays;
		UUID identity = history == null ? villager.getUUID() : history.villager();
		Map<UUID, Visit> visits = history == null ? new HashMap<>() : new HashMap<>(history.visits());
		visits.values().removeIf(visit -> visit.until() <= today);
		boolean repeated = visits.containsKey(healer);
		visits.put(healer, new Visit(until, repeated));
		List<UUID> greedy = new ArrayList<>(history == null ? List.of() : history.greedy());
		if (repeated && !greedy.contains(healer)) {
			greedy.add(healer);
		}

		HISTORY.set(villager, new History(identity, Map.copyOf(visits), List.copyOf(greedy)));

		// A newly converted villager has no meeting point yet. Use the same search area as BellLink.
		if (repeated && Union.enabled() && config.rallies.repeatCurePoints > 0) {
			BlockPos bell = Markets.nearestBell(level, villager.blockPosition(), config.laws.bellSearchRadius);
			if (bell != null) {
				Union.repeatCure(level, bell, villager, identity, healer, until, config.rallies.repeatCurePoints);
			}
		}
	}

	/**
	 * The gratitude (minor positive gossip) the villager feels for this player that doesn't count for its prices: past
	 * {@code pricing.repeat_cure_gratitude}, for one who has cured it again too soon; 0 for anyone else.
	 */
	public static int stackedGratitude(Villager villager, UUID player) {
		History history = HISTORY.get(villager);
		FairTradeConfig config = ConfigManager.get();
		if (history == null || !history.greedy().contains(player) || !config.enabled || config.pricing.repeatCureDays == 0) {
			return 0;
		}

		int gratitude = villager.getGossips().getReputation(player, type -> type == GossipType.MINOR_POSITIVE);
		return Math.max(0, gratitude - config.pricing.repeatCureGratitude);
	}

	public static boolean penalized(Villager villager, UUID player) {
		History history = HISTORY.get(villager);
		if (history == null || !(villager.level() instanceof ServerLevel level)) {
			return false;
		}
		Visit visit = history.visits().get(player);
		return visit != null && visit.repeated() && Days.today(level) < visit.until()
			&& ConfigManager.get().enabled && ConfigManager.get().pricing.repeatCureDays > 0;
	}
}
