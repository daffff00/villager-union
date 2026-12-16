package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

import org.jspecify.annotations.Nullable;

/**
 * The modules on a union tablet: put on and taken off in the inventory as papers are ({@link TabletItem}), kept in the
 * tablet's custom data in the order they were put on, with the redstone left in the lamp, in seconds of light.
 */
public final class TabletModules {
	private static final String MARK = "fairtrade_modules";
	private static final String ON = "on";
	private static final String CHARGE = "charge";
	/** The lamp in a hand burns its redstone in steps of so many seconds: each step rewrites the tablet. */
	public static final int BURN_SECONDS = 5;
	/** The lamp comes on where the world's light is less than this. */
	private static final int DUSK = 8;

	private TabletModules() {
	}

	// ---- What is on it -----------------------------------------------------------------------------------------------

	private static CompoundTag data(ItemStack tablet) {
		CustomData custom = tablet.get(DataComponents.CUSTOM_DATA);
		return custom != null ? custom.copyTag().getCompoundOrEmpty(MARK) : new CompoundTag();
	}

	/** The modules on it, in the order they were put on. */
	public static List<TabletModule> on(ItemStack tablet) {
		List<TabletModule> modules = new ArrayList<>();
		CompoundTag data = data(tablet);
		for (String key : data.getStringOr(ON, "").split(",")) {
			TabletModule module = TabletModule.byKey(key);
			if (module != null && !modules.contains(module)) {
				modules.add(module);
			}
		}

		return modules;
	}

	public static boolean has(ItemStack tablet, TabletModule module) {
		return FairTradeContent.isUnionTablet(tablet) && on(tablet).contains(module);
	}

	/** The light left in the lamp, in seconds. */
	public static int charge(ItemStack tablet) {
		CompoundTag data = data(tablet);
		return Math.max(0, data.getIntOr(CHARGE, 0));
	}

	/** How bright the tablet's own lamp is, as a light level; 0 with none, or with one out of redstone. */
	public static int light(ItemStack tablet) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		List<TabletModule> modules = on(tablet);
		if (modules.contains(TabletModule.LAMP)) {
			return charge(tablet) > 0 ? config.tabletLampLight : 0;
		}

