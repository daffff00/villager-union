package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.version.VersionBridge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * The ornaments of the firs ({@link FirBlock}): balls, a candy cane, the star and two garlands, found in stockings and
 * gifts and sold by wandering traders on the holiday. Hung on a fir they are vanilla item displays round it, each tagged
 * with the fir and its place on it: no block entity, and every loader and version draws them alike. They are solid and
 * hold still (a ball's or a cane's own model, ..._hung; the star twice, crossed), and lights or the star on a fir light
 * it up ({@link FirBlock#light}).
 *
 * <p>The places, by index: first the star on top, then rings of places for an ornament each from the bottom up (the
 * spots), then a place for lights round each ring, up towards the next (index spots + ring), then one for tinsel round
 * each ring, lower (index spots + rings + ring). A garland is a strand item displayed between each two of its points,
 * all tagged with its place.
 *
 * <p>What a village hangs on its own fir (VillageFir) is tagged the village's too: it stays on, and goes with the fir.
 */
public final class Ornaments {
	/** The ornaments, in the order of their items. New kinds go at the end: the ordinals travel in the fir's payloads. */
	public enum Kind {
		RED("ornament_red"),
		GOLD("ornament_gold"),
		BLUE("ornament_blue"),
		SILVER("ornament_silver"),
		CANE("ornament_cane"),
		STAR("tree_star"),
		LIGHTS("fir_lights"),
		TINSEL("tinsel");

		private final String key;
		private final ResourceKey<Item> item;

		Kind(String key) {
			this.key = key;
			this.item = ResourceKey.create(Registries.ITEM, FairTrade.id(key));
		}

		public ResourceKey<Item> item() {
			return this.item;
		}

		/** A garland goes round a whole ring, not on one place. */
		public boolean garland() {
			return this == LIGHTS || this == TINSEL;
		}
	}

	/** A place for an ornament: its height over the fir's foot, its angle round it and how far out, and whether it is the top. */
	public record Spot(double y, double angle, double radius, boolean top) {
		/** Where it is, from the fir's foot block's corner. */
		public Vec3 at(BlockPos foot) {
			return new Vec3(foot.getX() + 0.5 + Math.sin(this.angle) * this.radius, foot.getY() + this.y, foot.getZ() + 0.5 + Math.cos(this.angle) * this.radius);
		}
	}

	private static final String TAG = "fairtrade_ornament";
	/** On what a village hung: nobody takes it off. */
	private static final String VILLAGE_TAG = "fairtrade_ornament_village";
	/** How big a hung ball or cane is: their models are half a block across at 1. */
	private static final float HUNG = 0.26F;
	private static final float STAR_SIZE = 0.45F;
	/** Points round a garland's ring: as many strands. */
	private static final int GARLAND_POINTS = 8;
	/** How far up from its ring towards the next a garland goes round: the lights over the tinsel. */
	private static final double LIGHTS_UP = 0.62;
	private static final double TINSEL_UP = 0.18;

	private Ornaments() {
	}

	// ---- The fir's outline (tools/FirModels.java draws it: the same numbers) ----------------------------------------------

	/** Where the crown starts over the foot, in blocks. */
	private static double bottom(int height) {
		return (height == 1 ? 4.5 : 3.0) / 16.0;
	}

	/** Where its top is, in blocks. */
	private static double top(int height) {
		return height - 1 / 16.0;
	}

	/** How far the branches' tips reach from the trunk at this share of the crown's height, in blocks. */
	private static double reach(int height, double share) {
		double widest = widest(height);
		return (0.8 + (widest - 0.8) * (1.0 - Math.clamp(share, 0.0, 1.0))) / 16.0;
	}

	/** How far the lowest branches reach, in pixels. */
	private static double widest(int height) {
		return height == 1 ? 7.0 : height == 2 ? 10.5 : height == 4 ? 17.0 : 26.0;
	}

	private static int[] rings(int height) {
		return switch (height) {
			case 1 -> new int[] {4, 3};
			case 2 -> new int[] {5, 5, 4, 3};
			case 4 -> new int[] {7, 7, 6, 6, 5, 5, 4, 3};
			default -> new int[] {10, 10, 9, 9, 8, 8, 7, 7, 6, 6, 5, 5, 4, 3};
		};
	}

	private static double ringShare(int height, int ring) {
		return 0.12 + 0.78 * ring / rings(height).length;
	}

	/** The places on a fir this many blocks tall for one ornament each: the star's first, then rings from the bottom up. */
	public static List<Spot> spots(int height) {
		int[] rings = rings(height);
		double bottom = bottom(height);
		double top = top(height);
		List<Spot> spots = new ArrayList<>();
		spots.add(new Spot(top + 0.12, 0, 0, true));
		for (int ring = 0; ring < rings.length; ring++) {
			double share = ringShare(height, ring);
			double y = bottom + (top - bottom) * share;
			int count = rings[ring];
			for (int i = 0; i < count; i++) {
				double angle = Math.PI * 2 * i / count + ring * 0.6;
				// Hanging from a branch's tip, a little lower than the tips at that height reach.
				spots.add(new Spot(y - 0.03, angle, reach(height, share) + 0.035, false));
			}
		}

		return spots;
	}

	/** How many rings a fir has to go round: as many places for lights, and as many for tinsel. */
	public static int garlands(int height) {
		return rings(height).length;
	}

	/** Every place on the fir: the spots, then lights and tinsel round every ring. */
	public static int places(int height) {
		return spots(height).size() + 2 * garlands(height);
	}

	/** Whether this place is for a garland (else for one ornament). */
	public static boolean garlandPlace(int height, int index) {
		return index >= spots(height).size() && index < places(height);
	}

	/** The garland that goes on this garland place: lights, or tinsel. */
	public static Kind garlandKind(int height, int index) {
		return index - spots(height).size() < garlands(height) ? Kind.LIGHTS : Kind.TINSEL;
	}

	/**
	 * The points the garland on this place (one garlandPlace says is) goes round, just over the tips: lights a good way up
	 * towards the next ring, tinsel lower and so a little farther out, sagging alike.
	 */
	public static List<Spot> garlandPoints(int height, int index) {
		int ring = (index - spots(height).size()) % garlands(height);
		double step = 0.78 / rings(height).length;
		double share = ringShare(height, ring) + step * (garlandKind(height, index) == Kind.LIGHTS ? LIGHTS_UP : TINSEL_UP);
		double y = bottom(height) + (top(height) - bottom(height)) * share;
		double radius = reach(height, share) + 0.025;
		List<Spot> points = new ArrayList<>(GARLAND_POINTS);
		for (int i = 0; i < GARLAND_POINTS; i++) {
			points.add(new Spot(y, Math.PI * 2 * i / GARLAND_POINTS + ring * 0.4, radius, false));
		}

		return points;
	}

	public static @Nullable Kind kind(ItemStack stack) {
		for (Kind kind : Kind.values()) {
			if (!stack.isEmpty() && stack.is(FairTradeContent.ornament(kind))) {
				return kind;
			}
		}

		return null;
	}

	/** Whether an ornament of this kind may go on this place: the star only on top, a garland only round a ring, on its own place. */
	public static boolean fits(int height, int index, Kind kind) {
		if (index < 0 || index >= places(height)) {
			return false;
		}

		return kind.garland() ? garlandPlace(height, index) && garlandKind(height, index) == kind
			: !garlandPlace(height, index) && (kind == Kind.STAR) == (index == 0);
	}

	private static String tag(BlockPos foot, int spot) {
		return TAG + "_" + foot.asLong() + "_" + spot;
	}

	private static List<Display.ItemDisplay> displays(ServerLevel level, BlockPos foot, int height) {
		String prefix = TAG + "_" + foot.asLong() + "_";
		double out = widest(height) / 16.0 + 0.6;
		return level.getEntitiesOfClass(Display.ItemDisplay.class, new AABB(foot).inflate(out, height + 1.0, out),
			display -> display.entityTags().stream().anyMatch(tag -> tag.startsWith(prefix)));
	}

	/** The place a display of this fir is tagged with, or -1. */
	private static int place(Display.ItemDisplay display, String prefix) {
		for (String tag : display.entityTags()) {
			if (tag.startsWith(prefix)) {
				try {
					return Integer.parseInt(tag.substring(prefix.length()));
				} catch (NumberFormatException e) {
					return -1;
				}
			}
		}

		return -1;
	}

	/** What hangs on the fir: by place, nothing where nothing does. A garland's strands count once. */
	public static Map<Integer, Kind> hung(ServerLevel level, BlockPos foot, int height) {
		String prefix = TAG + "_" + foot.asLong() + "_";
		Map<Integer, Kind> hung = new HashMap<>();
		for (Display.ItemDisplay display : displays(level, foot, height)) {
			int place = place(display, prefix);
			Kind kind = kind(display.getSlot(0).get());
			if (place >= 0 && kind != null) {
				hung.put(place, kind);
			}
		}

		return hung;
	}

	/** Hangs an ornament at a place of the fir, or a garland round its ring. */
	public static void hang(ServerLevel level, BlockPos foot, int height, int index, Kind kind) {
		hang(level, foot, height, index, kind, false);
	}

	/** Hangs it; the village's stays on (see {@link #locked}). */
	public static void hang(ServerLevel level, BlockPos foot, int height, int index, Kind kind, boolean village) {
		if (kind.garland()) {
			List<Spot> points = garlandPoints(height, index);
			for (int i = 0; i < points.size(); i++) {
				Vec3 from = points.get(i).at(foot);
				Vec3 to = points.get((i + 1) % points.size()).at(foot);
				Display.ItemDisplay display = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
				ItemStack strand = new ItemStack(FairTradeContent.ornament(kind));
				VersionBridge.itemModel(strand, FairTrade.id(kind == Kind.LIGHTS ? "fir_lights_strand" : "tinsel_strand"));
				// The strand's model runs along x: turned to run from this point to the next, as long as the gap.
				float yaw = (float) Math.atan2(-(to.z - from.z), to.x - from.x);
				VersionBridge.dressStrand(display, strand, yaw, (float) from.distanceTo(to), kind == Kind.LIGHTS);
				Vec3 middle = from.add(to).scale(0.5);
				put(level, display, middle, foot, index, village);
			}
		} else if (kind == Kind.STAR) {
			// Twice, crossed: a star from every side, and lit.
			Vec3 at = spots(height).get(index).at(foot);
			for (float yaw : new float[] {0.0F, (float) Math.PI / 2.0F}) {
				Display.ItemDisplay display = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
				VersionBridge.dressOrnament(display, new ItemStack(FairTradeContent.ornament(kind)), STAR_SIZE, yaw, true);
				put(level, display, at, foot, index, village);
			}
		} else {
			Spot spot = spots(height).get(index);
			ItemStack stack = new ItemStack(FairTradeContent.ornament(kind));
			VersionBridge.itemModel(stack, FairTrade.id(kind.key + "_hung"));
			Display.ItemDisplay display = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
			// Its face out from the trunk: a cane shows its crook.
			VersionBridge.dressOrnament(display, stack, HUNG, (float) spot.angle(), false);
			put(level, display, spot.at(foot), foot, index, village);
		}

		lightUp(level, foot, height);
	}

	private static void put(ServerLevel level, Display.ItemDisplay display, Vec3 at, BlockPos foot, int index, boolean village) {
		display.setPos(at.x, at.y, at.z);
		display.addTag(TAG);
		if (village) {
			display.addTag(VILLAGE_TAG);
		}

		display.addTag(tag(foot, index));
		level.addFreshEntity(display);
	}

	/** The places where the village's own ornaments hang: they can't be taken off. */
	public static Set<Integer> locked(ServerLevel level, BlockPos foot, int height) {
		String prefix = TAG + "_" + foot.asLong() + "_";
		Set<Integer> locked = new HashSet<>();
		for (Display.ItemDisplay display : displays(level, foot, height)) {
			int place = place(display, prefix);
			if (place >= 0 && display.entityTags().contains(VILLAGE_TAG)) {
				locked.add(place);
			}
		}

		return locked;
	}

	/** Lights or the star on the fir light it up; without either it gives no light. */
	private static void lightUp(ServerLevel level, BlockPos foot, int height) {
		Collection<Kind> on = hung(level, foot, height).values();
		FirBlock.light(level, foot, height, on.contains(Kind.LIGHTS) || on.contains(Kind.STAR));
	}

	/** Takes the ornament or garland off a place: what it was, or null if nothing hung there (or the village's did). */
	public static @Nullable Kind takeOff(ServerLevel level, BlockPos foot, int height, int index) {
		if (locked(level, foot, height).contains(index)) {
			return null;
		}

		String wanted = tag(foot, index);
		Kind taken = null;
		for (Display.ItemDisplay display : displays(level, foot, height)) {
			if (display.entityTags().contains(wanted)) {
				Kind kind = kind(display.getSlot(0).get());
				taken = taken == null ? kind : taken;
				display.discard();
			}
		}

		if (taken != null) {
			lightUp(level, foot, height);
		}

		return taken;
	}

	/** Takes every ornament off (the fir is gone): what they were, a garland once; the village's go with it. */
	public static List<Kind> takeAll(ServerLevel level, BlockPos foot, int height) {
		String prefix = TAG + "_" + foot.asLong() + "_";
		Map<Integer, Kind> taken = new LinkedHashMap<>();
		for (Display.ItemDisplay display : displays(level, foot, height)) {
			Kind kind = kind(display.getSlot(0).get());
			int place = place(display, prefix);
			if (kind != null && !display.entityTags().contains(VILLAGE_TAG)) {
				taken.putIfAbsent(place < 0 ? -1 - taken.size() : place, kind);
			}

			display.discard();
		}

		return new ArrayList<>(taken.values());
	}
}
