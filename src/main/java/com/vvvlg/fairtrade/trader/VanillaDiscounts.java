package com.vvvlg.fairtrade.trader;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.PriceFloor;
import com.vvvlg.fairtrade.core.PriceMath;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;

/**
 * What vanilla's discounts for a player at a villager come from, to show them one by one (see
 * {@link com.vvvlg.fairtrade.core.PriceFloor#breakdown}).
 *
 * @param reputation      the villager's reputation of the player, everything together
 * @param cured           the part of it for curing the villager from a zombie (the major positive gossip)
 * @param heroAmplifier   the player's Hero of the Village level, from 0; -1 without the effect
 * @param repeated        whether the player cured it again too soon, and the cure discount is off for now
 * @param stacked         the gratitude that doesn't count for a player who once cured it again too soon (see
 *                        {@link Cures#stackedGratitude})
 */
public record VanillaDiscounts(int reputation, int cured, int heroAmplifier, boolean repeated, int stacked) {
	public static VanillaDiscounts of(Villager villager, Player player) {
		MobEffectInstance hero = player.getEffect(MobEffects.HERO_OF_THE_VILLAGE);
		boolean repeated = Cures.penalized(villager, player.getUUID());
		// A cure fills both positive gossip slots. Leave trading, penalties and the hero effect intact.
		int cured = villager.getGossips().getReputation(player.getUUID(),
			type -> type == GossipType.MAJOR_POSITIVE || repeated && type == GossipType.MINOR_POSITIVE);
		int stacked = repeated ? 0 : Cures.stackedGratitude(villager, player.getUUID());
		return new VanillaDiscounts(villager.getPlayerReputation(player), cured, hero != null ? hero.getAmplifier() : -1, repeated, stacked);
	}

	/** The reputation that counts for the prices: without the cure while it is off, and without the stacked gratitude. */
	public int counted() {
		return this.reputation - this.removed();
	}

	private int removed() {
		return (this.repeated ? this.cured : 0) + this.stacked;
	}

	/** Remove what doesn't count before rounding the remaining reputation. Never edit the villager's actual gossip. */
	public int correction(float multiplier) {
		int removed = this.removed();
		return removed > 0 ? PriceFloor.reputationDiscount(this.reputation, multiplier) - PriceFloor.reputationDiscount(this.reputation - removed, multiplier) : 0;
	}

	public int surcharge(int base) {
		return repeated ? PriceMath.delta(base, 1.0 + ConfigManager.get().pricing.repeatCureMarkup) : 0;
	}
}
