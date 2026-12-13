package com.vvvlg.fairtrade.content;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The union tablet as an item: in the inventory, papers go on it and come off it with a right-click, as with a bundle
 * (see {@link TabletSheets}).
 */
public class TabletItem extends Item {
	public TabletItem(Properties properties) {
		super(properties);
	}

	/** The tablet on the cursor, right-clicked on a slot: takes a paper from it, or leaves one in an empty slot. */
	@Override
	public boolean overrideStackedOnOther(ItemStack tablet, Slot slot, ClickAction action, Player player) {
		if (action != ClickAction.SECONDARY || !slot.allowModification(player)) {
			return false;
		}

		ItemStack there = slot.getItem();
		if (there.isEmpty()) {
			ItemStack paper = TabletSheets.takeOff(tablet);
			if (paper.isEmpty()) {
				return false;
			}

			ItemStack left = slot.safeInsert(paper);
			if (!left.isEmpty()) {
				TabletSheets.putOn(tablet, left);
			}

			player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.8F, 1.0F);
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
			ItemStack paper = TabletSheets.takeOff(tablet);
			if (paper.isEmpty()) {
				return false;
			}

			carried.set(paper);
			player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.8F, 1.0F);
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
