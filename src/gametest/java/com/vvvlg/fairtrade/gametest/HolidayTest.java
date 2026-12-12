package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.client.HolidayHats;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.GreetingMath.Gesture;
import com.vvvlg.fairtrade.holiday.Holiday;
import com.vvvlg.fairtrade.holiday.HolidayManager;
import com.vvvlg.fairtrade.holiday.Holidays;
import com.vvvlg.fairtrade.network.TraderStatusPayload;
import com.vvvlg.fairtrade.trader.TradeController;
import com.vvvlg.fairtrade.trust.Greetings;

import java.time.MonthDay;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * The New Year from the mod's datapack: it is on from December 20 to January 7 and not in June; every villager's
 * price is 10% lower; a stranger is greeted with a nod; at noon the village bell rings and fireworks go up; holidays
 * off in the settings: nothing of it.
 */
public class HolidayTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 8800);
	private static final BlockPos BELL = CENTER.offset(0, 0, 4);
	private static final BlockPos STATION = CENTER.offset(0, 0, -2);
	private static final MonthDay CHRISTMAS = MonthDay.of(12, 24);
	private static final MonthDay SUMMER = MonthDay.of(6, 15);
	/** Long enough for a villager to look out for players (once a second) and start a gesture, or the bell to ring. */
	private static final int WAIT = 80;

	private UUID villagerId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0.5 200 8803.5 180 -30");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 8, true);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(STATION, Blocks.LECTERN.defaultBlockState());
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Villager villager = Arena.spawnVillager(level, STATION.getX() + 0.5, STATION.getY(), STATION.getZ() + 1.5, VillagerProfession.LIBRARIAN,
					STATION, PoiTypes.LIBRARIAN, false);
				villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				this.villagerId = villager.getUUID();
			});
			server.runCommand("tp @a 0.5 200 8803.5 180 -30");
			context.waitTicks(5);

			FairTradeConfig config = ConfigManager.get();
			double radius = config.greetings.radius;
			config.greetings.radius = 24.0;
			try {
				this.holiday(context, server, config);
			} finally {
				config.greetings.radius = radius;
				config.holidays.enabled = true;
				server.runOnServer(s -> Holidays.setTestDate(null));
			}
		}
	}

	private void holiday(ClientGameTestContext context, TestServerContext server, FairTradeConfig config) {
		server.runOnServer(s -> {
			require(HolidayManager.INSTANCE.all().stream().anyMatch(entry -> entry.id().equals(FairTrade.id("new_year"))),
				"the New Year isn't loaded: " + HolidayManager.INSTANCE.all());
			for (MonthDay day : new MonthDay[] {MonthDay.of(12, 20), CHRISTMAS, MonthDay.of(1, 1), MonthDay.of(1, 7)}) {
				Holidays.setTestDate(day);
				require(Holidays.active() != null, "no holiday on " + day);
			}

			for (MonthDay day : new MonthDay[] {MonthDay.of(12, 19), MonthDay.of(1, 8), SUMMER}) {
				Holidays.setTestDate(day);
				require(Holidays.active() == null, "a holiday on " + day + ": " + Holidays.activeEntry());
			}

			// The same villager, the same moment: only the date differs.
			ServerLevel level = s.overworld();
			Villager villager = this.villager(s);
			double usual = TradeController.wellbeingMultiplier(villager, level, ConfigManager.get().laws);
			Holidays.setTestDate(CHRISTMAS);
			double festive = TradeController.wellbeingMultiplier(villager, level, ConfigManager.get().laws);
			require(Math.abs(festive / usual - 0.9) < 1e-9, "the holiday price is " + festive + " against " + usual + ", expected 10% off");
			require(Holidays.discounting(), "the holiday doesn't discount");
		});

		// A stranger is greeted on a holiday, with a nod.
		server.runOnServer(s -> Greetings.forget(this.villager(s)));
		this.awaitGesture(context, server, Gesture.NOD, "a stranger on a holiday");
		context.waitTicks(Gesture.NOD.ticks() + 5);

		// Villagers wear the holiday's hat, on the client only.
		this.awaitHat(context, true);
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			require(villager.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "the hat was put on the villager itself");
			villager.snapTo(0.5, 200, 8801.0, 0.0F, 0.0F);
		});
		server.runCommand("tp @a 0.5 200 8803.5 180 15");
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_holiday_hat");
		this.lineup(context, server, config);

		// At noon the bell rings and fireworks go up over it.
		server.runCommand("time set noon");
		boolean rockets = false;
		for (int waited = 0; waited < WAIT && !rockets; waited += 2) {
			context.waitTicks(2);
			rockets = server.computeOnServer(s -> !s.overworld().getEntitiesOfClass(FireworkRocketEntity.class, new AABB(BELL).inflate(16.0, 48.0, 16.0)).isEmpty());
		}

		require(rockets, "no fireworks over the bell at noon");
		context.waitTicks(20);
		context.takeScreenshot("fairtrade_holiday_fireworks");

		// The bell rings once a day: rung, it waits for tomorrow.
		context.waitTicks(60);
		boolean again = server.computeOnServer(s -> !s.overworld().getEntitiesOfClass(FireworkRocketEntity.class, new AABB(BELL).inflate(16.0, 48.0, 16.0)).isEmpty());
		require(!again, "the bell rang for the holiday a second time the same day");

		// Under a roof no rocket goes up.
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (int x = -6; x <= 6; x++) {
				for (int z = -6; z <= 6; z++) {
					level.setBlockAndUpdate(BELL.offset(x, 5, z), Blocks.OAK_PLANKS.defaultBlockState());
				}
			}

			Holiday holiday = Holidays.active();
			require(holiday != null, "the holiday is gone");
			int launched = Holidays.celebrate(level, BELL, holiday);
			require(launched == 0, launched + " rockets went up under a roof");
		});

		// Off in the settings: no discount, no holiday.
		config.holidays.enabled = false;
		server.runOnServer(s -> {
			require(Holidays.active() == null && !Holidays.discounting(), "holidays off, but one is on");
			require(TraderStatusPayload.HOLIDAY != TraderStatusPayload.VILLAGE_HOUSE, "the holiday's bit is taken");
		});
		this.awaitHat(context, false);
		config.holidays.enabled = true;
	}

	/**
	 * Under the holiday's hat nothing a villager wears above the eyebrows sticks out, whatever its profession or type: its
	 * textures are trimmed (hat, brim, a hood or a mask painted on the forehead), glasses, a monocle and an eye patch stay;
	 * a child loses its own hat whole. With the hats off in the settings all is back. Screenshots of a row of villagers
	 * both ways: farmer, fisherman, shepherd, armorer, librarian, fletcher, weaponsmith, cartographer, a swamp, a desert
	 * and a snowy villager, a snowy child.
	 */
	private void lineup(ClientGameTestContext context, TestServerContext server, FairTradeConfig config) {
		UUID[] row = new UUID[LINEUP.length];
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Arena.build(level, LINEUP_CENTER, 12, false);
			for (int i = 0; i < LINEUP.length; i++) {
				Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
				require(villager != null, "villager not created");
				villager.snapTo(LINEUP_CENTER.getX() + 0.5 + (i - (LINEUP.length - 1) / 2.0) * 1.5, LINEUP_CENTER.getY(), LINEUP_CENTER.getZ() + 0.5, 0.0F, 0.0F);
				villager.setYHeadRot(0.0F);
				villager.setVillagerData(villager.getVillagerData().withType(level.registryAccess(), LINEUP[i].type())
					.withProfession(level.registryAccess(), LINEUP[i].profession()).withLevel(2));
				villager.setVillagerXp(1);
				villager.setNoAi(true);
				if (LINEUP[i].baby()) {
					villager.setAge(-24000);
				}

				level.addFreshEntity(villager);
				row[i] = villager.getUUID();
			}
		});
		// The crosshair on the floor before the row, so Jade shows nothing.
		server.runCommand("tp @a " + (LINEUP_CENTER.getX() + 0.5) + " " + LINEUP_CENTER.getY() + " " + (LINEUP_CENTER.getZ() + 10.5) + " 180 15");
		context.waitTicks(20);

		// The trimmed textures, pixel by pixel (x, y on a 64-wide texture; the hat's front is at 40..48, 8..18, the head's at
		// 8..16, 8..18, its top at 8..16, 0..8): what is worn above the eyebrows is gone, what is at the eyes stays.
		String misread = context.computeOnClient(client -> {
			StringBuilder wrong = new StringBuilder();
			this.requirePixel(client, "profession/librarian", 44, 4, false, "the hat's top", wrong);
			this.requirePixel(client, "profession/librarian", 41, 15, true, "the glasses", wrong);
			this.requirePixel(client, "profession/cartographer", 46, 14, true, "the monocle", wrong);
			this.requirePixel(client, "profession/armorer", 12, 10, true, "the mask on the forehead", wrong);
			this.requirePixel(client, "profession/butcher", 32, 10, true, "the band", wrong);
			this.requirePixel(client, "profession/farmer", 33, 9, false, "the straw hat", wrong);
			this.requirePixel(client, "profession/fletcher", 12, 4, false, "the hood on the top of the head", wrong);
			this.requirePixel(client, "profession/fletcher", 12, 10, false, "the hood on the forehead", wrong);
			this.requirePixel(client, "type/desert", 12, 10, false, "the head wrap", wrong);
			this.requirePixel(client, "type/desert", 10, 13, false, "the head wrap's lower edge", wrong);
			this.requirePixel(client, "type/desert", 33, 13, false, "the fringe of the head wrap", wrong);
			this.requirePixel(client, "type/snow", 35, 14, false, "the ear flap", wrong);
			this.requirePixel(client, "type/swamp", 2, 10, false, "the hood on the side of the head", wrong);
			this.requirePixel(client, "profession/cleric", 32, 16, true, "the collar", wrong);
			this.requirePixel(client, "type/taiga", 33, 17, true, "the scarf", wrong);
			for (String bare : new String[] {"profession/weaponsmith", "type/plains"}) {
				Identifier texture = Identifier.withDefaultNamespace("textures/entity/villager/" + bare + ".png");
				if (!HolidayHats.festive(texture).equals(texture)) {
					wrong.append(bare).append(" was trimmed, with nothing above the eyebrows; ");
				}
			}

			return wrong.toString();
		});
		require(misread.isEmpty(), "trimmed wrong: " + misread);

		this.requireOwnHats(context, row, true, "on a holiday");
		context.takeScreenshot("fairtrade_holiday_hats_row");

		config.client.holidayHats = false;
		try {
			context.waitTicks(2);
			this.requireOwnHats(context, row, false, "with the holiday's hats off");
			context.takeScreenshot("fairtrade_holiday_hats_off");
		} finally {
			config.client.holidayHats = true;
		}

		server.runOnServer(s -> {
			for (UUID id : row) {
				Arena.villager(s, id).discard();
			}
		});
		server.runCommand("tp @a 0.5 200 8803.5 180 15");
		context.waitTicks(5);
	}

	/** Whether a pixel of a villager texture's holiday copy is there (see {@link HolidayHats#festive}). */
	private void requirePixel(Minecraft client, String texture, int x, int y, boolean kept, String what, StringBuilder wrong) {
		Identifier original = Identifier.withDefaultNamespace("textures/entity/villager/" + texture + ".png");
		Identifier festive = HolidayHats.festive(original);
		if (festive.equals(original)) {
			// Nothing to take away: all of it stays.
			if (!kept) {
				wrong.append(texture).append(" wasn't trimmed; ");
			}

			return;
		}

		if (!(client.getTextureManager().getTexture(festive) instanceof DynamicTexture copy) || copy.getPixels() == null) {
			wrong.append(texture).append(": no copy made; ");
			return;
		}

		if (((copy.getPixels().getPixel(x, y) >>> 24) != 0) != kept) {
			wrong.append(texture).append(": ").append(what).append(kept ? " is gone; " : " is still there; ");
		}
	}

	/**
	 * Whether each villager's own hat and brim are drawn: the render state and the model as the game sets them up. Drawn
	 * but for a child on a holiday: an adult's textures are trimmed instead.
	 */
	private void requireOwnHats(ClientGameTestContext context, UUID[] row, boolean holiday, String when) {
		String wrong = context.computeOnClient(client -> {
			for (UUID id : row) {
				if (!(client.level.getEntity(id) instanceof Villager villager)) {
					return "villager " + id + " isn't on the client";
				}

				VillagerRenderer renderer = (VillagerRenderer) client.getEntityRenderDispatcher().getRenderer(villager);
				VillagerRenderState state = renderer.createRenderState(villager, 0.0F);
				VillagerModel model = renderer.getModel();
				model.setupAnim(state);
				for (String part : new String[] {"hat", "hat_rim"}) {
					ModelPart head = model.getHead();
					ModelPart piece = head.hasChild(part) ? head.getChild(part) : head.getChild("hat").getChild(part);
					if (piece.visible != !(holiday && villager.isBaby())) {
						return villager.getVillagerData() + (villager.isBaby() ? " (child)" : "") + ": " + part + " is " + (piece.visible ? "shown" : "hidden");
					}
				}
			}

			return null;
		});
		require(wrong == null, when + ": " + wrong);
	}

	private record Wearer(ResourceKey<VillagerType> type, ResourceKey<VillagerProfession> profession, boolean baby) {
	}

	private static final BlockPos LINEUP_CENTER = new BlockPos(40, 200, 8800);
	private static final Wearer[] LINEUP = {
		new Wearer(VillagerType.PLAINS, VillagerProfession.FARMER, false),
		new Wearer(VillagerType.PLAINS, VillagerProfession.FISHERMAN, false),
		new Wearer(VillagerType.PLAINS, VillagerProfession.SHEPHERD, false),
		new Wearer(VillagerType.PLAINS, VillagerProfession.ARMORER, false),
		new Wearer(VillagerType.PLAINS, VillagerProfession.LIBRARIAN, false),
		new Wearer(VillagerType.PLAINS, VillagerProfession.FLETCHER, false),
		new Wearer(VillagerType.PLAINS, VillagerProfession.WEAPONSMITH, false),
		new Wearer(VillagerType.PLAINS, VillagerProfession.CARTOGRAPHER, false),
		new Wearer(VillagerType.SWAMP, VillagerProfession.NONE, false),
		new Wearer(VillagerType.DESERT, VillagerProfession.NONE, false),
		new Wearer(VillagerType.SNOW, VillagerProfession.NONE, false),
		new Wearer(VillagerType.SNOW, VillagerProfession.NONE, true),
	};

	private void awaitHat(ClientGameTestContext context, boolean worn) {
		for (int waited = 0; waited < WAIT; waited += 2) {
			boolean now = context.computeOnClient(client -> {
				ItemStack hat = HolidayHats.hat();
				return !hat.isEmpty() && BuiltInRegistries.ITEM.getKey(hat.getItem()).equals(FairTrade.id("holiday_hat"));
			});
			if (now == worn) {
				return;
			}

			context.waitTicks(2);
		}

		throw new AssertionError(worn ? "the client got no holiday hat" : "the client still has the holiday hat");
	}

	private void awaitGesture(ClientGameTestContext context, TestServerContext server, Gesture expected, String who) {
		for (int waited = 0; waited < WAIT; waited += 2) {
			Gesture now = server.computeOnServer(s -> Greetings.current(this.villager(s)));
			if (now != null) {
				require(now == expected, who + ": the villager made " + now + ", expected " + expected);
				return;
			}

			context.waitTicks(2);
		}

		String why = server.computeOnServer(s -> {
			Villager villager = this.villager(s);
			return "distance " + Math.sqrt(villager.distanceToSqr(player(s))) + ", sees " + villager.hasLineOfSight(player(s)) + ", sleeping "
				+ villager.isSleeping() + ", choice " + Greetings.choose(villager, s.overworld(), BELL, player(s)) + ", holiday " + Holidays.activeEntry();
		});
		throw new AssertionError(who + ": the villager made no gesture, expected " + expected + " (" + why + ")");
	}

	private Villager villager(MinecraftServer server) {
		return Arena.villager(server, this.villagerId);
	}
}
