package com.vvvlg.fairtrade.holiday;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.DataFormat;
import com.vvvlg.fairtrade.core.HolidayMath;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trust.Elders;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.village.Villages;

import java.time.Year;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import org.jspecify.annotations.Nullable;

/**
 * The village's holiday gift (config {@code holidays.gifts}): once a holiday in each village, a player it knows (by the steps
 * the holiday's file gives gifts for, see {@link Holiday#gifts}) gets a wrapped parcel when a villager greets them on the
 * holiday: the village's elder, or any villager in a village without one. A right-click unwraps it into what the
 * holiday's loot table for the player's step gives. Vanilla items only (a green bundle), so it works with the mod's
 * content off and on clients without the mod. Who got the gift of which holiday is kept in the world.
 */
public final class HolidayGifts {
	/** Per player and village, the last holiday the player got that village's gift of: "file id@year it began". */
	private static final Attachment<Given> GIVEN = Platform.INSTANCE.attachment(FairTrade.id("holiday_gifts"), Given.CODEC);
	private static final String MARK = "fairtrade_holiday_gift";

	/**
	 * @param villages by "player@dimension@bell", the season of the holiday the player got the village's gift of (kept
	 *                 per player alone before 0.6.0 came out: those are let go)
	 */
	public record Given(Map<String, String> villages) {
		public static final Codec<Given> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("villages", Map.of()).forGetter(Given::villages)
		).apply(i, (format, villages) -> new Given(villages)));
	}

	private HolidayGifts() {
	}

	/** Registers the attachment: before any registry closes, or NeoForge refuses it. */
	public static void init() {
	}

	public static boolean enabled() {
		return Holidays.enabled() && ConfigManager.get().holidays.gifts && VillageTrust.enabled();
	}

	/** This time of the holiday: its file and the year it began, so the next year's gives a gift again. */
	static String season(HolidayManager.Entry entry) {
		return entry.id() + "@" + entry.holiday().window().season(Holidays.today(), Year.now().getValue());
	}

	/** The key of a player at a village in what is kept. */
	private static String key(ServerLevel level, BlockPos bell, UUID player) {
		return player + "@" + level.dimension().identifier() + "@" + bell.asLong();
	}

	/** Whether the player got this village's gift of the holiday that is on; true when none is on. */
	public static boolean received(ServerLevel level, BlockPos bell, UUID player) {
		HolidayManager.Entry entry = Holidays.activeEntry();
		return entry == null
			|| season(entry).equals(GIVEN.getOrElse(level.getServer().overworld(), new Given(Map.of())).villages().get(key(level, bell, player)));
	}

	/** Whether a village that knows the player still has a gift for them, of the holiday that is on. */
	public static boolean waiting(ServerPlayer player) {
		Holiday holiday = Holidays.active();
		return holiday != null && enabled() && VillageTrust.known(player).stream()
			.anyMatch(known -> HolidayMath.gift(holiday.gifts(), known.view().step()) != null && !received(known.level(), known.bell(), player.getUUID()));
	}

	/** Forgets who got gifts, so everyone gets one again (the debug command); how many gifts were forgotten. */
	public static int forget(MinecraftServer server) {
		int count = GIVEN.getOrElse(server.overworld(), new Given(Map.of())).villages().size();
		GIVEN.remove(server.overworld());
		return count;
	}

	/** The loot table of the gift the player gets of the holiday that is on, by their step in this village; null for none. */
	public static @Nullable Identifier table(ServerLevel level, BlockPos bell, ServerPlayer player) {
		Holiday holiday = Holidays.active();
		VillageTrust.View view = holiday != null ? VillageTrust.view(level, bell, player) : null;
		return view != null ? HolidayMath.gift(holiday.gifts(), view.step()) : null;
	}

	/** Whether this villager hands the village's gifts: its elder, or anyone in a village without one. */
	public static boolean hands(Villager villager, ServerLevel level, BlockPos bell) {
		return !Elders.enabled() || Elders.at(level, bell) == null || Elders.isElder(villager, level);
	}

	/**
	 * A villager of the village at the bell greeted the player warmly: on a holiday, if it hands the gifts and the player
	 * has none of this holiday yet, it gives one. True if it did.
	 */
	public static boolean greeted(Villager villager, ServerLevel level, BlockPos bell, ServerPlayer player) {
		HolidayManager.Entry entry = enabled() ? Holidays.activeEntry() : null;
		if (entry == null || !hands(villager, level, bell) || received(level, bell, player.getUUID())) {
			return false;
		}

		Identifier table = table(level, bell, player);
		if (table == null) {
			return false;
		}

		// Last holidays' gifts are let go: only this one's are kept.
		String season = season(entry);
		Map<String, String> given = new HashMap<>(GIVEN.getOrElse(level.getServer().overworld(), new Given(Map.of())).villages());
		given.values().removeIf(kept -> !kept.equals(season));
		given.put(key(level, bell, player.getUUID()), season);
		GIVEN.set(level.getServer().overworld(), new Given(given));
		give(level, player, item(entry.holiday(), table, level.getRandom().nextInt(), villager.getName(), level, bell));
		villager.makeSound(SoundEvents.VILLAGER_CELEBRATE);
		level.sendParticles(player, ParticleTypes.FIREWORK, false, false, villager.getX(), villager.getEyeY() + 0.4, villager.getZ(), 12, 0.4, 0.3, 0.4, 0.05);
		player.sendSystemMessage(ServerText.tr("fairtrade.holiday.gift.given", villager.getName(), ServerText.tr(entry.holiday().name()))
			.withStyle(ChatFormatting.GOLD));
		FairTrade.debug("{} at {} gave {} the holiday gift {}", villager.getName().getString(), bell, player.getScoreboardName(), table);
		return true;
	}

	/** The wrapped gift: unwraps into a roll of the loot table with this seed. */
	public static ItemStack item(Holiday holiday, Identifier table, int seed, Component giver, ServerLevel level, BlockPos bell) {
		ItemStack stack = new ItemStack(Items.DYED_BUNDLE.green());
		// Not a bundle to put things in: what is inside is the gift's own.
		stack.remove(DataComponents.BUNDLE_CONTENTS);
		CompoundTag data = new CompoundTag();
		data.putString("table", table.toString());
		data.putInt("seed", seed);
		CompoundTag tag = new CompoundTag();
		tag.put(MARK, data);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		stack.set(DataComponents.MAX_STACK_SIZE, 1);
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		stack.set(DataComponents.ITEM_NAME, ServerText.tr("fairtrade.holiday.gift.name", ServerText.tr(holiday.name())).withStyle(ChatFormatting.GOLD));
		stack.set(DataComponents.LORE, new ItemLore(List.of(
			ServerText.tr("fairtrade.gift.of_village", giver, Villages.whose(level, bell), Villages.at(bell)).withStyle(ChatFormatting.GRAY),
			ServerText.tr("fairtrade.gift.how").withStyle(ChatFormatting.DARK_GRAY))));
		return stack;
	}

	private record Contents(Identifier table, int seed) {
	}

	/** What the gift unwraps into, or null if the stack isn't one. */
	private static @Nullable Contents contents(ItemStack stack) {
		CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
		if (custom == null || !stack.is(Items.DYED_BUNDLE.green())) {
			return null;
		}

		Optional<CompoundTag> data = custom.copyTag().getCompound(MARK);
		if (data.isEmpty()) {
			return null;
		}

		Identifier table = Identifier.tryParse(data.get().getStringOr("table", ""));
		return table != null ? new Contents(table, data.get().getIntOr("seed", 0)) : null;
	}

	/** Whether the stack is a holiday gift; for tests. */
	public static boolean isGift(ItemStack stack) {
		return contents(stack) != null;
	}

	/** What the gift unwraps into for this player, without unwrapping it; for tests. */
	public static List<ItemStack> unwrap(ServerLevel level, Player player, ItemStack stack) {
		Contents contents = contents(stack);
		if (contents == null) {
			return List.of();
		}

		LootTable table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, contents.table()));
		LootParams params = new LootParams.Builder(level)
			.withParameter(LootContextParams.ORIGIN, player.position())
			.withParameter(LootContextParams.THIS_ENTITY, player)
			.create(LootContextParamSets.GIFT);
		return new ArrayList<>(table.getRandomItems(params, contents.seed()));
	}

	/** Puts the stack into the player's inventory, at their feet if it is full. */
	private static void give(ServerLevel level, ServerPlayer player, ItemStack stack) {
		if (!player.getInventory().add(stack)) {
			level.addFreshEntity(new ItemEntity(level, player.getX(), player.getY(), player.getZ(), stack));
		}
	}

	/** A right-click with the gift in hand unwraps it. */
	public static InteractionResult onUseItem(Player player, Level level, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.isSpectator() || contents(stack) == null) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
			List<ItemStack> inside = unwrap(serverLevel, player, stack);
			// Gone once unwrapped, in creative mode too.
			stack.shrink(1);
			List<Component> names = new ArrayList<>();
			for (ItemStack item : inside) {
				if (item.isEmpty()) {
					continue;
				}

				names.add(item.getCount() > 1 ? ServerText.tr("fairtrade.gift.item", item.getHoverName(), item.getCount()) : item.getHoverName());
				give(serverLevel, serverPlayer, item);
			}

			level.playSound(null, player.blockPosition(), SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, 1.0F, 1.0F);
			serverLevel.sendParticles(ParticleTypes.FIREWORK, player.getX(), player.getEyeY() - 0.3, player.getZ(), 16, 0.4, 0.3, 0.4, 0.05);
			serverPlayer.sendSystemMessage(names.isEmpty() ? ServerText.tr("fairtrade.holiday.gift.empty").withStyle(ChatFormatting.GRAY)
				: ServerText.tr("fairtrade.gift.unwrapped", ComponentUtils.formatList(names, Component.literal(", "))).withStyle(ChatFormatting.GREEN));
		}

		return InteractionResult.SUCCESS;
	}
}
