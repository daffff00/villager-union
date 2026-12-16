package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;

import org.jspecify.annotations.Nullable;

/**
 * What can be fastened to the union tablet besides papers (see {@link TabletModules}): each an item of its own, one of a
 * kind on a tablet. The order is the order of the flags its item model reads (items/union_tablet.json): don't change it.
 */
public enum TabletModule {
	/** Lights the sheet a little, for ever. */
	GLOW_LAMP("glow_lamp"),
	/** Lights the sheet well, on redstone. */
	LAMP("lamp"),
	/** Rings when a village has got worse. */
	BELL("bell"),
	/** Points to the bell. */
	COMPASS("compass"),
	/** Draws the village's shops. */
	MAP("map"),
	/** Holds more papers. */
	CLIP("clip"),
	/** The ender seal: a petition comes onto the tablet, and is signed from anywhere. */
	STAMP("stamp"),
	/** The bell antenna: away from every bell the tablet still hears the bell of the village it was last read at. */
	LINK("link");

	private final String key;
	private final ResourceKey<Item> item;

	TabletModule(String key) {
		this.key = key;
		this.item = ResourceKey.create(Registries.ITEM, FairTrade.id("tablet_" + key));
	}

	public String key() {
		return this.key;
	}

	public ResourceKey<Item> item() {
		return this.item;
	}

	/** There is room for one lamp only. */
	public boolean lamp() {
		return this == GLOW_LAMP || this == LAMP;
	}

	public static @Nullable TabletModule byKey(String key) {
		for (TabletModule module : values()) {
			if (module.key.equals(key)) {
				return module;
			}
		}

		return null;
	}
}
