package com.vvvlg.fairtrade.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.core.HatTrim;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.network.HolidayPayload;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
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
	/** Per villager texture: its copy for under the holiday's hat, or itself (see {@link #festive}). */
	private static final Map<Identifier, Identifier> FESTIVE = new HashMap<>();

	private HolidayHats() {
	}

	public static void receive(HolidayPayload payload) {
		hat = resolve(payload.hat());
		// Read the textures again: the resource packs may have changed since.
		forgetFestive();
	}

	public static void clear() {
		hat = ItemStack.EMPTY;
		forgetFestive();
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
	 * Shows or hides a villager model's own hat, its brim with it. For a child under the holiday's hat (26.x): a child's
	 * texture is laid out unlike an adult's, so it is not trimmed ({@link #festive}) but loses its hat whole. An adult's
	 * brim hangs on the hat, a child's on the head.
	 */
	public static void showOwnHat(ModelPart head, boolean visible) {
		if (head.hasChild("hat")) {
			head.getChild("hat").visible = visible;
		}

		if (head.hasChild("hat_rim")) {
			head.getChild("hat_rim").visible = visible;
		}
	}

	/**
	 * The texture an adult villager's type or profession layer draws under the holiday's hat: a copy of it without what
	 * would stick out from under the hat (a hat or a hood on top of the head, with what hangs from it, and the brim; see
	 * {@link HatTrim}), keeping all else (a mask, glasses, a monocle, an eye patch, a band, a collar). The texture itself
	 * when there is nothing to take away. Made once per texture, until the next {@link HolidayPayload}.
	 */
	public static Identifier festive(Identifier texture) {
		return FESTIVE.computeIfAbsent(texture, HolidayHats::trim);
	}

	private static Identifier trim(Identifier texture) {
		Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(texture);
		if (resource.isEmpty()) {
			return texture;
		}

		NativeImage image;
		try (InputStream in = resource.get().open()) {
			image = NativeImage.read(in);
		} catch (IOException e) {
			return texture;
		}

		int width = image.getWidth();
		int scale = width / 64;
		if (scale < 1 || width != 64 * scale || image.getHeight() < 64 * scale) {
			image.close();
			return texture;
		}

		boolean[] painted = new boolean[width * 64 * scale];
		for (int y = 0; y < 64 * scale; y++) {
			for (int x = 0; x < width; x++) {
				painted[y * width + x] = (image.getPixel(x, y) >>> 24) != 0;
			}
		}

		boolean[] gone = HatTrim.gone(painted, scale);
		boolean cleared = false;
		for (int i = 0; i < gone.length; i++) {
			if (gone[i] && painted[i]) {
				image.setPixel(i % width, i / width, 0);
				cleared = true;
			}
		}

		if (!cleared) {
			image.close();
			return texture;
		}

		Identifier festive = FairTrade.id("holiday/" + texture.getNamespace() + "/" + texture.getPath());
		Minecraft.getInstance().getTextureManager().register(festive, new DynamicTexture(festive::toString, image));
		return festive;
	}


	/** Lets the copies made by {@link #festive} go. */
	private static void forgetFestive() {
		for (Map.Entry<Identifier, Identifier> entry : FESTIVE.entrySet()) {
			if (!entry.getValue().equals(entry.getKey())) {
				Minecraft.getInstance().getTextureManager().release(entry.getValue());
			}
		}

		FESTIVE.clear();
	}

	private static ItemStack resolve(String id) {
		Identifier key = id.isEmpty() ? null : Identifier.tryParse(id);
		if (key == null) {
			return ItemStack.EMPTY;
		}

		return BuiltInRegistries.ITEM.getOptional(key).filter(item -> item != Items.AIR).map(ItemStack::new).orElse(ItemStack.EMPTY);
	}
}
