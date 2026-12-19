package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen;
import com.vvvlg.fairtrade.client.village.VillageTitle;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.RankMath;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.ledger.LedgerCatalog;
import com.vvvlg.fairtrade.ledger.RankView;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.village.Ranks;
import com.vvvlg.fairtrade.village.Villages;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * The rank of the demo's village: thirteen stores, but with a cleric locked up and a fletcher in a boat it is a village and
 * no more. Set free it is a market village at once; with more people and laws a town. When the people go it keeps its rank
 * for three days, then falls by one rank at a time, and the ledger tells all of it.
 */
public class VillageRankTest implements FabricClientGameTest {
	private static final BlockPos BELL = new BlockPos(0, 200, 0);
	private static final String VILLAGE = "fairtrade:village";
	private static final String MARKET = "fairtrade:market_village";
	private static final String TOWN = "fairtrade:town";
	/** The demo's thirteen and these make a town. */
	private static final int NEWCOMERS = 7;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("gamemode creative @a");
			server.runCommand("setblock 0 199 3 minecraft:stone");
			server.runCommand("tp @a 0.5 200 3.5 0 10");
			context.waitTicks(20);
			server.runCommand("execute as @p at @p run fairtrade demo force");
			server.runCommand("tp @a 1.5 200 2.5 180 10");
			context.runOnClient(mc -> VillageTitle.clear());

			// The first count waits until all of them are there, and the title waits for the count.
			context.waitTicks(40);
			server.runOnServer(s -> require(Ranks.name(s.overworld(), BELL) == null, "ranked before all of it was there: " + this.kept(s.overworld())));
			for (int waited = 0; waited < 500 && server.computeOnServer(s -> Ranks.name(s.overworld(), BELL) == null); waited += 10) {
				context.waitTicks(10);
			}

			this.expect(server, VILLAGE, "with two prisoners");
			for (int waited = 0; waited < 200 && context.computeOnClient(mc -> VillageTitle.shown() == null); waited += 2) {
				context.waitTicks(2);
			}

			String title = context.computeOnClient(mc -> VillageTitle.shown() == null ? "" : VillageTitle.shown().rank().getString());
			require(title.equals("Village"), "the title's rank is \"" + title + "\"");
			context.waitTicks(25);
			context.takeScreenshot("fairtrade_village_rank_title");
			this.ledger(context, server, "fairtrade_village_rank_ledger_prisoners");

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				RankView view = this.view(level);
				require(this.unmet(view).equals(List.of("PRISONERS")), "to the next rank it lacks " + this.unmet(view) + ": " + view);
				// Set free, or let go: here they leave.
				Union.villagersOf(level, BELL).stream().filter(Union::keptLocked).toList().forEach(Villager::discard);
				Ranks.count(level, BELL);
				require(this.rank(level).equals(MARKET), "with nobody locked up it is " + this.kept(level));
				require(Villages.title(level, BELL).getString().startsWith("Market village of "), "it is called " + Villages.title(level, BELL).getString());

