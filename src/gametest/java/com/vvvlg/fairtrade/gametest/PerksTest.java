package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.trust.Perks;
import com.vvvlg.fairtrade.trust.VillageTrust;

import java.util.List;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * What a step gives, step by step: a stranger gets nothing; a regular pays less for special orders; one of us gets
 * them faster, and the village's golem comes from afar for a monster after them; the keeper is told where in the
 * village the same is sold cheaper (once, then not again at once).
 */
public class PerksTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 7600);
	private static final BlockPos BELL = CENTER.offset(0, 0, -15);
	private static final BlockPos DEAR = CENTER.offset(-6, 0, -17);
	private static final BlockPos CHEAP = CENTER.offset(6, 0, -17);
	/** Where the player stands, and the golem: 24 blocks apart, out of the golem's own sight of monsters. */
	private static final BlockPos STAND = CENTER.offset(8, 0, 8);
	private static final BlockPos GOLEM = CENTER.offset(-16, 0, 8);
	private static final int GOLEM_WAIT = 300;

	private UUID dear;
	private UUID cheap;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("gamemode creative @a");
			server.runCommand("tp @a " + (STAND.getX() + 0.5) + " 200 " + (STAND.getZ() + 0.5));
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 20, true);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(DEAR, Blocks.LECTERN.defaultBlockState());
				level.setBlockAndUpdate(CHEAP, Blocks.LECTERN.defaultBlockState());
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				this.dear = this.librarian(s.overworld(), DEAR, 10).getUUID();
				this.cheap = this.librarian(s.overworld(), CHEAP, 7).getUUID();
			});
			context.waitTicks(5);

			FairTradeConfig config = ConfigManager.get();
			this.stranger(server);
			this.step(server, config.trust.regularAt);
			server.runOnServer(s -> {
				require(Perks.orderPrice(this.villager(s, this.dear), s.overworld(), player(s)) < 1.0, "a regular pays the full price for an order");
				require(Perks.orderTime(this.villager(s, this.dear), s.overworld(), player(s)) == 1.0, "a regular gets orders faster");
			});
			this.step(server, config.trust.oneOfUsAt);
			server.runOnServer(s -> require(Perks.orderTime(this.villager(s, this.dear), s.overworld(), player(s)) < 1.0,
				"one of us doesn't get orders faster"));
			this.golem(context, server);
			this.step(server, config.trust.keeperAt);
			this.tip(server);
		}
	}

	/** A librarian at its lectern that sells a bookshelf for the given emeralds, and nothing else. */
	private Villager librarian(ServerLevel level, BlockPos lectern, int price) {
		Villager villager = Arena.spawnVillager(level, lectern.getX() + 0.5, lectern.getY(), lectern.getZ() + 1.5, VillagerProfession.LIBRARIAN,
			lectern, PoiTypes.LIBRARIAN, true);
		villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
		villager.getOffers().clear();
		villager.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, price), new ItemStack(Items.BOOKSHELF), 12, 1, 0.05F));
		return villager;
	}

	private void stranger(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Villager villager = this.villager(s, this.dear);
			require(Perks.orderPrice(villager, level, player(s)) == 1.0 && Perks.orderTime(villager, level, player(s)) == 1.0,
				"a stranger got a perk on orders");
			require(Perks.tipFor(villager, level, player(s)) == null, "a stranger got a tip");
			require(!Perks.defend(level, player(s), ConfigManager.get().perks), "the golem defends a stranger");
		});
	}

	private void step(TestServerContext server, double trust) {
		server.runOnServer(s -> {
			VillageTrust.View view = VillageTrust.grant(s.overworld(), BELL, player(s), trust);
			require(view != null && view.trust() >= trust, "grant didn't raise the trust: " + view);
		});
	}

	/** A husk goes for the player; the golem 24 blocks off comes and goes for it. */
	private void golem(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode survival @a");
		server.runCommand("effect give @a resistance 60 4 true");
		server.runCommand("tp @a " + (STAND.getX() + 0.5) + " 200 " + (STAND.getZ() + 0.5));
		server.runCommand("summon iron_golem " + (GOLEM.getX() + 0.5) + " 200 " + (GOLEM.getZ() + 0.5));
		server.runCommand("summon husk " + (STAND.getX() + 3.5) + " 200 " + (STAND.getZ() + 0.5));
		context.waitTicks(2);
		try {
			for (int waited = 0; ; waited += 20) {
				boolean done = server.computeOnServer(s -> {
					ServerLevel level = s.overworld();
					List<Mob> husks = level.getEntitiesOfClass(Mob.class, new AABB(CENTER).inflate(24), mob -> mob.getType().toString().contains("husk"));
					IronGolem golem = level.getEntitiesOfClass(IronGolem.class, new AABB(CENTER).inflate(24)).getFirst();
					if (husks.isEmpty() || !husks.getFirst().isAlive()) {
						return true;
					}

					Mob husk = husks.getFirst();
					husk.setTarget(player(s));
					return golem.getTarget() == husk && golem.distanceTo(husk) < 4.0;
				});
				if (done) {
					break;
				}

				require(waited < GOLEM_WAIT, "the golem didn't come for the husk after the player, one of us");
				context.waitTicks(20);
			}
		} finally {
			server.runCommand("kill @e[type=husk]");
			server.runCommand("kill @e[type=iron_golem]");
			server.runCommand("gamemode creative @a");
		}
	}

	/** The keeper hears that the other librarian sells the bookshelf cheaper; not again at once. */
	private void tip(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			Perks.Tip tip = Perks.tipFor(this.villager(s, this.dear), level, player);
			require(tip != null, "the keeper got no tip");
			require(tip.seller().getUUID().equals(this.cheap) && tip.price() == 7 && tip.here() == 10 && tip.item().is(Items.BOOKSHELF),
				"the tip was " + tip);
			require(Perks.tipFor(this.villager(s, this.dear), level, player) == null, "the same tip again at once");
			require(Perks.tipFor(this.villager(s, this.cheap), level, player) == null, "a tip at the cheapest seller");
		});
	}

	private Villager villager(MinecraftServer server, UUID id) {
		return Arena.villager(server, id);
	}
}
