package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.repair.Repairs;
import com.vvvlg.fairtrade.union.Petitions;
import com.vvvlg.fairtrade.version.VersionBridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

/**
 * The union tablet holds papers: contracts, schedules, petitions, tickets, maps (the item tag
 * {@code fairtrade:tablet_sheets}), up to {@code rallies.tablet_sheets} of them. They are put on and taken off in the
 * inventory ({@link TabletItem}) and turned over with a sneaking right-click. The top one works as if it were in the
 * hand: while the mod's own right-click handlers run, it is ({@link #withTop}).
 *
 * <p>Kept in the vanilla container component, the top one first. The union's own sheet, the one an empty tablet has, is
 * always among them: the empty slot between the papers, or the last one when there is no such slot.
 */
public final class TabletSheets {
	public static final TagKey<Item> SHEETS = TagKey.create(Registries.ITEM, FairTrade.id("tablet_sheets"));
	/** As many as a tablet could ever have on it, whatever the setting. */
	public static final int MOST = 32;

	/** What is drawn on the tablet for a paper: the number of its picture (models/item/tablet/paper_N). */
	private static final int BLANK = 1;
	private static final int BARS = 3;
	private static final int TABLE = 4;
	private static final int CROSS = 5;
	private static final int CHECK = 6;
	private static final int MONTH = 7;

	private TabletSheets() {
	}

	/** A right-click handler of the mod, for what is in the hand. */
	@FunctionalInterface
	public interface Use {
		InteractionResult run();
	}

	// ---- What is on it -----------------------------------------------------------------------------------------------

	/** All of them in order, the top one first; the one empty stack is the union's sheet. Copies. */
	private static List<ItemStack> order(ItemStack tablet) {
		List<ItemStack> sheets = new ArrayList<>();
		ItemContainerContents contents = tablet.get(DataComponents.CONTAINER);
		boolean union = false;
		if (contents != null) {
			NonNullList<ItemStack> slots = NonNullList.withSize(MOST + 1, ItemStack.EMPTY);
			contents.copyInto(slots);
			int last = MOST;
			while (last >= 0 && slots.get(last).isEmpty()) {
				last--;
			}

			for (int i = 0; i <= last; i++) {
				if (!slots.get(i).isEmpty() || !union) {
					sheets.add(slots.get(i));
					union |= slots.get(i).isEmpty();
				}
			}
		}

		if (!union) {
			sheets.add(ItemStack.EMPTY);
		}

		return sheets;
	}

	/** The papers on the tablet, the nearest to the top first. Copies. */
	public static List<ItemStack> papers(ItemStack tablet) {
		List<ItemStack> papers = order(tablet);
		papers.removeIf(ItemStack::isEmpty);
		return papers;
	}

	/** The top sheet; EMPTY for the union's. A copy. */
	public static ItemStack top(ItemStack tablet) {
		return order(tablet).getFirst();
	}

	/** Writes the sheets onto the tablet, with the picture of the top one and their names under the tablet's. */
	private static void save(ItemStack tablet, List<ItemStack> sheets) {
		if (sheets.stream().allMatch(ItemStack::isEmpty)) {
			tablet.remove(DataComponents.CONTAINER);
		} else {
			tablet.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(sheets));
		}

