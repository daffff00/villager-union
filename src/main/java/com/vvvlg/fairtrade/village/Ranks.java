package com.vvvlg.fairtrade.village;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.RankMath;
import com.vvvlg.fairtrade.core.RankMath.Facts;
import com.vvvlg.fairtrade.core.RankMath.Need;
import com.vvvlg.fairtrade.core.RankMath.Rank;
import com.vvvlg.fairtrade.core.RankMath.Standing;
import com.vvvlg.fairtrade.core.VillageNameMath.Village;
import com.vvvlg.fairtrade.debug.ModProfiler;
import com.vvvlg.fairtrade.holiday.Fair;
import com.vvvlg.fairtrade.holiday.FairManager;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.ledger.RankView;
import com.vvvlg.fairtrade.market.BoardSignal;
import com.vvvlg.fairtrade.market.MarketBoard;
import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.shop.rule.ShopRuleManager;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

import org.jspecify.annotations.Nullable;

/**
 * The rank of a village: a hamlet, a village, a market village, a town (files of fairtrade/village_ranks, {@link
 * RankManager}). The village is counted once a day while a player is near, and whenever the ledger or the market board
 * is opened there: its grown-ups, their shops, its laws, its board, who is locked up, its last rally. The rules are
 * {@link RankMath}'s, the rank is kept with the village's name ({@link Villages}).
 */
public final class Ranks {
	/** Ticks between two looks of one villager at whether its village was counted today; the same beat as the names'. */
	private static final int CHECK_TICKS = 100;
	/** A village is counted once its villagers have been about for so long: just loaded, some of them aren't there yet. */
	private static final long SETTLE_TICKS = 200L;
	/** A rank changes only by day, 7:00 to 18:00: at night a cage with a bed in it looks like a bedroom. */
	private static final long DAY_FROM = 1000L;
	private static final long DAY_TO = 12000L;
	private static final long DAY = 24000L;
	/** Since when a village's villagers have been about. */
	private static final Map<GlobalPos, Sight> SIGHT = new HashMap<>();

	private record Sight(long since, long last) {
	}

	/**
	 * A village as it was just counted.
	 *
	 * @param place    the place of its rank on the ladder
	 * @param reached  the place of the rank it has earned
	 * @param unrest   it rallies or boycotts somebody: it doesn't rise
	 */
	public record Count(RankManager.Ladder ladder, Facts facts, Standing standing, int place, int reached, boolean unrest) {
		public Rank rank() {
			return this.ladder.ranks().get(this.place);
		}

		public boolean top() {
			return this.place + 1 >= this.ladder.size();
		}

		public boolean below() {
			return this.reached < this.place;
		}
	}

	private Ranks() {
	}

	public static boolean enabled() {
		return Villages.enabled() && ConfigManager.get().ranks.enabled && RankManager.INSTANCE.ladder().size() > 0;
	}

	// ---- The rank ----------------------------------------------------------------------------------------------------

	/** The rank the village of this bell has, as last counted, loaded or not; null with ranks off or before the first count. */
	public static @Nullable Rank of(ServerLevel level, BlockPos bell) {
		Village village = enabled() ? Villages.kept(level, bell) : null;
		return village != null ? RankManager.INSTANCE.ladder().byId(village.rank().rank()) : null;
	}

	/** What the village of this bell gets for its rank; nothing with the setting or ranks off. */
	public static RankMath.Perks perks(ServerLevel level, BlockPos bell) {
		Rank rank = ConfigManager.get().ranks.perks ? of(level, bell) : null;
		return rank != null ? rank.perks() : RankMath.Perks.NONE;
	}

	/** "Town"; null without a rank. */
	public static @Nullable Component name(ServerLevel level, BlockPos bell) {
		Rank rank = of(level, bell);
		return rank != null ? ServerText.tr(rank.name()) : null;
	}

