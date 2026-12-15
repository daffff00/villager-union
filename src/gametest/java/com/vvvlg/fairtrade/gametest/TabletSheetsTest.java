package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.GameEvents;
import com.vvvlg.fairtrade.client.HandAnimations;
import com.vvvlg.fairtrade.client.RepairFormScreen;
import com.vvvlg.fairtrade.client.union.TabletInHand;
import com.vvvlg.fairtrade.client.union.UnionTabletScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.TabletModule;
import com.vvvlg.fairtrade.content.TabletModules;
import com.vvvlg.fairtrade.content.TabletSheets;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.order.OrderForm;
import com.vvvlg.fairtrade.network.PetitionAnswerPayload;
import com.vvvlg.fairtrade.repair.Repairs;
import com.vvvlg.fairtrade.union.Petitions;
import com.vvvlg.fairtrade.union.Union;

import java.util.List;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.Blocks;

/**
 * The union tablet holds papers: put on and taken off with right-clicks in the inventory, up to the configured number and
 * only papers; turned over with a sneaking right-click, the union's sheet among them. The top one works as if it were in
 * the hand: a ticket opens its form, a contract hires a villager and is used up, and the tablet stays in the hand.
 * Screenshots of the tablet with each kind of paper on top and of its tooltip.
 */
