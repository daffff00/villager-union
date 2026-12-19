package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.VillageNameMath.Village;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.laws.BellMemory;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.union.ThanksGift;
import com.vvvlg.fairtrade.village.VillageNameManager;
import com.vvvlg.fairtrade.village.Villages;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Village names: a village gets a made-up one of its villagers' type, its neighbours others; nobody about, no name yet. A
 * signed name tag renames it for the owner and the council of its bell, not for a stranger, on a free bell, with a banned
 * word or twice in a week, and only then is the tag spent. The villagers take the name to their next bell; a cracked bell's item remembers it
 * and brings it along, unless the village has it at another bell by then. The command names it and goes back.
 */
public class VillageNamesTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 11200);
	private static final BlockPos BELL = CENTER.offset(3, 0, 3);
	private static final BlockPos NEXT_BELL = CENTER.offset(-3, 0, -3);
	private static final BlockPos MOVED_BELL = CENTER.offset(5, 0, -5);
	/** More villages, a villager each: as many as there are names, and one more. */
	private static final int NEIGHBOURS = 10;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0 200 11198 0 20");
			context.waitTicks(10);
			FairTradeConfig.Villages config = ConfigManager.get().villages;
			UUID[] id = new UUID[2];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 12, true);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				require(Villages.name(level, BELL) == null && Villages.kept(level, BELL) == null, "a bell with nobody about has a name");
				for (int i = 0; i < 2; i++) {
					id[i] = this.villager(level, CENTER.offset(-2 + 3 * i, 0, 0), BELL, "snow").getUUID();
				}

				// One from the desert moved in: still a village of the snow.
				this.villager(level, CENTER.offset(0, 0, 4), BELL, "desert");
				String name = text(level, BELL);
				require(this.kept(level, BELL).name().type().equals("snow"), "a village of the snow is called " + this.kept(level, BELL));
				require(name.equals(text(level, BELL)), "the name changed on the next look");
				require(!name.startsWith("fairtrade."), "the name has no text: " + name);

				// The neighbours: other names while there are any.
				int count = VillageNameManager.INSTANCE.counts().get("snow");
				require(count == NEIGHBOURS, "the test expects " + NEIGHBOURS + " names of the snow, there are " + count);
				Set<String> names = new HashSet<>(Set.of(name));
				for (int i = 0; i < NEIGHBOURS; i++) {
					BlockPos bell = CENTER.offset(-10 + 2 * i, 0, 10);
					level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
					Villager villager = this.villager(level, bell.north(), bell, "snow");
					boolean fresh = names.add(text(level, bell));
					require(fresh == i < NEIGHBOURS - 1, "neighbour " + i + " is called " + text(level, bell) + ", had already: " + names);
					villager.discard();
				}

				require(names.size() == NEIGHBOURS, "only " + names.size() + " names for " + NEIGHBOURS + " neighbours");
			});
			server.runCommand("tp @a 0 200 11198 0 20");
			server.runCommand("gamemode survival @a");
			context.waitTicks(5);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				s.getPlayerList().deop(player.nameAndId());
				player.setShiftKeyDown(true);
				String first = text(level, BELL);

				// A plain tag does nothing, a signed one nothing on a free bell or on somebody else's.
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NAME_TAG));
				require(this.use(player, level) == InteractionResult.PASS, "an unsigned tag did something");
				this.refused(player, level, "Morkovkino", "a free bell");
				this.keep(level, UUID.randomUUID(), List.of());
				this.refused(player, level, "Morkovkino", "somebody else's bell");

				// The council may, the tag is gone.
				VillageLaws.Member member = new VillageLaws.Member(player.getUUID(), player.getScoreboardName());
				this.keep(level, UUID.randomUUID(), List.of(member));
				this.refused(player, level, "A name far too long for a village to be called", "too long a name");
				config.bannedWords = new ArrayList<>(List.of("radish"));
				this.refused(player, level, "Old R.A.D.I.S.H ford", "a banned word");
				config.bannedWords = new ArrayList<>();
				player.setItemInHand(InteractionHand.MAIN_HAND, tag("Morkovkino"));
				require(this.use(player, level) == InteractionResult.SUCCESS, "the council couldn't rename the village");
				require(player.getMainHandItem().isEmpty(), "the tag is still there");
				require(text(level, BELL).equals("Morkovkino") && this.kept(level, BELL).namedBy().equals(player.getScoreboardName()),
					"the village is " + this.kept(level, BELL));
				require(!first.equals("Morkovkino"), "it was called so already");
				AdvancementsTest.require(player, FairTradeAdvancements.NAME_ON_THE_MAP);
				// What the village says and gives goes by its name; a bell nobody lives by has none.
				String from = ThanksGift.item(Component.literal("Ann"), level, BELL, List.of()).get(DataComponents.LORE).lines().getFirst().getString();
				require(from.equals("From Ann, the village of Morkovkino (" + BELL.getX() + ", " + BELL.getZ() + ")"), "the gift is \"" + from + "\"");
				require(Villages.whose(level, CENTER.above(50)).getString().equals("at the bell"), "no bell there, yet " + Villages.whose(level, CENTER.above(50)).getString());

				// The server bans the word later: the made-up name shows, and the given one is kept for when the word is off the list.
				config.bannedWords = new ArrayList<>(List.of("morkov"));
				require(text(level, BELL).equals(first), "a name banned since still shows: " + text(level, BELL));
				config.bannedWords = new ArrayList<>();
				require(text(level, BELL).equals("Morkovkino"), "the name isn't back: " + text(level, BELL));

				// Not again this week; with no wait the owner may, the council may not if only the owner names it.
				this.refused(player, level, "Repkino", "a village just renamed");
				config.renameDays = 0;
				try {
					config.rename = com.vvvlg.fairtrade.core.VillageNameMath.RenameRight.OWNER;
					this.refused(player, level, "Repkino", "only the owner's to name");
					this.keep(level, player.getUUID(), List.of());
					player.setItemInHand(InteractionHand.MAIN_HAND, tag("Repkino by the River"));
					require(this.use(player, level) == InteractionResult.SUCCESS && text(level, BELL).equals("Repkino by the River"), "the owner couldn't rename the village");
				} finally {
					config.rename = com.vvvlg.fairtrade.core.VillageNameMath.RenameRight.COUNCIL;
					config.renameDays = 7;
				}

				player.setShiftKeyDown(false);
				Arena.villager(s, id[0]).setNoAi(false);
				Arena.villager(s, id[1]).setNoAi(false);
			});
			context.waitTicks(3);
			context.takeScreenshot("fairtrade_village_renamed");
			// Each villager notes its bell (every five seconds).
			context.waitTicks(110);

			// The bell taken down: its item remembers the name. The villagers find another one, and the name is there.
			ItemStack[] cracked = new ItemStack[1];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				cracked[0] = this.takeDown(level, BELL);
				level.setBlockAndUpdate(NEXT_BELL, Blocks.BELL.defaultBlockState());
			});
			context.waitTicks(220);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				require(text(level, NEXT_BELL).equals("Repkino by the River"), "at the next bell the village is " + this.kept(level, NEXT_BELL));
				require(Villages.kept(level, BELL) == null, "the old spot kept the name too");

				// The old bell put down now: the village is at the other one, the name stays there.
				level.setBlockAndUpdate(MOVED_BELL, Blocks.BELL.defaultBlockState());
				BellMemory.placed(level, level.getBlockEntity(MOVED_BELL), cracked[0]);
				require(Villages.kept(level, MOVED_BELL) == null, "two villages of one name: " + Villages.kept(level, MOVED_BELL));
				level.setBlockAndUpdate(MOVED_BELL, Blocks.AIR.defaultBlockState());

				// Taken down and put up elsewhere by hand: the name moves with it.
				ItemStack next = this.takeDown(level, NEXT_BELL);
				level.setBlockAndUpdate(MOVED_BELL, Blocks.BELL.defaultBlockState());
				BellMemory.placed(level, level.getBlockEntity(MOVED_BELL), next);
				require(text(level, MOVED_BELL).equals("Repkino by the River") && Villages.kept(level, NEXT_BELL) == null,
					"put up elsewhere the village is " + Villages.kept(level, MOVED_BELL) + ", the old spot has " + Villages.kept(level, NEXT_BELL));
			});

			// The command: its nearest bell is the moved one. Back to the made-up name of the snow.
			server.runCommand("execute positioned 5 200 11195 run fairtrade village name Kapustino  na   Holme");
			context.waitTicks(2);
			server.runOnServer(s -> require(text(s.overworld(), MOVED_BELL).equals("Kapustino na Holme"), "the command made it " + this.kept(s.overworld(), MOVED_BELL)));
			server.runCommand("execute positioned 5 200 11195 run fairtrade village name reset");
			context.waitTicks(2);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Village village = this.kept(level, MOVED_BELL);
				require(!village.name().given() && village.name().type().equals("snow") && village.namedBy().isEmpty(), "after the reset it is " + village);

				// Off: nothing is told, nothing is lost.
				config.enabled = false;
				try {
					require(Villages.name(level, MOVED_BELL) == null && village.equals(Villages.kept(level, MOVED_BELL)), "names are off, yet " + village);
				} finally {
					config.enabled = true;
				}
			});
		}
	}

	private Villager villager(ServerLevel level, BlockPos at, BlockPos bell, String type) {
		BlockPos station = at.below();
		level.setBlockAndUpdate(station, Blocks.COMPOSTER.defaultBlockState());
		Villager villager = Arena.spawnVillager(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, VillagerProfession.FARMER, station, PoiTypes.FARMER, true);
		villager.setVillagerData(villager.getVillagerData().withType(level.registryAccess(),
			ResourceKey.create(Registries.VILLAGER_TYPE, Identifier.withDefaultNamespace(type))));
		villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), bell));
		return villager;
	}

	private void keep(ServerLevel level, UUID owner, List<VillageLaws.Member> council) {
		VillageLaws laws = new VillageLaws(WorkSchedule.VANILLA, Optional.of(owner), "Owner");
		for (VillageLaws.Member member : council) {
			laws = laws.withCouncilMember(member);
		}

		Laws.setVillageLaws(level, BELL, laws);
	}

	private ItemStack takeDown(ServerLevel level, BlockPos bell) {
		level.destroyBlock(bell, true);
		List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(bell).inflate(2), item -> item.getItem().is(Items.BELL));
		require(drops.size() == 1, "the broken bell dropped " + drops.size() + " bells");
		ItemStack stack = drops.getFirst().getItem().copy();
		drops.getFirst().discard();
		require(stack.get(DataComponents.LORE).lines().stream().anyMatch(line -> line.getString().contains("Repkino by the River")),
			"the bell's item doesn't tell its village: " + stack.get(DataComponents.LORE));
		return stack;
	}

	private void refused(ServerPlayer player, ServerLevel level, String name, String why) {
		Village before = this.kept(level, BELL);
		player.setItemInHand(InteractionHand.MAIN_HAND, tag(name));
		require(this.use(player, level) == InteractionResult.FAIL && before.equals(this.kept(level, BELL)) && player.getMainHandItem().getCount() == 1,
			why + ": the village is " + this.kept(level, BELL));
	}

	private InteractionResult use(ServerPlayer player, ServerLevel level) {
		return Villages.onUseBlock(player, level, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(BELL), Direction.UP, BELL, false));
	}

	private Village kept(ServerLevel level, BlockPos bell) {
		Village village = Villages.kept(level, bell);
		require(village != null, "nothing is kept of the village at " + bell);
		return village;
	}

	private static ItemStack tag(String name) {
		ItemStack tag = new ItemStack(Items.NAME_TAG);
		tag.set(DataComponents.CUSTOM_NAME, Component.literal(name));
		return tag;
	}

	private static String text(ServerLevel level, BlockPos bell) {
		Component name = Villages.name(level, bell);
		require(name != null, "the village at " + bell + " has no name");
		return name.getString();
	}
}
