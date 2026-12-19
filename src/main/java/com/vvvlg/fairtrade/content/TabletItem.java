package com.vvvlg.fairtrade.content;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The union tablet as an item: in the inventory, papers go on it and come off it with a right-click, as with a bundle
 * (see {@link TabletSheets}), and so do modules ({@link TabletModules}).
 */
public class TabletItem extends Item {
	public TabletItem(Properties properties) {
		super(properties);
	}

	/** What comes off next: the papers, the top one first, then the modules, the last one put on first. */
	private static ItemStack takeOff(ItemStack tablet) {
		ItemStack paper = TabletSheets.takeOff(tablet);
		return paper.isEmpty() ? TabletModules.takeOff(tablet) : paper;
	}

	/** A module goes on, or redstone into the lamp. */
	private static void fasten(ItemStack tablet, ItemStack stack, Player player) {
		if (TabletModules.feed(tablet, stack)) {
			player.playSound(SoundEvents.ITEM_FRAME_ADD_ITEM, 0.8F, 1.6F);
		} else if (TabletModules.putOn(tablet, stack)) {
			player.playSound(SoundEvents.ITEM_FRAME_ADD_ITEM, 0.8F, 1.0F);
		}
	}

	/** Fabric's and NeoForge's question: the tablet isn't taken up anew when what is on it changes, as the lamp burns. */
	public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack before, ItemStack after) {
		return false;
	}

	public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack after, boolean slotChanged) {
		return slotChanged || !ItemStack.isSameItem(before, after);
	}

	/** The tablet on the cursor, right-clicked on a slot: takes a paper from it, or leaves one in an empty slot. */
	@Override
	public boolean overrideStackedOnOther(ItemStack tablet, Slot slot, ClickAction action, Player player) {
		if (action != ClickAction.SECONDARY || !slot.allowModification(player)) {
			return false;
		}

		ItemStack there = slot.getItem();
		if (there.isEmpty()) {
			ItemStack taken = takeOff(tablet);
			if (taken.isEmpty()) {
				return false;
			}

			ItemStack left = slot.safeInsert(taken);
			// A slot that won't take it: back on the tablet, or, on one holding more papers than it may now, to the player.
			if (!left.isEmpty() && !TabletSheets.putOn(tablet, left) && !TabletModules.putOn(tablet, left) && player instanceof ServerPlayer server
				&& !server.getInventory().add(left)) {
				server.level().addFreshEntity(new ItemEntity(server.level(), server.getX(), server.getY(), server.getZ(), left));
			}

			player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.8F, 1.0F);
			return true;
		}

		if (TabletModules.isFuel(tablet, there) || FairTradeContent.tabletModule(there) != null) {
			fasten(tablet, there, player);
			slot.setChanged();
			return true;
		}

		if (!TabletSheets.isSheet(there)) {
			return false;
		}

		if (TabletSheets.hasRoom(tablet)) {
			TabletSheets.putOn(tablet, slot.safeTake(1, 1, player));
			player.playSound(SoundEvents.BOOK_PUT, 0.8F, 1.0F);
		}

		return true;
	}

	/** The tablet in a slot, right-clicked: with a paper, puts it on; with nothing, takes the top one off. */
	@Override
	public boolean overrideOtherStackedOnMe(ItemStack tablet, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess carried) {
		if (action != ClickAction.SECONDARY || !slot.allowModification(player)) {
			return false;
		}

		if (other.isEmpty()) {
			ItemStack taken = takeOff(tablet);
			if (taken.isEmpty()) {
				return false;
			}

			carried.set(taken);
			player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.8F, 1.0F);
			return true;
		}

		if (TabletModules.isFuel(tablet, other) || FairTradeContent.tabletModule(other) != null) {
			fasten(tablet, other, player);
			return true;
		}

		if (!TabletSheets.isSheet(other)) {
			return false;
		}

		if (TabletSheets.putOn(tablet, other)) {
			player.playSound(SoundEvents.BOOK_PUT, 0.8F, 1.0F);
		}

		return true;
	}
}