public class TabletSheetsTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 13600);
	private static final BlockPos LECTERN = CENTER.offset(0, 0, 4);
	private static final BlockPos BELL = CENTER.offset(7, 0, 0);
	/** Inventory menu slots: the first hotbar slot, and the ones after it. */
	private static final int HOTBAR = 36;

	private UUID villager;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 9, false);
				level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
			});
			server.runCommand("gamemode survival @a");
			// Looking up, at nothing to click.
			server.runCommand("tp @a 0.5 200 13597.5 0 -60");
			context.waitTicks(20);

			this.inventory(context, server);
			this.turning(context, server);
			this.limit(server);
			this.modules(context, server);
			this.map(context, server);
			this.stamp(context, server);
			this.ticket(context, server);
			this.contract(context, server);
		}
	}

	/** Papers onto the tablet and off it again, with the clicks a player makes. */
	private void inventory(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("clear @a");
		// Three papers need the big clip.
		server.runOnServer(s -> player(s).getInventory().setItem(0, clipped()));
		server.runCommand("item replace entity @a hotbar.1 with fairtrade:labor_contract 3");
		server.runCommand("item replace entity @a hotbar.2 with fairtrade:work_schedule");
		server.runCommand("item replace entity @a hotbar.3 with minecraft:paper 5");
		server.runCommand("item replace entity @a hotbar.4 with minecraft:diamond_sword");
		context.waitTicks(5);
		context.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
		context.waitTicks(2);
		for (int paper = 1; paper <= 3; paper++) {
			click(context, HOTBAR + paper, 0);
			click(context, HOTBAR, 1);
			click(context, HOTBAR + paper, 0);
		}

		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			List<ItemStack> papers = TabletSheets.papers(player.getMainHandItem());
			require(papers.size() == 3 && papers.get(0).is(Items.PAPER) && FairTradeContent.isWorkSchedule(papers.get(1))
				&& FairTradeContent.isLaborContract(papers.get(2)), "the papers on the tablet: " + papers);
			require(papers.stream().allMatch(paper -> paper.getCount() == 1), "more than one sheet went on at a click: " + papers);
			require(player.getInventory().getItem(1).getCount() == 2 && player.getInventory().getItem(2).isEmpty()
				&& player.getInventory().getItem(3).getCount() == 4, "the papers left in the inventory are wrong");
		});
		require(context.computeOnClient(mc -> TabletSheets.papers(mc.player.getMainHandItem()).size()) == 3, "the client sees other papers");
		// Over the tablet in the first hotbar slot, for its tooltip.
		context.getInput().setCursorPos(context.computeOnClient(mc -> (mc.gui.screen().width - 176) / 2 + 16) * scale(context),
			context.computeOnClient(mc -> (mc.gui.screen().height - 166) / 2 + 150) * scale(context));
		context.waitTicks(3);
		context.takeScreenshot("fairtrade_tablet_sheets_tooltip");

		// A sword is no paper: it changes places with the tablet, as any two items.
		click(context, HOTBAR + 4, 0);
		click(context, HOTBAR, 1);
		server.runOnServer(s -> require(player(s).getMainHandItem().is(Items.DIAMOND_SWORD)
			&& TabletSheets.papers(player(s).containerMenu.getCarried()).size() == 3, "the sword went onto the tablet"));
		click(context, HOTBAR, 0);

		// Off again: the top one to the cursor.
		click(context, HOTBAR + 4, 0);
		click(context, HOTBAR, 1);
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			ItemStack tablet = player.getInventory().getItem(0);
			require(FairTradeContent.isUnionTablet(tablet), "the tablet isn't in its slot: " + tablet);
			require(player.containerMenu.getCarried().is(Items.PAPER) && TabletSheets.papers(tablet).size() == 2, "the top sheet didn't come off to the cursor");
		});
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(5);
	}

	/** Sneaking right-clicks: every sheet comes to the top in turn, the union's too, and then the first again. */
	private void turning(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("clear @a");
		server.runOnServer(s -> {
			ItemStack tablet = clipped();
			for (ItemStack paper : List.of(new ItemStack(Items.MAP), ticket(7), paper("labor_contract"), paper("work_schedule"))) {
				require(TabletSheets.putOn(tablet, paper) && paper.isEmpty(), "no paper for the tablet: " + paper);
			}

			player(s).setItemInHand(InteractionHand.MAIN_HAND, tablet);
		});
		context.waitTicks(20);
		String[] names = {"schedule", "contract", "ticket", "map", "union"};
		boolean flipped = false;
		context.getInput().holdKey(options -> options.keyShift);
		for (int i = 0; i < names.length; i++) {
			context.waitTicks(20);
			context.takeScreenshot("fairtrade_tablet_sheets_" + names[i]);
			boolean union = i == names.length - 1;
			require(server.computeOnServer(s -> TabletSheets.top(player(s).getMainHandItem()).isEmpty()) == union, "wrong sheet on top, not " + names[i]);
			context.getInput().pressKey(options -> options.keyUse);
			for (int t = 0; t < 8; t++) {
				context.waitTicks(1);
				flipped |= context.computeOnClient(mc -> HandAnimations.frame(HandAnimations.Track.TABLET_FLIP)) > 0;
			}

			require(context.computeOnClient(mc -> mc.gui.screen() == null), "turning a sheet over opened a screen");
		}

		context.getInput().releaseKey(options -> options.keyShift);
		require(flipped, "no sheet went over in the hand");
		server.runOnServer(s -> require(FairTradeContent.isWorkSchedule(TabletSheets.top(player(s).getMainHandItem()))
			&& TabletSheets.papers(player(s).getMainHandItem()).size() == 4, "a whole round doesn't end where it began"));

		// The union's sheet, by itself, from the tablet with papers.
		server.runOnServer(s -> {
			for (int i = 0; i < 4; i++) {
				TabletSheets.turn(player(s).getMainHandItem());
			}
		});
		context.waitTicks(10);
		this.open(context, UnionTabletScreen.class, "the union's sheet");
	}

	private void limit(TestServerContext server) {
		server.runOnServer(s -> {
			ItemStack tablet = new ItemStack(FairTradeContent.unionTablet());
			ItemStack papers = new ItemStack(Items.PAPER, 64);
			int most = ConfigManager.get().rallies.tabletSheets;
			for (int i = 0; i < most; i++) {
				require(TabletSheets.putOn(tablet, papers), "sheet " + (i + 1) + " didn't go on");
			}

			require(!TabletSheets.putOn(tablet, papers) && papers.getCount() == 64 - most, "more sheets than the setting allows");
			require(!TabletSheets.putOn(tablet, new ItemStack(FairTradeContent.unionTablet())), "a tablet on a tablet");
			for (int i = 0; i < most; i++) {
				require(TabletSheets.takeOff(tablet).is(Items.PAPER), "sheet " + (i + 1) + " didn't come off");
			}

			require(TabletSheets.takeOff(tablet).isEmpty() && ItemStack.matches(tablet, emptied(new ItemStack(FairTradeContent.unionTablet()))),
				"an emptied tablet isn't like a new one: " + tablet.getComponentsPatch());
		});
	}

	/** Modules go on and come off with the same clicks, one of a kind and one lamp; redstone goes into the lamp. */
	private void modules(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("clear @a");
		server.runCommand("item replace entity @a hotbar.0 with fairtrade:union_tablet");
		server.runCommand("item replace entity @a hotbar.1 with fairtrade:tablet_lamp");
		server.runCommand("item replace entity @a hotbar.2 with minecraft:redstone 64");
		server.runCommand("item replace entity @a hotbar.3 with fairtrade:tablet_glow_lamp");
		server.runCommand("item replace entity @a hotbar.4 with fairtrade:tablet_clip");
		context.waitTicks(5);
		context.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
		context.waitTicks(2);
		for (int slot = 1; slot <= 4; slot++) {
			click(context, HOTBAR + slot, 0);
			click(context, HOTBAR, 1);
			click(context, HOTBAR + slot, 0);
		}

		int dust = ConfigManager.get().rallies.tabletLampDust;
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			ItemStack tablet = player.getInventory().getItem(0);
			require(TabletModules.on(tablet).equals(List.of(TabletModule.LAMP, TabletModule.CLIP)), "the modules on the tablet: " + TabletModules.on(tablet));
			require(FairTradeContent.tabletModule(player.getInventory().getItem(3)) == TabletModule.GLOW_LAMP, "the second lamp is gone");
			require(player.getInventory().getItem(1).isEmpty() && player.getInventory().getItem(4).isEmpty(), "a module on the tablet is in the inventory too");
			require(player.getInventory().getItem(2).getCount() == 64 - dust, "the lamp took " + (64 - player.getInventory().getItem(2).getCount()) + " dust");
			require(TabletModules.light(tablet) == ConfigManager.get().rallies.tabletLampLight, "the lamp isn't lit");
		});
		context.getInput().setCursorPos(context.computeOnClient(mc -> (mc.gui.screen().width - 176) / 2 + 16) * scale(context),
			context.computeOnClient(mc -> (mc.gui.screen().height - 166) / 2 + 150) * scale(context));
		context.waitTicks(3);
		context.takeScreenshot("fairtrade_module_tooltip");
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(5);

		server.runOnServer(s -> {
			ItemStack tablet = player(s).getInventory().getItem(0);
			ItemStack papers = new ItemStack(Items.PAPER, 64);
			int most = ConfigManager.get().rallies.tabletSheets + ConfigManager.get().rallies.tabletClipSheets;
			while (TabletSheets.putOn(tablet, papers)) {
				require(64 - papers.getCount() <= most, "the big clip holds more than the setting allows");
			}

			require(papers.getCount() == 64 - most, "the big clip holds " + (64 - papers.getCount()));
			// Without the clip the papers stay, there is only no room for more.
			require(FairTradeContent.tabletModule(TabletModules.takeOff(tablet)) == TabletModule.CLIP && TabletSheets.papers(tablet).size() == most
				&& !TabletSheets.putOn(tablet, papers), "the papers without the clip");
			while (!TabletSheets.takeOff(tablet).isEmpty()) {
				require(TabletModules.has(tablet, TabletModule.LAMP), "the lamp went with the papers");
			}

			// The lamp keeps its redstone off the tablet and back on it.
			int charge = TabletModules.charge(tablet);
			ItemStack lamp = TabletModules.takeOff(tablet);
			require(charge > 0 && TabletModules.charge(tablet) == 0 && TabletModules.charge(lamp) == charge, "the lamp lost its redstone");
			require(ItemStack.matches(tablet, emptied(new ItemStack(FairTradeContent.unionTablet()))), "a tablet without modules isn't like a new one: "
				+ tablet.getComponentsPatch());
			require(TabletModules.putOn(tablet, lamp) && TabletModules.charge(tablet) == charge, "the lamp put on again is empty");
		});
		server.runCommand("clear @a");
	}

	/** A map on top is drawn on the tablet in the hand, as the server sends it. */
	private void map(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("tp @a 0.5 200 13597.5 0 20");
		server.runOnServer(s -> {
			ItemStack map = MapItem.create(s.overworld(), 0, 13600, (byte) 0, true, false);
			player(s).setItemInHand(InteractionHand.MAIN_HAND, map);
		});
		// In the hand it is drawn, on the tablet it is shown.
		context.waitTicks(60);
		server.runOnServer(s -> {
			ItemStack tablet = new ItemStack(FairTradeContent.unionTablet());
			require(TabletSheets.putOn(tablet, player(s).getMainHandItem()), "the map didn't go on");
			player(s).setItemInHand(InteractionHand.MAIN_HAND, tablet);
		});
		context.waitTicks(30);
		context.takeScreenshot("fairtrade_tablet_sheets_filled_map");
		server.runCommand("tp @a 0.5 200 13597.5 0 -60");
	}

	/** With the stamp a petition comes onto the tablet, and is signed though the village isn't even loaded. */
	private void stamp(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ItemStack tablet = new ItemStack(FairTradeContent.unionTablet());
			TabletModules.putOn(tablet, FairTradeContent.tabletModule(TabletModule.STAMP));
			player(s).setItemInHand(InteractionHand.MAIN_HAND, tablet);
			require(Union.petition(s.overworld(), BELL, player(s)), "no petition");
			require(Petitions.isPetition(TabletSheets.top(player(s).getMainHandItem())), "the petition isn't on the tablet");
		});
		context.waitTicks(30);
		require(context.computeOnClient(mc -> TabletInHand.paperMarks()) > 3, "the petition on the tablet has no words");
		context.takeScreenshot("fairtrade_tablet_sheets_petition");
		server.runCommand("tp @a 0.5 200 15597.5 0 -60");
		for (int waited = 0; server.computeOnServer(s -> s.overworld().isLoaded(BELL)); waited += 10) {
			require(waited < 1200, "the village stays loaded");
			context.waitTicks(10);
		}

		server.runOnServer(s -> {
			ItemStack tablet = player(s).getMainHandItem();
			UUID id = Union.at(s.overworld(), BELL).rally().orElseThrow().petition().orElseThrow().id();
			Petitions.answer(player(s), new PetitionAnswerPayload(id, true, List.of(PetitionAnswerPayload.point(1, 1, true), PetitionAnswerPayload.point(20, 10, false))));
			require(Union.at(s.overworld(), BELL).rally().orElseThrow().signed() && Petitions.isSigned(TabletSheets.top(tablet)), "the petition wasn't signed from afar");
		});
		server.runCommand("tp @a 0.5 200 13597.5 0 -60");
		context.waitTicks(40);
	}

	/** A new tablet after one paper on and off. */
	private static ItemStack emptied(ItemStack tablet) {
		TabletSheets.putOn(tablet, new ItemStack(Items.PAPER));
		TabletSheets.takeOff(tablet);
		return tablet;
	}

	/** A ticket on top opens its form. */
	private void ticket(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ItemStack tablet = new ItemStack(FairTradeContent.unionTablet());
			TabletSheets.putOn(tablet, ticket(8));
			player(s).setItemInHand(InteractionHand.MAIN_HAND, tablet);
		});
		context.waitTicks(20);
		this.open(context, RepairFormScreen.class, "the ticket's form");
		server.runOnServer(s -> require(TabletSheets.papers(player(s).getMainHandItem()).size() == 1, "the ticket is gone from the tablet"));
	}

	/** A contract on top hires the villager, is used up, and the next sheet is on top. */
	private void contract(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("clear @a");
		server.runOnServer(s -> {
			Villager villager = Arena.spawnVillager(s.overworld(), 0.5, 200, 13600.5, VillagerProfession.LIBRARIAN, LECTERN, PoiTypes.LIBRARIAN, false);
			this.villager = villager.getUUID();
			ItemStack tablet = clipped();
			TabletSheets.putOn(tablet, new ItemStack(Items.PAPER));
			TabletSheets.putOn(tablet, paper("labor_contract"));
			player(s).setItemInHand(InteractionHand.MAIN_HAND, tablet);
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			// Without the signing bonus nothing is signed and nothing used up.
			this.use(s);
			require(!Contracts.isHired(Arena.villager(s, this.villager)) && TabletSheets.papers(player(s).getMainHandItem()).size() == 2, "hired for nothing");
			player(s).getInventory().add(new ItemStack(Items.EMERALD, 5));
			this.use(s);
			ItemStack tablet = player(s).getMainHandItem();
			require(Contracts.isHired(Arena.villager(s, this.villager)), "the contract on the tablet didn't hire the villager");
			require(FairTradeContent.isUnionTablet(tablet), "the tablet left the hand: " + tablet);
			require(TabletSheets.papers(tablet).size() == 1 && TabletSheets.top(tablet).is(Items.PAPER), "the contract wasn't used up: " + TabletSheets.papers(tablet));
		});
	}

	private void use(MinecraftServer server) {
		ServerPlayer player = player(server);
		InteractionResult result = GameEvents.useEntity(player, server.overworld(), InteractionHand.MAIN_HAND, Arena.villager(server, this.villager), null);
		require(result.consumesAction(), "the villager didn't look at the contract on the tablet: " + result);
	}

	private void open(ClientGameTestContext context, Class<? extends Screen> screen, String what) {
		context.getInput().pressKey(options -> options.keyUse);
		for (int waited = 0; !context.computeOnClient(mc -> screen.isInstance(mc.gui.screen())); waited++) {
			require(waited < 60, what + " didn't open from the tablet");
			context.waitTicks(1);
		}

		context.runOnClient(mc -> mc.gui.setScreen(null));
		context.waitTicks(5);
	}

	/** A tablet with the big clip: it holds more than the one paper. */
	private static ItemStack clipped() {
		ItemStack tablet = new ItemStack(FairTradeContent.unionTablet());
		TabletModules.putOn(tablet, FairTradeContent.tabletModule(TabletModule.CLIP));
		return tablet;
	}

	private static ItemStack paper(String item) {
		return new ItemStack(BuiltInRegistries.ITEM.getValue(FairTrade.id(item)));
	}

	private static ItemStack ticket(int id) {
		return Repairs.ticket(new Repairs.Ticket(id, new UUID(0L, id), "Toolsmith", "Iron Pickaxe", "minecraft:iron_pickaxe", 4, 6, 50,
			OrderForm.Stage.WAITING, new int[0], new int[0]));
	}

	/** A click on a slot of the open inventory, as the screen makes it. */
	private static void click(ClientGameTestContext context, int slot, int button) {
		context.runOnClient(mc -> mc.gameMode.handleContainerInput(mc.player.containerMenu.containerId, slot, button, ContainerInput.PICKUP, mc.player));
		context.waitTicks(2);
	}

	private static double scale(ClientGameTestContext context) {
		return context.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
	}
}
