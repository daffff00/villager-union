package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.network.HolidayPayload;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * On a holiday villagers wear the holiday's hat: the server says which (HolidayPayload), and the head layer draws it as
 * if it were on the villager's head. Nothing is put on the villager, so nothing is saved, dropped or left after.
 * A villager that wears something on its head already keeps it.
 */
public final class HolidayHats {
	private static ItemStack hat = ItemStack.EMPTY;

	private HolidayHats() {
	}

	public static void receive(HolidayPayload payload) {
		hat = resolve(payload.hat());
	}

	public static void clear() {
		hat = ItemStack.EMPTY;
	}

	/** The hat villagers wear now; empty for none. */
	public static ItemStack hat() {
		return hat;
	}

	/** What the head layer draws on this entity's head: the hat for a villager with nothing on its head on a holiday. */
	public static ItemStack onHead(LivingEntity entity, EquipmentSlot slot, ItemStack worn) {
		if (slot != EquipmentSlot.HEAD || !worn.isEmpty() || hat.isEmpty() || !(entity instanceof Villager)
			|| !ConfigManager.get().client.holidayHats) {
			return worn;
		}

		return hat;
	}

	private static ItemStack resolve(String id) {
		Identifier key = id.isEmpty() ? null : Identifier.tryParse(id);
		if (key == null) {
			return ItemStack.EMPTY;
		}

		return BuiltInRegistries.ITEM.getOptional(key).filter(item -> item != Items.AIR).map(ItemStack::new).orElse(ItemStack.EMPTY);
	}
}
