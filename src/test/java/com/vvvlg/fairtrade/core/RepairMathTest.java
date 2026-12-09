package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.vvvlg.fairtrade.core.RepairMath.Material;

import org.junit.jupiter.api.Test;

class RepairMathTest {
	@Test
	void theNameTellsTheMaterial() {
		assertEquals(Material.NETHERITE, RepairMath.material("netherite_sword"));
		assertEquals(Material.DIAMOND, RepairMath.material("diamond_chestplate"));
		assertEquals(Material.IRON, RepairMath.material("iron_pickaxe"));
		assertEquals(Material.IRON, RepairMath.material("chainmail_boots"));
		assertEquals(Material.IRON, RepairMath.material("shears"));
		assertEquals(Material.CHEAP, RepairMath.material("wooden_axe"));
		assertEquals(Material.CHEAP, RepairMath.material("leather_helmet"));
		assertEquals(Material.CHEAP, RepairMath.material("golden_hoe"));
		assertEquals(Material.CHEAP, RepairMath.material("shield"));
		// Something the names don't tell: iron's price.
		assertEquals(Material.IRON, RepairMath.material("mace"));
	}

	@Test
	void thePriceFollowsTheWear() {
		assertEquals(12, RepairMath.price(1.0, 12, 1.0));
		assertEquals(6, RepairMath.price(0.5, 12, 1.0));
		assertEquals(1, RepairMath.price(0.01, 12, 1.0));
		// Rounded up: a little over a half is more than half the price.
		assertEquals(7, RepairMath.price(0.51, 12, 1.0));
		// A friend's discount and a scar's surcharge.
		assertEquals(6, RepairMath.price(1.0, 6, 0.95));
		assertEquals(9, RepairMath.price(1.0, 6, 1.5));
		assertEquals(1, RepairMath.price(0.0, 12, 1.0));
	}

	@Test
	void theTimeFollowsTheWearUpToTheMost() {
		assertEquals(6000, RepairMath.ticks(1.0, 6));
		assertEquals(3000, RepairMath.ticks(0.5, 6));
		assertEquals(RepairMath.MIN_TICKS, RepairMath.ticks(0.001, 6));
		assertEquals(1000, RepairMath.ticks(1.0, 1));
		assertEquals(1, RepairMath.hoursLeft(1));
		assertEquals(3, RepairMath.hoursLeft(2500));
	}
}
