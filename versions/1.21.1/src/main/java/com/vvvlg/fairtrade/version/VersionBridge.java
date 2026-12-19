package com.vvvlg.fairtrade.version;

import com.mojang.serialization.MapCodec;
import com.vvvlg.fairtrade.FairTrade;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The few calls that differ between the Minecraft versions the mod is built for. Every version has its own copy
 * of this class under versions/&lt;version&gt;/src; this one is for 1.21.1.
 */
public final class VersionBridge {
	private VersionBridge() {
	}

	/** Sets the front text of a sign, the same line on the filtered side. */
	public static void setFrontText(SignBlockEntity sign, List<Component> lines, DyeColor color, boolean glowing) {
		Component[] messages = lines.toArray(Component[]::new);
		sign.setText(new SignText(messages, messages, color, glowing), true);
	}

	/** Every block asks for a codec of its type. */
	public static <B extends Block> MapCodec<B> blockCodec(Function<BlockBehaviour.Properties, B> factory) {
		return BlockBehaviour.simpleCodec(factory);
	}

	/**
	 * 1.21.1 has no item model component (1.21.2+): the model is shown by custom model data. For a garland's strand (a
	 * model named ..._strand) and a hung ornament (..._hung) their item's model switches on it; the mod's papers (PAPERS)
	 * are vanilla paper, and ItemFrames draws them, so paper's own model stays as it is for resource packs.
	 */
	public static void itemModel(ItemStack stack, ResourceLocation model) {
		if (model.getPath().endsWith("_strand")) {
			stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(STRAND));
		} else if (model.getPath().endsWith("_hung")) {
			stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(HUNG));
		} else if (PAPERS.containsKey(model)) {
			stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(PAPERS.get(model)));
		}
	}

	/**
	 * The mod's papers by their item model definitions (assets/fairtrade/items), with the custom model data each is known
	 * by. The advancements' icons name the same numbers (port.resources.replace).
	 */
	public static final Map<ResourceLocation, Integer> PAPERS = Map.of(FairTrade.id("petition"), 73_201, FairTrade.id("order_ticket"), 73_202,
		FairTrade.id("order_ticket_done"), 73_203);

	/** The custom model data of a cracked bell: the bell model (assets/minecraft/models/item/bell.json here) switches to the mod's. */
	public static final int CRACKED_BELL = 73_001;

	/** Shows a cracked bell (see CrackedBell) with the mod's model of it: by custom model data, 1.21.1 has no item model component. */
	public static void bellModel(ItemStack stack, ResourceLocation model) {
		stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(CRACKED_BELL));
	}

	/** The picture of the paper on top of a tablet (see TabletSheets), read by its item model's overrides; 0 for none. Its modules aren't drawn here. */
	public static void tabletPicture(ItemStack tablet, int picture, java.util.List<Boolean> modules) {
		if (picture == 0) {
			tablet.remove(DataComponents.CUSTOM_MODEL_DATA);
		} else {
			tablet.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(picture));
		}
	}

	/** The structure templates (structure blocks' .nbt) the server knows. */
	public static StructureTemplateManager templates(MinecraftServer server) {
		return server.getStructureManager();
	}

	/** A map icon of the mod: drawn on item frames too, not counted. */
	public static MapDecorationType mapDecoration(ResourceLocation asset) {
		return new MapDecorationType(asset, true, -1, false, false);
	}

	/**
	 * Dresses an item display as an ornament of a fir: the item, held still and turned round the upright by yaw (radians), this big, lit as by day if bright. 1.21.1
	 * keeps the display's setters private: it is read from the save data a summon command would give it. Before its place.
	 */
	public static void dressOrnament(net.minecraft.world.entity.Display.ItemDisplay display, net.minecraft.world.item.ItemStack stack, float size, float yaw, boolean bright) {
		net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
		tag.put("item", stack.save(display.registryAccess()));
		tag.putString("item_display", "fixed");
		tag.putString("billboard", "fixed");
		com.mojang.math.Transformation.EXTENDED_CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, new com.mojang.math.Transformation(new org.joml.Vector3f(),
			new org.joml.Quaternionf().rotationY(yaw), new org.joml.Vector3f(size, size, size), new org.joml.Quaternionf())).result().ifPresent(value -> tag.put("transformation", value));
		if (bright) {
			net.minecraft.util.Brightness.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, net.minecraft.util.Brightness.FULL_BRIGHT).result()
				.ifPresent(value -> tag.put("brightness", value));
		}

		display.load(tag);
	}

	/**
	 * Dresses an item display as a strand of a garland: the item turned round the upright by yaw (radians) and stretched
	 * along its x to this length, held still (not to the eye), lit as by day if bright. Before its place.
	 */
	public static void dressStrand(net.minecraft.world.entity.Display.ItemDisplay display, net.minecraft.world.item.ItemStack stack, float yaw, float length, boolean bright) {
		net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
		tag.put("item", stack.save(display.registryAccess()));
		tag.putString("item_display", "fixed");
		tag.putString("billboard", "fixed");
		com.mojang.math.Transformation.EXTENDED_CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, new com.mojang.math.Transformation(new org.joml.Vector3f(),
			new org.joml.Quaternionf().rotationY(yaw), new org.joml.Vector3f(length, 1.0F, 1.0F), new org.joml.Quaternionf())).result().ifPresent(value -> tag.put("transformation", value));
		if (bright) {
			net.minecraft.util.Brightness.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, net.minecraft.util.Brightness.FULL_BRIGHT).result()
				.ifPresent(value -> tag.put("brightness", value));
		}

		display.load(tag);
	}

	/** The custom model data a garland's strand is shown by (1.21.1 has no item model component): fir_lights.json and tinsel.json here switch on it. */
	public static final int STRAND = 73_101;

	/** The custom model data an ornament hung on a fir is shown by: ornament_*.json here switch on it to the ..._hung model. */
	public static final int HUNG = 73_102;
}
