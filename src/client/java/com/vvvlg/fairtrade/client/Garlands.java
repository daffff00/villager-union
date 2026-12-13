package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.holiday.HolidayGarlands.Garland;
import com.vvvlg.fairtrade.network.GarlandsPayload;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The holiday garlands the server told of, and where each piece of them is drawn (GarlandDrawing, per version). */
public final class Garlands {
	private static final double SEEN = 64.0;
	/** The string's ends are a quarter of a block over the model's middle. */
	private static final double ENDS = 0.25;
	private static GarlandsPayload payload = new GarlandsPayload("", Identifier.withDefaultNamespace("overworld"), List.of());
	private static ItemStack look = ItemStack.EMPTY;

	private Garlands() {
	}

	/** One garland model: its middle, turned round y by so many degrees, at this size. */
	public record Piece(Vec3 at, float turn, float scale) {
	}

	public static void receive(GarlandsPayload now) {
		payload = now;
		Identifier item = now.item().isEmpty() ? null : Identifier.tryParse(now.item());
		look = item == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(item).map(ItemStack::new).orElse(ItemStack.EMPTY);
	}

	public static void clear() {
		receive(new GarlandsPayload("", payload.dimension(), List.of()));
	}

	/** The item a garland is drawn as. */
	public static ItemStack look() {
		return look;
	}

	/** The pieces to draw in this level, seen from here. */
	public static List<Piece> pieces(ClientLevel level, Vec3 eyes) {
		List<Piece> pieces = new ArrayList<>();
		if (look.isEmpty() || !ConfigManager.get().client.holidayGarlands || !level.dimension().identifier().equals(payload.dimension())) {
			return pieces;
		}

		for (Garland garland : payload.garlands()) {
			Vec3 middle = Vec3.atBottomCenterOf(garland.over());
			if (!middle.closerThan(eyes, SEEN)) {
				continue;
			}

			if (garland.roof() > 0) {
				pieces.add(new Piece(middle.add(0.0, garland.roof() - ENDS - 0.12, 0.0), garland.alongX() ? 0.0F : 90.0F, 1.0F));
				continue;
			}

			// Round the workstation's top edge, half the size: one piece a side.
			for (int side = 0; side < 4; side++) {
				double angle = Math.toRadians(side * 90.0);
				pieces.add(new Piece(middle.add(Math.sin(angle) * 0.57, 0.98 - ENDS / 2.0, Math.cos(angle) * 0.57), side * 90.0F, 0.52F));
			}
		}

		return pieces;
	}
}
