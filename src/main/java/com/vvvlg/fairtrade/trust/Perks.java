package com.vvvlg.fairtrade.trust;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.speech.Speech;
import com.vvvlg.fairtrade.speech.SpeechLines;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.phys.AABB;

/**
 * What a step with the village gives a player, each from its own step (config {@code perks}): special orders cost
 * less, then are made faster; the village's iron golem goes for a monster that attacks the player; a trade tells the
 * player where in the village the same is sold cheaper. All personal: another player in the same village gets what
 * their own step gives.
 */
public final class Perks {
	/** Blocks around a player in which monsters after them are looked for. */
	private static final double ATTACKERS = 16.0;
	/** A golem nearer than this is set on the monster; further off it walks there first (it drops a target too far off). */
	private static final double SET_ON = 14.0;
	/** Blocks around a player in which their village's bell is looked for. */
	private static final int BELL_RADIUS = 64;
	private static final int TICKS_PER_MINUTE = 1200;
	/** Golems leave creepers alone, as in the game. */
	private static final Identifier CREEPER = Identifier.withDefaultNamespace("creeper");

	/** When each player may next get a tip from each villager: player and villager UUIDs to game time. */
	private static final Map<String, Long> TIPPED = new HashMap<>();

	private Perks() {
	}

	public static void clear() {
		TIPPED.clear();
	}

