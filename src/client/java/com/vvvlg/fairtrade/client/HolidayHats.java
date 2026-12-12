package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.network.HolidayPayload;

import net.minecraft.client.model.geom.ModelPart;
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

	/** Whether the head layer draws the holiday's hat on this entity now (see {@link #onHead}). */
	public static boolean wears(LivingEntity entity) {
		ItemStack worn = entity.getItemBySlot(EquipmentSlot.HEAD);
		return onHead(entity, EquipmentSlot.HEAD, worn) != worn;
	}

	/**
	 * Shows or hides a villager model's own hat, its brim with it: under the holiday's hat the hat of the profession or
	 * of the villager's type would stick out. An adult's brim hangs on the hat, a child's on the head.
	 */
	public static void showOwnHat(ModelPart head, boolean visible) {
		if (head.hasChild("hat")) {
			head.getChild("hat").visible = visible;
		}

		if (head.hasChild("hat_rim")) {
			head.getChild("hat_rim").visible = visible;
		}
	}

	private static ItemStack resolve(String id) {
		Identifier key = id.isEmpty() ? null : Identifier.tryParse(id);
		if (key == null) {
			return ItemStack.EMPTY;
		}

		return BuiltInRegistries.ITEM.getOptional(key).filter(item -> item != Items.AIR).map(ItemStack::new).orElse(ItemStack.EMPTY);
	}
}
