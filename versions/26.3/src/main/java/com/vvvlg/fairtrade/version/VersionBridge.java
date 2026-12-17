package com.vvvlg.fairtrade.version;

import com.mojang.serialization.MapCodec;

import java.util.List;
import java.util.function.Function;

import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.trading.TradeSet;
import net.minecraft.world.item.trading.VillagerTrade;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The few calls that differ between the Minecraft versions the mod is built for. Every version has its own copy
 * of this class under versions/&lt;version&gt;/src; this one is for 26.3.
 */
public final class VersionBridge {
	private VersionBridge() {
	}

	/** Sets the front text of a sign, the same line on the filtered side. */
	public static void setFrontText(SignBlockEntity sign, List<Component> lines, DyeColor color, boolean glowing) {
		sign.setText(new SignText(lines, lines, color, glowing), SignTextSlot.FRONT);
	}

	/** 26.3 has no block codecs: nothing calls a block's codec(). */
	public static <B extends Block> MapCodec<B> blockCodec(Function<BlockBehaviour.Properties, B> factory) {
		throw new UnsupportedOperationException("Minecraft 26.3 has no block codecs");
	}

	/** The trades a villager of a level picks its offers from. */
	public static HolderSet<VillagerTrade> trades(TradeSet set) {
		return set.trades();
	}

	/** Shows the item with one of the mod's models (only with the mod's content on: every client has the models then). */
	public static void itemModel(ItemStack stack, Identifier model) {
		stack.set(DataComponents.ITEM_MODEL, model);
	}

	/** The picture of the paper on top of a tablet (see TabletSheets; 0 for none) and its modules (TabletModules.flags), read by its item model. The papers are named in the lore, not by vanilla. */
	public static void tabletPicture(ItemStack tablet, int picture, List<Boolean> modules) {
		if (picture == 0 && modules.isEmpty()) {
			tablet.remove(DataComponents.CUSTOM_MODEL_DATA);
		} else {
			tablet.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(picture == 0 ? List.of() : List.of((float) picture), modules, List.of(), List.of()));
		}

		if (tablet.has(DataComponents.CONTAINER)) {
			tablet.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.CONTAINER, true));
		} else {
			tablet.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
		}
	}

	/** Shows a cracked bell (see CrackedBell) with the mod's model of it; the same as {@link #itemModel} here. */
	public static void bellModel(ItemStack stack, Identifier model) {
		itemModel(stack, model);
	}

	/** The structure templates (structure blocks' .nbt) the server knows. */
	public static StructureTemplateManager templates(MinecraftServer server) {
		return server.getStructureTemplateManager();
	}

	/** A map icon of the mod: drawn on item frames too, not counted. 26.3 has no map colour or exploration flag. */
	public static MapDecorationType mapDecoration(Identifier asset) {
		return new MapDecorationType(asset, true, false);
	}

	/**
	 * Dresses an item display as an ornament of a fir: the item, held still and turned round the upright by yaw (radians), this big, lit as by day if bright. The
	 * display's setters are private on NeoForge: it is read from the save data a summon command would give it. Before its place.
	 */
	public static void dressOrnament(net.minecraft.world.entity.Display.ItemDisplay display, net.minecraft.world.item.ItemStack stack, float size, float yaw, boolean bright) {
		net.minecraft.resources.RegistryOps<net.minecraft.nbt.Tag> ops = display.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
		net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
		net.minecraft.world.item.ItemStack.CODEC.encodeStart(ops, stack).result().ifPresent(value -> tag.put("item", value));
		tag.putString("item_display", "fixed");
		tag.putString("billboard", "fixed");
		com.mojang.math.Transformation.EXTENDED_CODEC.encodeStart(ops, new com.mojang.math.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf().rotationY(yaw),
			new org.joml.Vector3f(size, size, size), new org.joml.Quaternionf())).result().ifPresent(value -> tag.put("transformation", value));
		if (bright) {
			net.minecraft.util.Brightness.CODEC.encodeStart(ops, net.minecraft.util.Brightness.FULL_BRIGHT).result().ifPresent(value -> tag.put("brightness", value));
		}

		display.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, display.registryAccess(), tag));
	}

	/**
	 * Dresses an item display as a strand of a garland: the item turned round the upright by yaw (radians) and stretched
	 * along its x to this length, held still (not to the eye), lit as by day if bright. Before its place.
	 */
	public static void dressStrand(net.minecraft.world.entity.Display.ItemDisplay display, net.minecraft.world.item.ItemStack stack, float yaw, float length, boolean bright) {
		net.minecraft.resources.RegistryOps<net.minecraft.nbt.Tag> ops = display.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
		net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
		net.minecraft.world.item.ItemStack.CODEC.encodeStart(ops, stack).result().ifPresent(value -> tag.put("item", value));
		tag.putString("item_display", "fixed");
		tag.putString("billboard", "fixed");
		com.mojang.math.Transformation.EXTENDED_CODEC.encodeStart(ops, new com.mojang.math.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf().rotationY(yaw),
			new org.joml.Vector3f(length, 1.0F, 1.0F), new org.joml.Quaternionf())).result().ifPresent(value -> tag.put("transformation", value));
		if (bright) {
			net.minecraft.util.Brightness.CODEC.encodeStart(ops, net.minecraft.util.Brightness.FULL_BRIGHT).result().ifPresent(value -> tag.put("brightness", value));
		}

		display.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, display.registryAccess(), tag));
	}
}