	private static FairTradeConfig.@Nullable Perks config() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.perks.enabled && VillageTrust.enabled() ? config.perks : null;
	}

	/** The player's step with the villager's village; null without a village. */
	private static TrustMath.@Nullable Step step(Villager villager, ServerLevel level, Player player) {
		BlockPos bell = Laws.bellOf(villager, level);
		VillageTrust.View view = bell != null ? VillageTrust.view(level, bell, player) : null;
		return view != null ? view.step() : null;
	}

	private static boolean reaches(TrustMath.@Nullable Step step, TrustMath.Step from) {
		return step != null && step != TrustMath.Step.OUTCAST && step.ordinal() >= from.ordinal();
	}

	/** What a special order from this master costs the player, as a share of its price: less from the configured step. */
	public static double orderPrice(Villager villager, ServerLevel level, Player player) {
		FairTradeConfig.Perks config = config();
		return config != null && reaches(step(villager, level, player), config.orderDiscountFrom) ? 1.0 - config.orderDiscount : 1.0;
	}

	/** How long a special order from this master takes for the player, as a share of its time: less from the configured step. */
	public static double orderTime(Villager villager, ServerLevel level, Player player) {
		FairTradeConfig.Perks config = config();
		return config != null && reaches(step(villager, level, player), config.orderFasterFrom) ? 1.0 - config.orderFaster : 1.0;
	}

	// ---- The golem ------------------------------------------------------------------------------------------------------

	/** Once a second: a golem near a trusted player goes for the monsters after them. */
	public static void tick(MinecraftServer server) {
		FairTradeConfig.Perks config = config();
		if (config == null || server.getTickCount() % 20 != 0) {
			return;
		}

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!player.isSpectator() && !player.isCreative() && player.isAlive()) {
				defend(player.level(), player, config);
			}
		}
	}

	/** Sets the village's nearest free golem on the nearest monster after the player, if their step has it. */
	public static boolean defend(ServerLevel level, ServerPlayer player, FairTradeConfig.Perks config) {
		List<Mob> attackers = level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(ATTACKERS),
			mob -> mob instanceof Enemy && mob.isAlive() && mob.getTarget() == player && !CREEPER.equals(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType())));
		if (attackers.isEmpty()) {
			return false;
		}

		BlockPos bell = Markets.nearestBell(level, player.blockPosition(), BELL_RADIUS);
		VillageTrust.View view = bell != null ? VillageTrust.view(level, bell, player) : null;
		if (view == null || !reaches(view.step(), config.golemFrom)) {
			return false;
		}

		for (Mob attacker : attackers) {
			if (level.getEntitiesOfClass(IronGolem.class, attacker.getBoundingBox().inflate(config.golemRadius), golem -> golem.getTarget() == attacker)
				.size() > 0) {
				continue;
			}

			IronGolem golem = level.getEntitiesOfClass(IronGolem.class, attacker.getBoundingBox().inflate(config.golemRadius),
					candidate -> candidate.isAlive() && (candidate.getTarget() == null || !candidate.getTarget().isAlive()))
				.stream().min((a, b) -> Double.compare(a.distanceToSqr(attacker), b.distanceToSqr(attacker))).orElse(null);
			if (golem == null) {
				continue;
			}

			if (golem.distanceTo(attacker) <= SET_ON) {
				golem.setTarget(attacker);
			} else {
				golem.getNavigation().moveTo(attacker, 1.0);
			}

			return true;
		}

		return false;
	}

	// ---- The tip --------------------------------------------------------------------------------------------------------

	/** A cheaper offer elsewhere: who sells it, what it costs there and here. */
	public record Tip(Villager seller, ItemStack item, int price, int here) {
	}

	/** The trade opened: a player of the configured step is told, in chat, where in the village the same is sold cheaper. */
	public static void onTradeStart(Villager villager, ServerLevel level, ServerPlayer player) {
		Tip tip = tipFor(villager, level, player);
		if (tip == null) {
			return;
		}

		BlockPos at = tip.seller().blockPosition();
		// In chat, words or not: the trading screen is open, and the player reads it after.
		Speech.tellInChat(player, Speech.line(villager, Speech.pick(SpeechLines.TIP, villager.getRandom(), tip.seller().getDisplayName(),
			tip.item().getHoverName(), at.getX(), at.getZ(), tip.price(), tip.here())).tone(ChatFormatting.AQUA));
	}

	/** The tip the player gets from this trade: null below the configured step, or told a moment ago, or nothing is cheaper. */
	public static @Nullable Tip tipFor(Villager villager, ServerLevel level, ServerPlayer player) {
		FairTradeConfig.Perks config = config();
		if (config == null || !reaches(step(villager, level, player), config.tipFrom)) {
			return null;
		}

		String key = player.getStringUUID() + villager.getStringUUID();
		Long until = TIPPED.get(key);
		long now = level.getGameTime();
		if (until != null && now < until) {
			return null;
		}

		Tip tip = tip(villager, level, config.tipRadius);
		if (tip != null) {
			TIPPED.put(key, now + (long) config.tipCooldownMinutes * TICKS_PER_MINUTE);
		}

		return tip;
	}

	/**
	 * The biggest saving on what the villager sells for emeralds: the same thing (with the same enchantments and the
	 * like) sold by another trader of its village, at a lower base price. Null if nobody sells anything cheaper.
	 */
	public static @Nullable Tip tip(Villager villager, ServerLevel level, double radius) {
		BlockPos bell = Laws.bellOf(villager, level);
		if (bell == null) {
			return null;
		}

		List<Villager> others = level.getEntitiesOfClass(Villager.class, new AABB(villager.blockPosition()).inflate(radius),
			other -> other != villager && other.isAlive() && !other.isBaby() && bell.equals(Laws.bellOf(other, level)));
		Tip best = null;
		for (MerchantOffer offer : villager.getOffers()) {
			if (!sells(offer)) {
				continue;
			}

			int here = offer.getBaseCostA().getCount();
			for (Villager other : others) {
				for (MerchantOffer theirs : other.getOffers()) {
					if (!sells(theirs) || theirs.isOutOfStock() || theirs.getResult().getCount() != offer.getResult().getCount()
						|| !ItemStack.isSameItemSameComponents(theirs.getResult(), offer.getResult())
						|| !ItemStack.isSameItemSameComponents(theirs.getCostB(), offer.getCostB()) || theirs.getCostB().getCount() > offer.getCostB().getCount()) {
						continue;
					}

					int price = theirs.getBaseCostA().getCount();
					if (price < here && (best == null || here - price > best.here() - best.price())) {
						best = new Tip(other, theirs.getResult(), price, here);
					}
				}
			}
		}

		return best;
	}

	/** The villager sells something for emeralds (not buys for them). */
	private static boolean sells(MerchantOffer offer) {
		return offer.getBaseCostA().is(Items.EMERALD) && !offer.getResult().is(Items.EMERALD) && !offer.getResult().isEmpty();
	}
}
