package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.GameEvents;
import com.vvvlg.fairtrade.client.RepairFormScreen;
import com.vvvlg.fairtrade.command.Workshops;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.network.Signature;
import com.vvvlg.fairtrade.order.OrderForm;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.repair.RepairState;
import com.vvvlg.fairtrade.repair.Repairs;

import java.util.List;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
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
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;

/**
 * Repair at a weaponsmith of level 4 in the demo's weaponsmith workshop: sneak and use it with a worn enchanted sword
 * names the price and opens the form; signed, it hands the sword over for a ticket and the emeralds. It works on it at its shop; the ticket brings it
 * back mended, enchantment and name kept. Netherite and a master below level 4 refuse; a repair can be called off
 * (item and emeralds back); a master that dies drops the item and the emeralds. The repair survives being saved.
 */
public class RepairsTest implements FabricClientGameTest {
	private static final BlockPos ORIGIN = new BlockPos(0, 200, 1300);
	private static final BlockPos BELL = ORIGIN.offset(0, 0, -6);
	private static final Component NAME = Component.literal("Old Faithful");
	private static final List<Integer> SIGNATURE = List.of(Signature.point(4, 20, true), Signature.point(30, 6, false), Signature.point(60, 24, false));

	private UUID master;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("gamemode creative @a");
			server.runCommand("tp @a " + (ORIGIN.getX() + 0.5) + " 205 " + (ORIGIN.getZ() - 4.5) + " 0 10");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Workshops.build(level, new Workshops.Frame(ORIGIN, Rotation.NONE), Workshops.ALL.getFirst());
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(ORIGIN.offset(-1, -1, -5), ORIGIN.offset(1, -1, -3))) {
					level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				}
			});
			server.runCommand("tp @a " + (ORIGIN.getX() + 0.5) + " 200 " + (ORIGIN.getZ() - 4.5) + " 0 10");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				BlockPos counter = ORIGIN.offset(Workshops.COUNTER);
				Villager villager = Arena.spawnVillager(level, counter.getX() + 0.5, counter.getY(), counter.getZ() + 0.5, VillagerProfession.WEAPONSMITH,
					ORIGIN, PoiTypes.WEAPONSMITH, false);
				villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				villager.setVillagerData(villager.getVillagerData().withLevel(4));
				this.master = villager.getUUID();
			});
			context.waitTicks(20);

			this.handOverAndCollect(context, server);
			this.refusals(server);
			this.callOff(server);
			this.saved(server);
			this.death(context, server);
		}
	}

	/** A worn iron sword, Sharpness III, named. */
	private static ItemStack sword(ServerLevel level, double wear) {
		ItemStack sword = new ItemStack(Items.IRON_SWORD);
		sword.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 3);
		sword.set(DataComponents.CUSTOM_NAME, NAME);
		sword.setDamageValue((int) Math.round(sword.getMaxDamage() * wear));
		return sword;
	}

	private static InteractionResult use(MinecraftServer server, Villager villager, boolean sneaking) {
		ServerPlayer player = player(server);
		player.setShiftKeyDown(sneaking);
		try {
			return GameEvents.useEntity(player, server.overworld(), InteractionHand.MAIN_HAND, villager, null);
		} finally {
			player.setShiftKeyDown(false);
		}
	}

	/** The first click names the price and opens the form; the signature hands the sword over (as the client's Sign does). */
	private static void handOver(MinecraftServer server, Villager villager) {
		use(server, villager, true);
		Repairs.handOver(player(server), villager, SIGNATURE);
	}

	private static void await(ClientGameTestContext context, String what, java.util.function.Predicate<net.minecraft.client.Minecraft> until) {
		for (int waited = 0; !context.computeOnClient(until::test); waited += 2) {
			require(waited < 100, what);
			context.waitTicks(2);
		}

		context.waitTicks(2);
	}

	private void handOverAndCollect(ClientGameTestContext context, TestServerContext server) {
		int full = ConfigManager.get().repair.priceIron;
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Villager villager = this.villager(s);
			player.getInventory().clearContent();
			player.setItemInHand(InteractionHand.MAIN_HAND, sword(s.overworld(), 0.5));
			player.getInventory().add(new ItemStack(Items.EMERALD, 20));

			require(use(s, villager, true) == InteractionResult.SUCCESS, "sneak-use with a worn sword did nothing");
			require(!Repairs.STATE.has(villager), "the master took the sword at the first click, before the player saw the price");
			require(player.getMainHandItem().is(Items.IRON_SWORD), "the sword left the hand at the first click");
			// With the mod on the client a second click doesn't hand it over: only the signature does.
			use(s, villager, true);
			require(!Repairs.STATE.has(villager), "the second click handed the sword over without the form");
			// Rubbish for a signature: nothing.
			Repairs.handOver(player, villager, List.of(-1));
			require(!Repairs.STATE.has(villager), "the master took the sword without a signature");
		});

		// The form to sign, the sword's picture on it.
		await(context, "the master's price didn't open the repair form",
			mc -> mc.gui.screen() instanceof RepairFormScreen form && form.mode() == OrderForm.Mode.SIGN_ORDER);
		context.runOnClient(mc -> {
			RepairFormScreen form = (RepairFormScreen) mc.gui.screen();
			Arena.sign(form, form.customerX(), form.customerY());
		});
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_repair_form");
		Arena.press(context, "fairtrade.petition.sign");
		for (int waited = 0; !server.computeOnServer(s -> Repairs.STATE.has(this.villager(s))); waited += 2) {
			require(waited < 100, "signing the form didn't hand the sword over");
			context.waitTicks(2);
		}

		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Villager villager = this.villager(s);
			RepairState state = Repairs.STATE.get(villager);
			require(Orders.emeralds(player.getInventory()) == 20 - (full + 1) / 2, "the repair cost " + (20 - Orders.emeralds(player.getInventory()))
				+ " emeralds, expected half the iron price " + full);
			Repairs.Ticket ticket = Repairs.ticket(player.getMainHandItem());
			require(ticket != null, "no ticket in the hand");
			require(ticket.signature().length > 0, "the ticket doesn't keep the signature");
			require(state.item().is(Items.IRON_SWORD) && state.item().isDamaged(), "the master holds " + state.item());

			// Not ready yet: the ticket stays, and its form can call it off.
			use(s, villager, false);
			require(Repairs.STATE.has(villager) && Repairs.ticket(player.getMainHandItem()) != null, "a ticket for an unfinished repair was taken");
		});
		await(context, "the ticket brought early didn't open the form with Call off",
			mc -> mc.gui.screen() instanceof RepairFormScreen form && form.mode() == OrderForm.Mode.READ && form.cancellable());
		context.takeScreenshot("fairtrade_repair_waiting");
		context.runOnClient(mc -> mc.gui.setScreen(null));

		// At its shop in work hours, it works on it.
		context.waitTicks(100);
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			RepairState state = Repairs.STATE.get(villager);
			require(state != null && state.progress() > 0, "the master didn't work on the repair: " + state);
			Repairs.STATE.set(villager, state.worked(state.duration()));
			require(use(s, villager, false) == InteractionResult.SUCCESS, "the ticket did nothing");
			require(Repairs.STATE.has(villager), "the master gave the sword back before it was signed for");
		});
		await(context, "the ready ticket didn't open the form to sign for the sword",
			mc -> mc.gui.screen() instanceof RepairFormScreen form && form.mode() == OrderForm.Mode.SIGN_RECEIPT);
		context.runOnClient(mc -> {
			RepairFormScreen form = (RepairFormScreen) mc.gui.screen();
			Arena.sign(form, form.receivedX(), form.receivedY());
		});
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_repair_receipt");
		Arena.press(context, "fairtrade.petition.sign");
		for (int waited = 0; server.computeOnServer(s -> Repairs.STATE.has(this.villager(s))); waited += 2) {
			require(waited < 100, "signing for the sword didn't give it back");
			context.waitTicks(2);
		}

		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			ItemStack back = ItemStack.EMPTY;
			for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
				if (player.getInventory().getItem(slot).is(Items.IRON_SWORD)) {
					back = player.getInventory().getItem(slot);
				}
			}

			require(!back.isEmpty(), "the sword didn't come back");
			require(!back.isDamaged(), "the sword came back worn: " + back.getDamageValue());
			require(back.isEnchanted(), "the sword lost its enchantment");
			require(NAME.equals(back.get(DataComponents.CUSTOM_NAME)), "the sword lost its name");
			Repairs.Ticket ticket = Repairs.ticket(player.getMainHandItem());
			require(ticket != null && ticket.stage() == OrderForm.Stage.DONE, "the ticket wasn't stamped DONE: " + ticket);
			require(ticket.received().length > 0, "the ticket doesn't keep the Received signature");
			// A stamped ticket is paper: the master trades as usual.
			require(use(s, this.villager(s), false) == InteractionResult.PASS, "a stamped ticket still does something at the master");
			require(GameEvents.useItem(player, s.overworld(), InteractionHand.MAIN_HAND).consumesAction(), "using the stamped ticket did nothing");
		});
		await(context, "the stamped ticket's form didn't open", mc -> mc.gui.screen() instanceof RepairFormScreen form && form.mode() == OrderForm.Mode.READ);
		context.takeScreenshot("fairtrade_repair_done");
		context.runOnClient(mc -> mc.gui.setScreen(null));
	}

	private void refusals(TestServerContext server) {
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Villager villager = this.villager(s);
			ItemStack netherite = new ItemStack(Items.NETHERITE_SWORD);
			netherite.setDamageValue(100);
			player.setItemInHand(InteractionHand.MAIN_HAND, netherite);
			use(s, villager, true);
			use(s, villager, true);
			require(!Repairs.STATE.has(villager) && player.getMainHandItem().is(Items.NETHERITE_SWORD), "the master took netherite");

			// Not its trade: an armorer's work.
			ItemStack helmet = new ItemStack(Items.IRON_HELMET);
			helmet.setDamageValue(50);
			player.setItemInHand(InteractionHand.MAIN_HAND, helmet);
			use(s, villager, true);
			use(s, villager, true);
			require(!Repairs.STATE.has(villager), "the weaponsmith took a helmet");

			// Below level 4.
			villager.setVillagerData(villager.getVillagerData().withLevel(3));
			player.setItemInHand(InteractionHand.MAIN_HAND, sword(s.overworld(), 0.5));
			use(s, villager, true);
			use(s, villager, true);
			require(!Repairs.STATE.has(villager), "a journeyman took a repair");
			villager.setVillagerData(villager.getVillagerData().withLevel(4));
		});
	}

	private void callOff(TestServerContext server) {
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Villager villager = this.villager(s);
			int before = Orders.emeralds(player.getInventory());
			player.setItemInHand(InteractionHand.MAIN_HAND, sword(s.overworld(), 0.9));
			handOver(s, villager);
			require(Repairs.STATE.has(villager), "the master didn't take the sword");
			use(s, villager, true);
			require(!Repairs.STATE.has(villager), "sneaking with the ticket didn't call the repair off");
			Repairs.Ticket stamped = Repairs.ticket(player.getMainHandItem());
			require(stamped != null && stamped.stage() == OrderForm.Stage.CANCELLED, "the called off ticket wasn't stamped CANCELLED: " + stamped);
			require(Orders.emeralds(player.getInventory()) == before, "calling off didn't give the emeralds back");
			boolean worn = false;
			for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
				ItemStack stack = player.getInventory().getItem(slot);
				worn |= stack.is(Items.IRON_SWORD) && stack.isDamaged();
			}

			require(worn, "calling off didn't give the worn sword back");

			// The Call off button on the form: the same.
			player.setItemInHand(InteractionHand.MAIN_HAND, sword(s.overworld(), 0.9));
			handOver(s, villager);
			RepairState state = Repairs.STATE.get(villager);
			require(state != null, "the master didn't take the sword again");
			Repairs.callOff(player, villager, state.id());
			require(!Repairs.STATE.has(villager), "the form's Call off didn't call the repair off");
			require(Orders.emeralds(player.getInventory()) == before, "the form's Call off didn't give the emeralds back");
		});
	}

	/** The state on the villager survives the save: the item with its enchantment comes back from the codec. */
	private void saved(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			RepairState state = new RepairState(7, UUID.randomUUID(), sword(level, 0.3), 2, 100, 1800);
			var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
			Tag saved = RepairState.CODEC.encodeStart(ops, state).getOrThrow();
			RepairState loaded = RepairState.CODEC.parse(ops, saved).getOrThrow();
			require(loaded.id() == 7 && loaded.paid() == 2 && loaded.progress() == 100 && loaded.duration() == 1800, "the repair came back as " + loaded);
			require(ItemStack.matches(loaded.item(), state.item()), "the item came back as " + loaded.item());
		});
	}

	private void death(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Villager villager = this.villager(s);
			player.setItemInHand(InteractionHand.MAIN_HAND, sword(s.overworld(), 0.5));
			player.getInventory().add(new ItemStack(Items.EMERALD, 20));
			handOver(s, villager);
			require(Repairs.STATE.has(villager), "the master didn't take the sword");
			for (ItemEntity item : s.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(ORIGIN).inflate(16))) {
				item.discard();
			}

			villager.kill(s.overworld());
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			var items = s.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(ORIGIN).inflate(16));
			require(items.stream().anyMatch(item -> item.getItem().is(Items.IRON_SWORD)), "the dead master didn't drop the sword");
			require(items.stream().anyMatch(item -> item.getItem().is(Items.EMERALD)), "the dead master didn't drop the emeralds");
		});
	}

	private Villager villager(MinecraftServer server) {
		return Arena.villager(server, this.master);
	}
}