		refresh(tablet);
	}

	/** The tablet's picture and the lines under its name, after what is on it. */
	static void refresh(ItemStack tablet) {
		List<ItemStack> sheets = order(tablet);
		boolean papers = tablet.has(DataComponents.CONTAINER);
		VersionBridge.tabletPicture(tablet, papers ? picture(sheets.getFirst()) : 0, TabletModules.flags(tablet));
		List<Component> lines = new ArrayList<>(tablet.getItem().components().getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
		lines.addAll(TabletModules.lines(tablet));
		for (int i = 0; papers && i < sheets.size(); i++) {
			ItemStack sheet = sheets.get(i);
			Component name = sheet.isEmpty() ? Component.translatable("fairtrade.tablet.sheet.union") : sheet.getHoverName();
			lines.add(Component.translatable(i == 0 ? "fairtrade.tablet.sheet.top" : "fairtrade.tablet.sheet.under", name)
				.withStyle(style -> style.withItalic(false)).withStyle(i == 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
		}

		tablet.set(DataComponents.LORE, new ItemLore(lines));
	}

	/** The picture of a sheet; 0 for the union's, which the tablet shows as it always did. */
	private static int picture(ItemStack sheet) {
		if (sheet.isEmpty()) {
			return 0;
		} else if (FairTradeContent.isLaborContract(sheet)) {
			return CHECK;
		} else if (FairTradeContent.isWorkSchedule(sheet)) {
			return MONTH;
		} else if (Petitions.isPetition(sheet)) {
			return CROSS;
		} else if (Orders.isTicket(sheet) || Repairs.ticket(sheet) != null) {
			return TABLE;
		}

		return sheet.is(Items.FILLED_MAP) || sheet.is(Items.MAP) ? BARS : BLANK;
	}

	// ---- Putting on, taking off, turning over ----------------------------------------------------------------------------

	/** Whether this is a paper a tablet can hold. */
	public static boolean isSheet(ItemStack stack) {
		return stack.is(SHEETS) && !FairTradeContent.isUnionTablet(stack);
	}

	public static boolean hasRoom(ItemStack tablet) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		int more = TabletModules.has(tablet, TabletModule.CLIP) ? config.tabletClipSheets : 0;
		return papers(tablet).size() < Math.min(MOST, config.tabletSheets + more);
	}

	/** Puts one of the stack on top of the tablet, if it is a paper and there is room for it. */
	public static boolean putOn(ItemStack tablet, ItemStack stack) {
		if (!isSheet(stack) || !hasRoom(tablet)) {
			return false;
		}

		List<ItemStack> sheets = order(tablet);
		sheets.addFirst(stack.split(1));
		save(tablet, sheets);
		return true;
	}

	/** Takes the paper nearest to the top off the tablet; EMPTY if there is none. */
	public static ItemStack takeOff(ItemStack tablet) {
		List<ItemStack> sheets = order(tablet);
		for (int i = 0; i < sheets.size(); i++) {
			if (!sheets.get(i).isEmpty()) {
				ItemStack taken = sheets.remove(i);
				save(tablet, sheets);
				return taken;
			}
		}

		return ItemStack.EMPTY;
	}

	/** The top sheet goes to the back. */
	public static void turn(ItemStack tablet) {
		List<ItemStack> sheets = order(tablet);
		Collections.rotate(sheets, -1);
		save(tablet, sheets);
	}

	// ---- Using the top one -----------------------------------------------------------------------------------------------

	/**
	 * A right-click in the air with a tablet with papers on it: sneaking turns the top one over, else the top one is used
	 * (a petition or a ticket opens, the others say what they are). PASS when the union's sheet is on top, and for
	 * anything else in the hand.
	 */
	public static InteractionResult onUseItem(Player player, Level level, InteractionHand hand, Use use) {
		ItemStack tablet = player.getItemInHand(hand);
		if (player.isSpectator() || !FairTradeContent.isUnionTablet(tablet) || papers(tablet).isEmpty()) {
			return InteractionResult.PASS;
		}

		if (player.isSecondaryUseActive()) {
			if (player instanceof ServerPlayer serverPlayer) {
				turn(tablet);
				ItemStack top = top(tablet);
				serverPlayer.sendOverlayMessage(top.isEmpty() ? Component.translatable("fairtrade.tablet.sheet.union") : top.getHoverName());
				level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
			}

			return InteractionResult.SUCCESS;
		}

		ItemStack top = top(tablet);
		if (top.isEmpty()) {
			return InteractionResult.PASS;
		}

		if (withTop(player, hand, use) == InteractionResult.PASS && player instanceof ServerPlayer serverPlayer) {
			boolean villagers = FairTradeContent.isLaborContract(top) || FairTradeContent.isWorkSchedule(top);
			serverPlayer.sendOverlayMessage(villagers ? Component.translatable("fairtrade.tablet.sheet.for_villager", top.getHoverName())
				: top.getHoverName());
		}

		return InteractionResult.SUCCESS;
	}

	/**
	 * Runs the handlers with the tablet's top paper in the hand instead of the tablet, then puts back what became of it:
	 * used up, stamped or the same. Without a tablet or a paper on top of it, just runs them.
	 */
	public static InteractionResult withTop(Player player, InteractionHand hand, Use use) {
		ItemStack tablet = player.getItemInHand(hand);
		ItemStack top = player.isSpectator() || !FairTradeContent.isUnionTablet(tablet) ? ItemStack.EMPTY : top(tablet);
		if (top.isEmpty()) {
			return use.run();
		}

		ItemStack before = top.copy();
		player.setItemInHand(hand, top);
		try {
			return use.run();
		} finally {
			ItemStack after = player.getItemInHand(hand);
			player.setItemInHand(hand, tablet);
			// The client only guesses the result; the server changes the tablet.
			if (player instanceof ServerPlayer serverPlayer && !ItemStack.matches(before, after)) {
				List<ItemStack> sheets = order(tablet);
				if (isSheet(after) && after.getCount() == 1) {
					sheets.set(0, after);
					save(tablet, sheets);
				} else {
					// Used up; and what the handler gave the player may have landed in the hand it left empty.
					sheets.removeFirst();
					save(tablet, sheets);
					if (!after.isEmpty()) {
						Orders.give(serverPlayer, (ServerLevel) serverPlayer.level(), after);
					}
				}
			}
		}
	}

	/** Whether the player holds such a paper, in a hand or on top of the tablet in a hand. */
	public static boolean holds(Player player, Predicate<ItemStack> paper) {
		for (InteractionHand hand : InteractionHand.values()) {
			ItemStack held = player.getItemInHand(hand);
			if (paper.test(held) || FairTradeContent.isUnionTablet(held) && paper.test(top(held))) {
				return true;
			}
		}

		return false;
	}

	// ---- Looking through an inventory, the tablets in it too -------------------------------------------------------------

	/** The first such paper in the inventory or on a tablet in it (then a copy); EMPTY if there is none. */
	public static ItemStack find(Inventory inventory, Predicate<ItemStack> paper) {
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (paper.test(stack)) {
				return stack;
			}

			if (FairTradeContent.isUnionTablet(stack)) {
				for (ItemStack sheet : papers(stack)) {
					if (paper.test(sheet)) {
						return sheet;
					}
				}
			}
		}

		return ItemStack.EMPTY;
	}

	/** Puts another paper where {@link #find} finds the first one, in the inventory or on a tablet; EMPTY takes it away. */
	public static void replace(Inventory inventory, Predicate<ItemStack> paper, ItemStack with) {
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (paper.test(stack)) {
				inventory.setItem(slot, with);
				return;
			}

			if (FairTradeContent.isUnionTablet(stack)) {
				List<ItemStack> sheets = order(stack);
				for (int i = 0; i < sheets.size(); i++) {
					if (!sheets.get(i).isEmpty() && paper.test(sheets.get(i))) {
						if (with.isEmpty()) {
							sheets.remove(i);
						} else {
							sheets.set(i, with);
						}

						save(stack, sheets);
						return;
					}
				}
			}
		}
	}
}