	/** "Town of Old Alderbrook": a village's name with its rank, where it has one. */
	public static Component titled(ServerLevel level, BlockPos bell, Component name) {
		Component rank = name(level, bell);
		return rank != null ? ServerText.tr("fairtrade.village.titled", rank, name) : name;
	}

	// ---- Counting ----------------------------------------------------------------------------------------------------

	/** Now and then, for each villager that thinks: its village is counted once a day, with a player near. After {@link Villages#tick}. */
	public static void tick(Villager villager, ServerLevel level) {
		if ((level.getGameTime() + villager.getId()) % CHECK_TICKS != 0L || !enabled()) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		Village village = bell != null ? Villages.kept(level, bell) : null;
		if (village == null) {
			return;
		}

		GlobalPos at = GlobalPos.of(level.dimension(), bell);
		long now = level.getGameTime();
		Sight sight = SIGHT.get(at);
		// Nobody of it thought for a while: the village was out of sight.
		boolean goesOn = sight != null && now >= sight.last() && now - sight.last() <= 2L * CHECK_TICKS;
		SIGHT.put(at, new Sight(goesOn ? sight.since() : now, now));
		if (village.rank().counted() != Days.today(level) && (byDay(level) || village.rank().rank().isEmpty())
			&& settled(level, bell) && VillageTrust.wholeInSight(level, bell)) {
			count(level, bell);
		}
	}

	/** The village's villagers have been about long enough for all of them to be there. */
	private static boolean settled(ServerLevel level, BlockPos bell) {
		Sight sight = SIGHT.get(GlobalPos.of(level.dimension(), bell));
		return sight != null && level.getGameTime() - sight.since() >= SETTLE_TICKS;
	}

	private static boolean byDay(ServerLevel level) {
		long time = Math.floorMod(level.getOverworldClockTime(), DAY);
		return time >= DAY_FROM && time < DAY_TO;
	}

	/** Whether the village was counted at least once, or won't be: its rank needn't be waited for. */
	public static boolean known(ServerLevel level, BlockPos bell) {
		Village village = Villages.kept(level, bell);
		return !enabled() || village != null && !village.rank().rank().isEmpty();
	}

	/**
	 * Counts the village of this bell now and gives it the rank it has earned. A rank changes only by day, the first one
	 * waits for a village just loaded to be all there, and a rank is lost only with the whole village in sight. Null with
	 * ranks off, no bell there or nobody about yet.
	 */
	public static @Nullable Count count(ServerLevel level, BlockPos bell) {
		Village village = enabled() ? Villages.village(level, bell) : null;
		if (village == null) {
			return null;
		}

		long started = ModProfiler.start();
		try {
			RankManager.Ladder ladder = RankManager.INSTANCE.ladder();
			Standing before = village.rank();
			Facts facts = facts(level, bell, before);
			int held = ladder.ids().indexOf(before.rank());
			int reached = RankMath.reached(ladder.ranks(), held, facts);
			boolean unrest = Union.unrest(level, bell);
			boolean waits = held < 0 ? !settled(level, bell)
				: !byDay(level) || reached < held && !(settled(level, bell) && VillageTrust.wholeInSight(level, bell));
			Standing after = waits ? before : RankMath.counted(ladder.ids(), before, reached, unrest, Days.today(level), ConfigManager.get().ranks.fallDays);
			if (!after.equals(before)) {
				Villages.store(level, bell, village.ranked(after));
			}

			int place = ladder.ids().indexOf(after.rank());
			if (place < 0) {
				place = reached;
			} else if (place != held) {
				FairTrade.debug("The village at {} is now {} (was \"{}\"): {}", bell, after.rank(), before.rank(), facts);
				changed(level, bell, ladder, held, place);
			}

			// A village that was a town before the player was one of its own is their town too, once they are.
			if (after.counted() != before.counted() || place != held) {
				RankFeast.awards(level, bell, ladder.ranks(), place);
			}

			return new Count(ladder, facts, after, place, reached, unrest);
		} finally {
			ModProfiler.stop(ModProfiler.Section.RANKS, started);
		}
	}