		return modules.contains(TabletModule.GLOW_LAMP) ? config.tabletGlowLight : 0;
	}

	// ---- The antenna's bell ------------------------------------------------------------------------------------------

	private static final String LINKED = "fairtrade_linked_bell";

	/** The antenna remembers this bell (the tablet was read at it); nothing without an antenna, or if it is the same. */
	public static void link(ItemStack tablet, ServerLevel level, BlockPos bell) {
		if (!has(tablet, TabletModule.LINK) || bell.equals(linked(tablet, level))) {
			return;
		}

		CustomData.update(DataComponents.CUSTOM_DATA, tablet, tag -> {
			CompoundTag data = new CompoundTag();
			data.putLong("pos", bell.asLong());
			data.putString("world", level.dimension().identifier().toString());
			tag.put(LINKED, data);
		});
	}

	/** The bell the antenna remembers, if it is in this world; null without an antenna or one. */
	public static @Nullable BlockPos linked(ItemStack tablet, ServerLevel level) {
		CustomData custom = tablet.get(DataComponents.CUSTOM_DATA);
		if (custom == null || !has(tablet, TabletModule.LINK)) {
			return null;
		}

		CompoundTag data = custom.copyTag().getCompoundOrEmpty(LINKED);
		return data.contains("pos") && data.getStringOr("world", "").equals(level.dimension().identifier().toString())
			? BlockPos.of(data.getLongOr("pos", 0L)) : null;
	}

	/** The first tablet with this module in the inventory; EMPTY if there is none. The stack itself. */
	public static ItemStack find(Inventory inventory, TabletModule module) {
		return find(inventory, stack -> has(stack, module));
	}

	private static ItemStack find(Inventory inventory, Predicate<ItemStack> wanted) {
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (wanted.test(inventory.getItem(slot))) {
				return inventory.getItem(slot);
			}
		}

		return ItemStack.EMPTY;
	}

	// ---- Putting on, taking off ------------------------------------------------------------------------------------------

	private static void save(ItemStack tablet, List<TabletModule> modules, int charge) {
		CustomData.update(DataComponents.CUSTOM_DATA, tablet, tag -> {
			if (modules.isEmpty()) {
				tag.remove(MARK);
				return;
			}

			CompoundTag data = new CompoundTag();
			data.putString(ON, String.join(",", modules.stream().map(TabletModule::key).toList()));
			if (charge > 0) {
				data.putInt(CHARGE, charge);
			}

			tag.put(MARK, data);
		});
		TabletSheets.refresh(tablet);
	}

	/** Puts one of the stack on the tablet, if it is a module and there isn't one like it yet. */
	public static boolean putOn(ItemStack tablet, ItemStack stack) {
		TabletModule module = FairTradeContent.tabletModule(stack);
		List<TabletModule> modules = on(tablet);
		if (module == null || modules.contains(module) || module.lamp() && modules.stream().anyMatch(TabletModule::lamp)) {
			return false;
		}

		// A lamp taken off with redstone in it has kept it.
		int charge = module == TabletModule.LAMP ? charge(stack) : charge(tablet);
		stack.shrink(1);
		modules.add(module);
		save(tablet, modules, charge);
		return true;
	}

	/** Takes the module put on last off the tablet; EMPTY if there is none. */
	public static ItemStack takeOff(ItemStack tablet) {
		List<TabletModule> modules = on(tablet);
		return modules.isEmpty() ? ItemStack.EMPTY : takeOff(tablet, modules.getLast());
	}

	/** Takes this module off the tablet (the modules screen); EMPTY if it isn't on. */
	public static ItemStack takeOff(ItemStack tablet, TabletModule module) {
		List<TabletModule> modules = on(tablet);
		if (!modules.remove(module)) {
			return ItemStack.EMPTY;
		}

		int charge = charge(tablet);
		ItemStack taken = FairTradeContent.tabletModule(module);
		if (module == TabletModule.LAMP) {
			if (charge > 0) {
				CompoundTag data = new CompoundTag();
				data.putInt(CHARGE, charge);
				CustomData.update(DataComponents.CUSTOM_DATA, taken, tag -> tag.put(MARK, data));
			}

			charge = 0;
		}

		save(tablet, modules, charge);
		return taken;
	}

	/** Feeds the lamp as much of this redstone dust as goes in; false when none does. */
	public static boolean feed(ItemStack tablet, ItemStack dust) {
		if (!isFuel(tablet, dust)) {
			return false;
		}

		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		int each = config.tabletLampMinutes * 60;
		int charge = charge(tablet);
		int count = Math.min(dust.getCount(), (config.tabletLampDust * each - charge) / each);
		if (count <= 0) {
			return false;
		}

		dust.shrink(count);
		save(tablet, on(tablet), charge + count * each);
		return true;
	}

	/** Redstone dust, and a tablet with a lamp to feed with it. */
	public static boolean isFuel(ItemStack tablet, ItemStack stack) {
		return stack.is(Items.REDSTONE) && has(tablet, TabletModule.LAMP);
	}

	// ---- What the model and the tooltip show -----------------------------------------------------------------------------

	/**
	 * The flags the tablet's model reads: the first seven modules in their order, whether the lamp is lit, then the
	 * antenna (it came later: the lamp's flag keeps its place for tablets saved before).
	 */
	static List<Boolean> flags(ItemStack tablet) {
		List<TabletModule> modules = on(tablet);
		List<Boolean> flags = new ArrayList<>();
		for (TabletModule module : TabletModule.values()) {
			if (module != TabletModule.LINK) {
				flags.add(modules.contains(module));
			}
		}

		flags.add(modules.contains(TabletModule.LAMP) && charge(tablet) > 0);
		flags.add(modules.contains(TabletModule.LINK));
		return modules.isEmpty() ? List.of() : flags;
	}

	/** A line for each under the tablet's name; the lamp's says for how long it has light. */
	static List<Component> lines(ItemStack tablet) {
		List<Component> lines = new ArrayList<>();
		for (TabletModule module : on(tablet)) {
			MutableComponent name = Component.translatable("item.fairtrade.tablet_" + module.key());
			if (module == TabletModule.LAMP) {
				int minutes = (charge(tablet) + 59) / 60;
				name = minutes > 0 ? Component.translatable("fairtrade.tablet.lamp.left", name, minutes) : Component.translatable("fairtrade.tablet.lamp.empty", name);
			}

			lines.add(Component.literal("+ ").append(name).withStyle(style -> style.withItalic(false)).withStyle(ChatFormatting.AQUA));
		}

		return lines;
	}

	// ---- The lamp burns --------------------------------------------------------------------------------------------------

	/** Every {@link #BURN_SECONDS}: the lamp of a tablet in a hand burns its redstone, where it is dark. */
	public static void burn(ServerPlayer player) {
		for (InteractionHand hand : InteractionHand.values()) {
			ItemStack tablet = player.getItemInHand(hand);
			if (has(tablet, TabletModule.LAMP) && charge(tablet) > 0 && !player.isCreative() && dark(player)) {
				save(tablet, on(tablet), Math.max(0, charge(tablet) - BURN_SECONDS));
			}
		}
	}

	/** Whether it is dark enough where the player's eyes are for the lamp to come on. */
	public static boolean dark(Player holder) {
		return holder.level().getMaxLocalRawBrightness(holder.blockPosition().above()) < DUSK;
	}
}