				view = this.view(level);
				require(this.unmet(view).equals(List.of("ADULTS", "LAWS")), "to a town it lacks " + this.unmet(view) + ": " + view);
				this.newcomers(level);
				Laws.setVillageLaws(level, BELL, new VillageLaws(WorkSchedule.VANILLA, Optional.empty(), ""));
				Ranks.rallied(level, BELL);
				Ranks.count(level, BELL);
				require(this.rank(level).equals(MARKET), "a village that rallied today rose to " + this.kept(level));
			});
			this.ledger(context, server, "fairtrade_village_rank_ledger_town");

			// The rally is long ago: the day's own count makes it a town.
			server.runCommand("time add " + 7 * 24000);
			this.nextCount(context, server);
			this.expect(server, TOWN, "seven quiet days later");
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Ranks.rallied(level, BELL);
				Ranks.count(level, BELL);
				require(this.rank(level).equals(TOWN) && !Ranks.count(level, BELL).below(), "a rally took the rank from a town: " + this.kept(level));
				// Seven leave: three days to put it right, the fourth takes the rank.
				Union.villagersOf(level, BELL).stream().filter(villager -> villager.entityTags().contains("fairtrade_newcomer")).toList().forEach(Villager::discard);
			});
			int fallDays = ConfigManager.get().ranks.fallDays;
			for (int day = 1; day <= fallDays; day++) {
				server.runCommand("time add 24000");
				this.nextCount(context, server);
				this.expect(server, TOWN, "day " + day + " below its rank");
				int expected = day;
				server.runOnServer(s -> require(this.kept(s.overworld()).below() == expected, "day " + expected + " below: " + this.kept(s.overworld())));
			}

			this.ledger(context, server, "fairtrade_village_rank_ledger_below");
			server.runCommand("time add 24000");
			this.nextCount(context, server);
			this.expect(server, MARKET, "after its days below");
			server.runOnServer(s -> require(this.kept(s.overworld()).fell().equals(TOWN), "it forgot what it was: " + this.kept(s.overworld())));
			this.ledger(context, server, "fairtrade_village_rank_ledger_fell");

			// At night nothing changes; ranks off, nothing is told and nothing lost.
			server.runOnServer(s -> this.newcomers(s.overworld()));
			server.runCommand("time add 12000");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				RankMath.Standing before = this.kept(level);
				require(Ranks.count(level, BELL) != null && before.equals(this.kept(level)), "it changed at night: " + this.kept(level));
				FairTradeConfig.Ranks config = ConfigManager.get().ranks;
				config.enabled = false;
				try {
					require(Ranks.name(level, BELL) == null && Ranks.count(level, BELL) == null && before.equals(this.kept(level)), "ranks are off, yet " + this.kept(level));
					require(Villages.title(level, BELL).equals(Villages.name(level, BELL)), "ranks are off, yet it is " + Villages.title(level, BELL).getString());
				} finally {
					config.enabled = true;
				}
			});

			// By hand: the command names the file.
			server.runCommand("execute positioned 0 200 2 run fairtrade village rank set town");
			context.waitTicks(2);
			this.expect(server, TOWN, "by the command");
			server.runCommand("execute positioned 0 200 2 run fairtrade village rank set nonsense");
			context.waitTicks(2);
			this.expect(server, TOWN, "after a rank that doesn't exist");
		}
	}

	/** Waits until the village was counted today by itself. */
	private void nextCount(ClientGameTestContext context, TestServerContext server) {
		for (int waited = 0; waited < 400 && server.computeOnServer(s -> this.kept(s.overworld()).counted() != Days.today(s.overworld())); waited += 5) {
			context.waitTicks(5);
		}

		server.runOnServer(s -> require(this.kept(s.overworld()).counted() == Days.today(s.overworld()), "not counted today: " + this.kept(s.overworld())));
	}

	private void newcomers(ServerLevel level) {
		for (int i = 0; i < NEWCOMERS; i++) {
			Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
			villager.snapTo(BELL.getX() - 2.5 + i, BELL.getY(), BELL.getZ() + 7.5);
			villager.setNoAi(true);
			villager.addTag("fairtrade_newcomer");
			level.addFreshEntity(villager);
			villager.refreshBrain(level);
			villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
		}
	}

	private void ledger(ClientGameTestContext context, TestServerContext server, String screenshot) {
		server.runOnServer(s -> Platform.INSTANCE.send(player(s), LedgerCatalog.book(player(s), "village")));
		for (int waited = 0; waited < 200 && !context.computeOnClient(mc -> mc.gui.screen() instanceof LedgerBookScreen); waited += 2) {
			context.waitTicks(2);
		}

		context.runOnClient(mc -> ((LedgerBookScreen) mc.gui.screen()).openTab("village"));
		context.waitTicks(30);
		context.takeScreenshot(screenshot);
		context.setScreen(() -> null);
	}

	private void expect(TestServerContext server, String rank, String when) {
		server.runOnServer(s -> require(this.rank(s.overworld()).equals(rank), when + " it is " + this.kept(s.overworld())));
	}

	private RankView view(ServerLevel level) {
		RankView view = Ranks.view(level, BELL);
		require(view != null, "no rank to show");
		return view;
	}

	/** The kinds of what the next rank still asks for. */
	private List<String> unmet(RankView view) {
		List<String> unmet = new ArrayList<>();
		for (RankView.Line line : view.needs()) {
			if (!line.met()) {
				String key = ((net.minecraft.network.chat.contents.TranslatableContents) line.text().getContents()).getKey();
				unmet.add(key.substring(key.lastIndexOf('.') + 1).toUpperCase(java.util.Locale.ROOT));
			}
		}

		return unmet;
	}

	private RankMath.Standing kept(ServerLevel level) {
		require(Villages.kept(level, BELL) != null, "nothing is kept of the demo's village");
		return Villages.kept(level, BELL).rank();
	}

	private String rank(ServerLevel level) {
		return this.kept(level).rank();
	}
}