	/** The first rank is nothing new: the village was this before anybody counted it. */
	private static void changed(ServerLevel level, BlockPos bell, RankManager.Ladder ladder, int held, int place) {
		if (held >= 0 && place > held) {
			RankFeast.rose(level, bell, ladder.ranks().get(place));
		} else if (place < held) {
			RankFeast.fell(level, bell, ladder.ranks().get(held), ladder.ranks().get(place));
		}
	}

	/** What the village has of all that ranks ask for. */
	private static Facts facts(ServerLevel level, BlockPos bell, Standing standing) {
		FairTradeConfig config = ConfigManager.get();
		int adults = 0;
		int prisoners = 0;
		List<RankMath.Shop> shops = new ArrayList<>();
		for (Villager villager : Union.villagersOf(level, bell)) {
			prisoners += Union.keptLocked(villager) ? 1 : 0;
			if (villager.isBaby()) {
				continue;
			}

			adults++;
			ShopEvaluation shop = MarketBoard.isTrader(villager) ? shop(villager, level) : null;
			if (shop != null && shop.tier() >= 1) {
				shops.add(new RankMath.Shop(ShopRuleManager.professionId(villager.getVillagerData().profession()).toString(), shop.tier()));
			}
		}

		// What this server has switched off is not asked for.
		boolean laws = !config.laws.enabled || Laws.villageLaws(level, bell) != null;
		boolean board = !config.features.marketBoard || FairTradeContent.marketBoard() == null
			|| BoardSignal.standsBy(level, bell, config.marketBoard.bellRadius);
		return new Facts(VillageTrust.grownUps(level, bell, adults), shops, laws, board, prisoners, standing.quietDays(Days.today(level)));
	}

