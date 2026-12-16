package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.version.VersionBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;


import org.jspecify.annotations.Nullable;

/**
 * The ornaments of the firs ({@link FirBlock}): balls, a candy cane and the star, found in stockings and gifts. Hung on
 * a fir they are vanilla item displays round it, each tagged with the fir and its place on it: no block entity, and
 * every loader and version draws them alike. The places are rings round the cone, the star on top.
 */
public final class Ornaments {
	/** The ornaments, in the order of their items. */
	public enum Kind {
		RED("ornament_red"),
		GOLD("ornament_gold"),
		BLUE("ornament_blue"),
		SILVER("ornament_silver"),
		CANE("ornament_cane"),
		STAR("tree_star");

		private final ResourceKey<Item> item;

		Kind(String key) {
			this.item = ResourceKey.create(Registries.ITEM, FairTrade.id(key));
		}

		public ResourceKey<Item> item() {
			return this.item;
		}
	}

	/** A place for an ornament: its height over the fir's foot and its angle round it, and where it shows on the screen. */
	public record Spot(double y, double angle, double radius, double screenX, double screenY, boolean top) {
	}

	private static final String TAG = "fairtrade_ornament";
	private static final float BALL = 0.32F;
	private static final float STAR_SIZE = 0.55F;

	private Ornaments() {
	}

	/** The places on a fir this many blocks tall: the star's first, then rings from the bottom up. */
	public static List<Spot> spots(int height) {
		int[] rings = height == 1 ? new int[] {4, 3} : height == 2 ? new int[] {5, 5, 4, 3} : new int[] {6, 6, 5, 5, 4, 3};
		double bottom = height == 1 ? 6 / 16.0 : 5 / 16.0;
		double top = height - 1 / 16.0;
		double widest = (height == 1 ? 5.0 : height == 2 ? 6.5 : 7.5) / 16.0;
		List<Spot> spots = new ArrayList<>();
		spots.add(new Spot(top + 0.12, 0, 0, 0.5, 0.0, true));
		for (int ring = 0; ring < rings.length; ring++) {
			double share = 0.12 + 0.78 * ring / rings.length;
			double y = bottom + (top - bottom) * share;
			double half = widest - (widest - 1.5 / 16.0) * share;
			int count = rings[ring];
			for (int i = 0; i < count; i++) {
				double angle = Math.PI * 2 * i / count + ring * 0.6;
				// On the screen: across the cone's width at that height, front to back flattened.
				double across = (i + 0.5) / count;
				double screenY = 1.0 - share;
				double screenHalf = 0.42 - 0.34 * share;
				spots.add(new Spot(y, angle, half + 0.05, 0.5 + (across - 0.5) * 2 * screenHalf * 0.85, screenY, false));
			}
		}

		return spots;
	}

	public static @Nullable Kind kind(ItemStack stack) {
		for (Kind kind : Kind.values()) {
			if (!stack.isEmpty() && stack.is(FairTradeContent.ornament(kind))) {
				return kind;
			}
		}

		return null;
	}

	private static String tag(BlockPos foot, int spot) {
		return TAG + "_" + foot.asLong() + "_" + spot;
	}

	private static List<Display.ItemDisplay> displays(ServerLevel level, BlockPos foot, int height) {
		String prefix = TAG + "_" + foot.asLong() + "_";
		return level.getEntitiesOfClass(Display.ItemDisplay.class, new AABB(foot).inflate(1.5, height + 1.0, 1.5),
			display -> display.entityTags().stream().anyMatch(tag -> tag.startsWith(prefix)));
	}

	/** What hangs on the fir: by place, null where nothing does. */
	public static Map<Integer, Kind> hung(ServerLevel level, BlockPos foot, int height) {
		String prefix = TAG + "_" + foot.asLong() + "_";
		Map<Integer, Kind> hung = new HashMap<>();
		for (Display.ItemDisplay display : displays(level, foot, height)) {
			for (String tag : display.entityTags()) {
				if (tag.startsWith(prefix)) {
					Kind kind = kind(display.getSlot(0).get());
					if (kind != null) {
						hung.put(Integer.parseInt(tag.substring(prefix.length())), kind);
					}
				}
			}
		}

		return hung;
	}

	/** Hangs an ornament at a place of the fir. */
	public static void hang(ServerLevel level, BlockPos foot, int height, int index, Kind kind) {
		Spot spot = spots(height).get(index);
		Display.ItemDisplay display = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
		VersionBridge.dressOrnament(display, new ItemStack(FairTradeContent.ornament(kind)), kind == Kind.STAR ? STAR_SIZE : BALL, kind == Kind.STAR);
		display.setPos(foot.getX() + 0.5 + Math.sin(spot.angle()) * spot.radius(), foot.getY() + spot.y(), foot.getZ() + 0.5 + Math.cos(spot.angle()) * spot.radius());

		display.addTag(TAG);
		display.addTag(tag(foot, index));
		level.addFreshEntity(display);
	}

	/** Takes the ornament off a place: what it was, or null if nothing hung there. */
	public static @Nullable Kind takeOff(ServerLevel level, BlockPos foot, int height, int index) {
		String wanted = tag(foot, index);
		for (Display.ItemDisplay display : displays(level, foot, height)) {
			if (display.entityTags().contains(wanted)) {
				Kind kind = kind(display.getSlot(0).get());
				display.discard();
				return kind;
			}
		}

		return null;
	}

	/** Takes every ornament off (the fir is gone): what they were. */
	public static List<Kind> takeAll(ServerLevel level, BlockPos foot, int height) {
		List<Kind> taken = new ArrayList<>();
		for (Display.ItemDisplay display : displays(level, foot, height)) {
			Kind kind = kind(display.getSlot(0).get());
			if (kind != null) {
				taken.add(kind);
			}

			display.discard();
		}

		return taken;
	}
}
