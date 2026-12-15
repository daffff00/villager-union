package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.network.TabletFitPayload;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * The tablet's modules screen on the server ({@link TabletFitPayload}): a module from the inventory goes onto the tablet
 * in the hand (a second lamp takes the first one's place), redstone into its lamp, or a module comes off into the
 * inventory. All of it is checked here; the inventory is sent back to the client as it changes.
 */
public final class TabletFitting {
	private TabletFitting() {
	}

	/** The tablet in the hand, the main one first; EMPTY with none. The stack itself. */
	public static ItemStack held(ServerPlayer player) {
		for (InteractionHand hand : InteractionHand.values()) {
			if (FairTradeContent.isUnionTablet(player.getItemInHand(hand))) {
				return player.getItemInHand(hand);
			}
		}

		return ItemStack.EMPTY;
	}

	public static void fit(ServerPlayer player, TabletFitPayload payload) {
		ItemStack tablet = held(player);
		if (tablet.isEmpty() || player.isSpectator()) {
			return;
		}

		if (payload.put()) {
			put(player, tablet, payload.which());
		} else if (payload.which() >= 0 && payload.which() < TabletModule.values().length) {
			takeOff(player, tablet, TabletModule.values()[payload.which()]);
		}
	}

	private static void put(ServerPlayer player, ItemStack tablet, int slot) {
		Inventory inventory = player.getInventory();
		if (slot < 0 || slot >= inventory.getContainerSize()) {
			return;
		}

		ItemStack stack = inventory.getItem(slot);
		if (stack == tablet || stack.isEmpty()) {
			return;
		}

		if (TabletModules.feed(tablet, stack)) {
			sound(player, true, 1.6F);
			inventory.setChanged();
			return;
		}

		TabletModule module = FairTradeContent.tabletModule(stack);
		if (module == null || TabletModules.on(tablet).contains(module)) {
			return;
		}

		if (module.lamp()) {
			// One lamp to a tablet: the new one takes the old one's place.
			TabletModules.on(tablet).stream().filter(TabletModule::lamp).findFirst().ifPresent(old -> give(player, TabletModules.takeOff(tablet, old)));
		}

		if (TabletModules.putOn(tablet, stack)) {
			sound(player, true, 1.0F);
			inventory.setChanged();
		}
	}

	private static void takeOff(ServerPlayer player, ItemStack tablet, TabletModule module) {
		if (!TabletModules.on(tablet).contains(module)) {
			return;
		}

		int without = ConfigManager.get().rallies.tabletSheets;
		if (module == TabletModule.CLIP && TabletSheets.papers(tablet).size() > without) {
			player.sendOverlayMessage(Component.translatable("fairtrade.tablet.modules.clip_full", without).withStyle(ChatFormatting.GRAY));
			return;
		}

		give(player, TabletModules.takeOff(tablet, module));
		sound(player, false, 1.0F);
	}

	private static void give(ServerPlayer player, ItemStack taken) {
		if (!taken.isEmpty() && !player.getInventory().add(taken)) {
			player.level().addFreshEntity(new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), taken));
		}

		player.getInventory().setChanged();
	}

	private static void sound(ServerPlayer player, boolean on, float pitch) {
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), on ? SoundEvents.ITEM_FRAME_ADD_ITEM : SoundEvents.ITEM_FRAME_REMOVE_ITEM,
			SoundSource.PLAYERS, 0.8F, pitch);
	}
}