	private static @Nullable ShopEvaluation shop(Villager villager, ServerLevel level) {
		GlobalPos site = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).orElse(null);
		return site != null && site.dimension().equals(level.dimension())
			? ShopRegistry.INSTANCE.get(level, site.pos(), villager.getVillagerData().profession(), false) : null;
	}

	/** The village rallied today: a rank that asks for quiet days counts them from now. */
	public static void rallied(ServerLevel level, BlockPos bell) {
		Village village = enabled() ? Villages.kept(level, bell) : null;
		if (village != null) {
			Villages.store(level, bell, village.ranked(village.rank().ralliedOn(Days.today(level))));
		}
	}

	/** Gives the village a rank by hand (a command), as if it had just risen or fallen to it. From tomorrow on it is counted as ever. */
	public static boolean give(ServerLevel level, BlockPos bell, String id) {
		Village village = enabled() ? Villages.village(level, bell) : null;
		RankManager.Ladder ladder = RankManager.INSTANCE.ladder();
		int place = ladder.ids().indexOf(id);
		if (village == null || place < 0) {
			return false;
		}

		int held = ladder.ids().indexOf(village.rank().rank());
		Villages.store(level, bell, village.ranked(village.rank().given(id, Days.today(level))));
		changed(level, bell, ladder, held, place);
		RankFeast.awards(level, bell, ladder.ranks(), place);
		return true;
	}

	public static void clear() {
		SIGHT.clear();
	}

	// ---- For the ledger ----------------------------------------------------------------------------------------------

	/** Counts the village and tells where it stands and what the next rank asks for, as the ledger shows it; null without a rank. */
	public static @Nullable RankView view(ServerLevel level, BlockPos bell) {
		Count count = count(level, bell);
		if (count == null) {
			return null;
		}

		Standing standing = count.standing();
		Component rank = ServerText.tr(count.rank().name());
		List<Component> notes = new ArrayList<>();
		if (count.below() && standing.below() > 0) {
			notes.add(ServerText.tr("fairtrade.village.rank.below", RankMath.daysLeft(standing, ConfigManager.get().ranks.fallDays)));
		} else if (count.reached() > count.place()) {
			notes.add(ServerText.tr(count.unrest() ? "fairtrade.village.rank.unrest" : "fairtrade.village.rank.by_day"));
		}

		Rank fell = count.ladder().byId(standing.fell());
		if (fell != null) {
			notes.add(ServerText.tr("fairtrade.village.rank.fell", ServerText.tr(fell.name()), Math.max(0L, Days.today(level) - standing.since())));
		}

		if (count.below()) {
			return new RankView(rank, notes, ServerText.tr("fairtrade.village.rank.stay", rank),
				lines(RankMath.missing(count.ladder().ranks(), count.place(), count.place(), count.facts())), Component.empty(), List.of());
		}

		if (count.top()) {
			return new RankView(rank, notes, ServerText.tr("fairtrade.village.rank.top"), List.of(),
				ServerText.tr("fairtrade.village.rank.gives"), gives(count.rank().perks(), RankMath.Perks.NONE));
		}

		Rank next = count.ladder().ranks().get(count.place() + 1);
		return new RankView(rank, notes, ServerText.tr("fairtrade.village.rank.next", ServerText.tr(next.name())), lines(RankMath.needs(next, count.facts())),
			ServerText.tr("fairtrade.village.rank.will_give", ServerText.tr(next.name())), gives(next.perks(), count.rank().perks()));
	}

	/** What a rank gives that another doesn't, as far as it is switched on here. */
	private static List<Component> gives(RankMath.Perks perks, RankMath.Perks than) {
		FairTradeConfig config = ConfigManager.get();
		List<Component> gives = new ArrayList<>();
		if (!config.ranks.perks) {
			return gives;
		}

		if (config.calendar.enabled && config.calendar.marketEvery > 0) {
			if (perks.traderEvery() > 0 && perks.traderEvery() != than.traderEvery()) {
				gives.add(ServerText.tr("fairtrade.village.rank.perk.trader_every", perks.traderEvery()));
			} else if (perks.traderChance() > than.traderChance()) {
				gives.add(ServerText.tr("fairtrade.village.rank.perk.trader_chance"));
			}
		}

		if (perks.villageFir() && !than.villageFir() && config.holidays.enabled && config.holidays.villageFir) {
			gives.add(ServerText.tr("fairtrade.village.rank.perk.village_fir"));
		}

		Fair fair = config.ranks.fair && config.calendar.enabled && !perks.fair().equals(than.fair()) ? FairManager.INSTANCE.byId(perks.fair()) : null;
		if (fair != null) {
			gives.add(ServerText.tr("fairtrade.village.rank.perk.fair", ServerText.tr(fair.name())));
		}

		return gives;
	}

	private static List<RankView.Line> lines(List<Need> needs) {
		return needs.stream().map(need -> new RankView.Line(need.met(), line(need))).toList();
	}

	/** "Grown-ups: 14 of 20". */
	public static Component line(Need need) {
		String key = "fairtrade.village.rank.need." + need.kind().name().toLowerCase(Locale.ROOT);
		return switch (need.kind()) {
			case ADULTS, QUIET_DAYS -> ServerText.tr(key, need.have(), need.want());
			case PROFESSIONS, SHOPS -> ServerText.tr(key, need.have(), need.want(), ServerText.tr("fairtrade.tier." + need.tier()));
			case PROFESSION -> ServerText.tr(key, profession(need.profession()));
			case LAWS, BOARD -> ServerText.tr(key);
			case PRISONERS -> need.want() == 0 ? ServerText.tr(key, need.have()) : ServerText.tr(key + ".some", need.have(), need.want());
		};
	}

	private static Component profession(String id) {
		Identifier key = Identifier.tryParse(id);
		if (key == null || !BuiltInRegistries.VILLAGER_PROFESSION.containsKey(key)) {
			return Component.literal(id);
		}

		Holder<VillagerProfession> profession = BuiltInRegistries.VILLAGER_PROFESSION.wrapAsHolder(BuiltInRegistries.VILLAGER_PROFESSION.getValue(key));
		return profession.value().name();
	}
}
