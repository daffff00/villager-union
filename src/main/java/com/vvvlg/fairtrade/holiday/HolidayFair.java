package com.vvvlg.fairtrade.holiday;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * The fair at a village's bell: a holiday's (config {@code holidays.fair}), once a day while the holiday lasts, or a
 * town's own on the last day of its month ({@link TownFairs}); a day has one of them, the holiday's goes first. In the
 * fair's hours a couple of wandering traders come to the bell when a player is near, each with a wandering trader's
 * wares, one of them swapped for a rare offer from the fair's file, and leave in the evening (vanilla's despawn delay,
 * so a restart doesn't keep them). They carry a tag and the fair's hat; ordinary wandering traders are left as they
 * are. The day of the last fair is kept on the bell.
 */
public final class HolidayFair {
	/** On every fair trader. */
	public static final String TAG = "fairtrade_fair";
	private static final Attachment<Holidays.Rung> HELD = Platform.INSTANCE.attachment(FairTrade.id("holiday_fair"), Holidays.Rung.CODEC);
	private static final int UPDATE_INTERVAL = 20;
	private static final long DAY = 24000L;
	/** Blocks from the bell the traders stand, at most. */
	private static final int SPREAD = 4;

	/**
	 * One offer of the fair: emeralds for an item, or for a roll of a loot table (an enchanted book, say).
	 *
	 * @param item  what is sold, "minecraft:totem_of_undying"; ignored with {@code loot}
	 * @param count how many of it
	 * @param loot  a loot table to roll for what is sold instead, "" for none
	 * @param price emeralds, up to two stacks: over 64, the rest is asked in the second slot
	 * @param uses  how many times it sells at one fair
	 */
	public record Offer(String item, int count, String loot, int price, int uses) {
		public static final Codec<Offer> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.optionalFieldOf("item", "").forGetter(Offer::item),
			Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(Offer::count),
			Codec.STRING.optionalFieldOf("loot", "").forGetter(Offer::loot),
			Codec.intRange(1, 2 * 64).fieldOf("price").forGetter(Offer::price),
			Codec.intRange(1, 64).optionalFieldOf("uses", 1).forGetter(Offer::uses)
		).apply(i, Offer::new));
	}

	private HolidayFair() {
	}

	/** Registers the attachment: before any registry closes, or NeoForge refuses it. */
	public static void init() {
	}

	public static boolean enabled() {
		return Holidays.enabled() && ConfigManager.get().holidays.fair;
	}

	public static boolean isFair(Entity entity) {
		return entity.entityTags().contains(TAG);
	}

	/** Ticks of the day (0 is 6:00) of an hour on the clock from 6 to 24, 8 for 8:00. */
	static long hourTicks(int hour) {
		return (hour - 6) * 1000L;
	}

	/** The fair of the holiday that is on, the same for every bell; null without one. */
	private static @Nullable Fair ofHoliday() {
		Holiday holiday = enabled() ? Holidays.active() : null;
		return holiday != null && !holiday.fair().isEmpty() ? Fair.of(holiday, ConfigManager.get().holidays.fairTraders) : null;
	}

	/** Every tick of a villager: once a second, in the fair's hours of a day that has one, opens its village's fair if it hasn't today. */
	public static void tick(Villager villager, ServerLevel level) {
		if ((villager.tickCount + villager.getId()) % UPDATE_INTERVAL != 0) {
			return;
		}

		long time = Math.floorMod(level.getOverworldClockTime(), DAY);
		if (!hours(time) || late(time)) {
			return;
		}

		Fair feast = ofHoliday();
		if (feast == null && !TownFairs.anyToday(level)) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		if (bell == null || !(level.getBlockEntity(bell) instanceof BellBlockEntity entity) || Holidays.nobodyNear(level, bell)) {
			return;
		}

		long today = Days.today(level);
		Holidays.Rung last = HELD.get(entity);
		if (last != null && last.day() == today) {
			return;
		}

		Fair fair = feast != null ? feast : TownFairs.today(level, bell);
		if (fair == null) {
			return;
		}

		HELD.set(entity, new Holidays.Rung(today));
		entity.setChanged();
		open(level, bell, fair, (int) (hourTicks(ConfigManager.get().holidays.fairUntil) - time));
	}

	/** Forgets the day of the bell's last fair, so it opens again today: for tests and the debug command. */
	public static void forget(ServerLevel level, BlockPos bell) {
		if (level.getBlockEntity(bell) instanceof BellBlockEntity entity) {
			HELD.remove(entity);
		}
	}

	/** The fair comes to the bell now, whatever the hour (a command), and stays until a fair closes, at least an hour. */
	public static int openNow(ServerLevel level, BlockPos bell, Fair fair) {
		long left = hourTicks(ConfigManager.get().holidays.fairUntil) - Math.floorMod(level.getOverworldClockTime(), DAY);
		return open(level, bell, fair, (int) Math.max(DAY / 24, left));
	}

	/** The fair comes to the bell and stays this many ticks; how many traders came. */
	public static int open(ServerLevel level, BlockPos bell, Fair fair, int ticks) {
		RandomSource random = level.getRandom();
		List<Offer> pool = new ArrayList<>(fair.offers());
		Collections.shuffle(pool, new java.util.Random(random.nextLong()));
		int traders = Math.min(fair.traders(), pool.size());
		int came = 0;
		for (int i = 0; i < traders; i++) {
			MerchantOffer offer = offer(level, bell, pool.get(i));
			BlockPos at = spot(level, bell, random);
			WanderingTrader trader = offer != null && at != null ? EntityTypes.WANDERING_TRADER.create(level, EntitySpawnReason.EVENT) : null;
			if (trader == null) {
				continue;
			}

			trader.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random.nextFloat() * 360.0F, 0.0F);
			// A wandering trader's own wares, its last one (vanilla's rarer pick) swapped for the fair's rare thing.
			List<MerchantOffer> offers = trader.getOffers();
			if (offers.isEmpty()) {
				offers.add(offer);
			} else {
				offers.set(offers.size() - 1, offer);
			}
			trader.setDespawnDelay(Math.max(1, ticks));
			trader.setWanderTarget(bell);
			ItemStack hat = hat(fair.hat());
			if (!hat.isEmpty()) {
				// A real item on its head, seen by every client; it goes with the trader and never drops.
				trader.setItemSlot(EquipmentSlot.HEAD, hat);
				trader.setDropChance(EquipmentSlot.HEAD, 0.0F);
			}

			trader.addTag(TAG);
			level.addFreshEntity(trader);
			level.sendParticles(ParticleTypes.FIREWORK, trader.getX(), trader.getY() + 1.0, trader.getZ(), 16, 0.3, 0.5, 0.3, 0.05);
			came++;
		}

		if (came > 0) {
			level.playSound(null, bell, SoundEvents.WANDERING_TRADER_YES, SoundSource.NEUTRAL, 1.0F, 1.0F);
			Vec3 center = Vec3.atCenterOf(bell);
			for (ServerPlayer player : level.players()) {
				if (player.position().closerThan(center, Holidays.NEWS_RADIUS)) {
					player.sendOverlayMessage(ServerText.tr(fair.opened(), ServerText.tr(fair.name())).withStyle(ChatFormatting.GOLD));
				}
			}

			FairTrade.debug("The fair came to the bell at {}: {} traders", bell, came);
		}

		return came;
	}

	/** The holiday's hat as an item, or empty if it has none (or the mod's content is off). */
	public static ItemStack hat(Holiday holiday) {
		return hat(holiday.hat());
	}

	private static ItemStack hat(String hat) {
		Identifier id = hat.isEmpty() ? null : Identifier.tryParse(hat);
		Optional<Item> item = id != null ? BuiltInRegistries.ITEM.getOptional(id) : Optional.empty();
		return item.isEmpty() || item.get() == Items.AIR ? ItemStack.EMPTY : new ItemStack(item.get());
	}

	/** The trade of an offer of the fair; null if what it sells doesn't exist. */
	public static @Nullable MerchantOffer offer(ServerLevel level, BlockPos bell, Offer offer) {
		ItemStack sold = sold(level, bell, offer);
		if (sold.isEmpty()) {
			return null;
		}

		// Over a stack of emeralds: the rest in the second slot.
		int first = Math.min(offer.price(), 64);
		Optional<ItemCost> second = offer.price() > first ? Optional.of(new ItemCost(Items.EMERALD, offer.price() - first)) : Optional.empty();
		return new MerchantOffer(new ItemCost(Items.EMERALD, first), second, sold, offer.uses(), 0, 0.0F);
	}

	private static ItemStack sold(ServerLevel level, BlockPos bell, Offer offer) {
		Identifier loot = offer.loot().isEmpty() ? null : Identifier.tryParse(offer.loot());
		if (loot != null) {
			LootTable table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, loot));
			LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(bell)).create(LootContextParamSets.CHEST);
			List<ItemStack> rolled = table.getRandomItems(params);
			return rolled.isEmpty() ? ItemStack.EMPTY : rolled.get(0);
		}

		Identifier id = Identifier.tryParse(offer.item());
		Optional<Item> item = id != null ? BuiltInRegistries.ITEM.getOptional(id) : Optional.empty();
		return item.isEmpty() || item.get() == Items.AIR ? ItemStack.EMPTY : new ItemStack(item.get(), offer.count());
	}

	/** A place to stand near the bell: air for two blocks over something solid. */
	private static @Nullable BlockPos spot(ServerLevel level, BlockPos bell, RandomSource random) {
		for (int tries = 0; tries < 24; tries++) {
			BlockPos column = bell.offset(random.nextIntBetweenInclusive(-SPREAD, SPREAD), 0, random.nextIntBetweenInclusive(-SPREAD, SPREAD));
			for (int dy = 2; dy >= -3; dy--) {
				BlockPos at = column.above(dy);
				if (level.getBlockState(at).isAir() && level.getBlockState(at.above()).isAir() && level.getBlockState(at.below()).isSolid()) {
					return at;
				}
			}
		}

		return null;
	}

	/**
	 * Too late in the fair's hours for it to open: in its last hour (in the last half of a fair shorter than two hours),
	 * so that its traders don't come only to leave again at once.
	 */
	static boolean late(long clockTime) {
		FairTradeConfig.Holidays config = ConfigManager.get().holidays;
		long until = hourTicks(config.fairUntil);
		long least = Math.min(DAY / 24, (until - hourTicks(config.fairFrom)) / 2);
		return until - Math.floorMod(clockTime, DAY) < least;
	}

	/** Whether the clock is in the fair's hours. */
	public static boolean hours(long clockTime) {
		FairTradeConfig.Holidays config = ConfigManager.get().holidays;
		long time = Math.floorMod(clockTime, DAY);
		return time >= hourTicks(config.fairFrom) && time < hourTicks(config.fairUntil);
	}
}
