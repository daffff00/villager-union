package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.ElderMath;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.holiday.Holiday;
import com.vvvlg.fairtrade.holiday.HolidayGifts;
import com.vvvlg.fairtrade.holiday.Holidays;
import com.vvvlg.fairtrade.trust.Elders;
import com.vvvlg.fairtrade.trust.Greetings;
import com.vvvlg.fairtrade.trust.VillageTrust;

import java.time.MonthDay;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * The holiday's gift: none for a stranger; for an acquaintance the elder hands it on greeting, another villager doesn't;
 * once a holiday; it unwraps into the loot table of the player's step (every step's table gives something, the
 * keeper's an enchanted book); none with gifts off; a regular gets the regular's table.
 */
public class HolidayGiftTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 9600);
	private static final BlockPos BELL = CENTER.offset(0, 0, 4);
	private static final BlockPos LECTERN = CENTER.offset(-2, 0, -2);
	private static final BlockPos COMPOSTER = CENTER.offset(3, 0, -2);
	/** Long enough for the elder to look out for players (once a second) and greet. */
	private static final int WAIT = 100;

	private UUID elderId;
	private UUID farmerId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0.5 200 9603.5 180 0");
			server.runCommand("gamemode survival @a");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 8, true);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
				level.setBlockAndUpdate(COMPOSTER, Blocks.COMPOSTER.defaultBlockState());
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				// The librarian of level 3 is the elder; with its brain on, it greets in its own tick.
				Villager elder = Arena.spawnVillager(level, LECTERN.getX() + 0.5, LECTERN.getY(), LECTERN.getZ() + 1.5, VillagerProfession.LIBRARIAN,
					LECTERN, PoiTypes.LIBRARIAN, false);
				elder.setVillagerData(elder.getVillagerData().withLevel(3));
				elder.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				Villager farmer = Arena.spawnVillager(level, COMPOSTER.getX() + 0.5, COMPOSTER.getY(), COMPOSTER.getZ() + 1.5, VillagerProfession.FARMER,
					COMPOSTER, PoiTypes.FARMER, true);
				farmer.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				this.elderId = elder.getUUID();
				this.farmerId = farmer.getUUID();
			});
			server.runCommand("tp @a 0.5 200 9603.5 180 0");
			context.waitTicks(5);

			FairTradeConfig config = ConfigManager.get();
			double radius = config.greetings.radius;
			config.greetings.radius = 24.0;
			server.runOnServer(s -> Holidays.setTestDate(MonthDay.of(12, 24)));
			try {
				this.gifts(context, server, config);
			} finally {
				config.greetings.radius = radius;
				config.holidays.gifts = true;
				server.runOnServer(s -> {
					Holidays.setTestDate(null);
					HolidayGifts.forget(s);
				});
			}
		}
	}

	private void gifts(ClientGameTestContext context, TestServerContext server, FairTradeConfig config) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			player.getInventory().clearContent();
			ElderMath.Elder elder = Elders.update(level, BELL);
			require(elder != null && elder.id().equals(this.elderId), "the elder isn't the librarian: " + elder);
			require(Holidays.active() != null, "no holiday on December 24");
			require(!HolidayGifts.greeted(this.elder(s), level, BELL, player), "a stranger got a gift");

			VillageTrust.View view = VillageTrust.grant(level, BELL, player, config.trust.acquaintanceAt);
			require(view != null && view.step() == TrustMath.Step.ACQUAINTANCE, "not an acquaintance: " + view);
			require(!HolidayGifts.hands(this.farmer(s), level, BELL), "a villager that isn't the elder hands the gifts");
			require(!HolidayGifts.greeted(this.farmer(s), level, BELL, player), "a villager that isn't the elder gave a gift");
			require(gifts(player) == 0, "a gift came before the elder's greeting");
			Greetings.forget(this.elder(s));
		});

		// The elder's own greeting hands it over.
		for (int waited = 0; waited < WAIT && server.computeOnServer(s -> gifts(player(s))) == 0; waited += 2) {
			context.waitTicks(2);
		}

		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			Villager elder = this.elder(s);
			BlockPos bell = com.vvvlg.fairtrade.laws.Laws.bellOf(elder, level);
			require(gifts(player) == 1, "the elder's greeting gave " + gifts(player) + " gifts, expected 1 (gesture " + Greetings.current(elder)
				+ ", bell " + bell + ", choice " + (bell != null ? Greetings.choose(elder, level, bell, player) : null) + ", hands "
				+ HolidayGifts.hands(elder, level, BELL) + ", table " + HolidayGifts.table(level, BELL, player) + ", received "
				+ HolidayGifts.received(level, BELL, player.getUUID()) + ", sees " + elder.hasLineOfSight(player) + ", distance "
				+ Math.sqrt(elder.distanceToSqr(player)) + ", sleeping " + elder.isSleeping() + ", activity " + elder.getBrain().getActiveNonCoreActivity() + ")");
			require(HolidayGifts.received(level, BELL, player.getUUID()), "the gift isn't kept as received");
			// Each village gives its own: another village's gift is still to come.
			require(!HolidayGifts.received(level, BELL.offset(200, 0, 0), player.getUUID()), "a gift in one village counts as every village's");
			require(!HolidayGifts.greeted(this.elder(s), level, BELL, player), "a second gift the same holiday");

			ItemStack gift = ItemStack.EMPTY;
			for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
				if (HolidayGifts.isGift(player.getInventory().getItem(slot))) {
					gift = player.getInventory().getItem(slot).copy();
					player.getInventory().setItem(slot, ItemStack.EMPTY);
				}
			}

			player.setItemInHand(InteractionHand.MAIN_HAND, gift);
		});
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_holiday_gift");

		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			InteractionResult result = HolidayGifts.onUseItem(player, level, InteractionHand.MAIN_HAND);
			require(result == InteractionResult.SUCCESS, "unwrapping answered " + result);
			// What was inside may take the hand's slot: no gift is left anywhere.
			require(!HolidayGifts.isGift(player.getMainHandItem()) && gifts(player) == 0, "the gift is still there after unwrapping");
			require(player.getInventory().countItem(Items.COOKIE) > 0 && player.getInventory().countItem(Items.BREAD) > 0,
				"an acquaintance's gift has no cookies and bread");

			// Every step's table gives something; the keeper's an enchanted book.
			Holiday holiday = Holidays.active();
			require(holiday != null && holiday.gifts().size() == 4, "the New Year has no gift for every step: " + holiday);
			for (Map.Entry<TrustMath.Step, Identifier> entry : holiday.gifts().entrySet()) {
				List<ItemStack> inside = HolidayGifts.unwrap(level, player, HolidayGifts.item(holiday, entry.getValue(), 7, Component.literal("Elder"), level, BELL));
				require(!inside.isEmpty(), "the " + entry.getKey().key() + " gift is empty: " + entry.getValue());
				if (entry.getKey() == TrustMath.Step.KEEPER) {
					require(inside.stream().anyMatch(stack -> stack.is(Items.ENCHANTED_BOOK)), "the keeper's gift has no enchanted book: " + inside);
				}
			}

			// A regular gets the regular's table.
			VillageTrust.grant(level, BELL, player, config.trust.regularAt);
			Identifier table = HolidayGifts.table(level, BELL, player);
			require(table != null && table.getPath().endsWith("/regular"), "a regular's gift is " + table);

			// Forgotten, the elder gives again; with gifts off, not.
			HolidayGifts.forget(s);
			config.holidays.gifts = false;
			require(!HolidayGifts.greeted(this.elder(s), level, BELL, player), "a gift with gifts off");
			config.holidays.gifts = true;
			require(HolidayGifts.greeted(this.elder(s), level, BELL, player), "no gift after the debug command forgot who got one");
		});
	}

	private static int gifts(ServerPlayer player) {
		int count = 0;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			if (HolidayGifts.isGift(player.getInventory().getItem(slot))) {
				count++;
			}
		}

		return count;
	}

	private Villager elder(MinecraftServer server) {
		return Arena.villager(server, this.elderId);
	}

	private Villager farmer(MinecraftServer server) {
		return Arena.villager(server, this.farmerId);
	}
}
