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
 */
public record VanillaDiscounts(int reputation, int cured, int heroAmplifier, boolean repeated) {
	public static VanillaDiscounts of(Villager villager, Player player) {
		MobEffectInstance hero = player.getEffect(MobEffects.HERO_OF_THE_VILLAGE);
		boolean repeated = Cures.penalized(villager, player.getUUID());
		// A cure fills both positive gossip slots. Leave trading, penalties and the hero effect intact.
		int cured = villager.getGossips().getReputation(player.getUUID(),
			type -> type == GossipType.MAJOR_POSITIVE || repeated && type == GossipType.MINOR_POSITIVE);
		return new VanillaDiscounts(villager.getPlayerReputation(player), cured, hero != null ? hero.getAmplifier() : -1, repeated);
	}

	/** Remove the cure before rounding the remaining reputation. Never edit the villager's actual gossip. */
	public int correction(float multiplier) {
		return repeated ? PriceFloor.reputationDiscount(reputation, multiplier) - PriceFloor.reputationDiscount(reputation - cured, multiplier) : 0;
	}

	public int surcharge(int base) {
		return repeated ? PriceMath.delta(base, 1.0 + ConfigManager.get().pricing.repeatCureMarkup) : 0;
	}
}
