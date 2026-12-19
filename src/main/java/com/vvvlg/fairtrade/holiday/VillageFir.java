package com.vvvlg.fairtrade.holiday;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.FirBlock;
import com.vvvlg.fairtrade.content.Ornaments;
import com.vvvlg.fairtrade.core.DataFormat;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.village.Ranks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;

import org.jspecify.annotations.Nullable;

/**
 * The huge fir of a rich village, or of one whose rank gives it ({@code perks.village_fir}), on a holiday that has one ({@code "village_fir"} in its file, setting
 * {@code holidays.villageFir}). The first time a player is near the village's bell on the holiday, the village puts the
 * fir up on a free, level place near the bell ({@code holidays.villageFirRadius}), dressed: the star, lights and tinsel
 * round its tiers, balls and canes on two places of three. Its own ornaments stay on (Ornaments.locked) and only
 * creative breaks it. When the holiday is over (or the setting is off) the village takes it down the next time a player
 * comes by: its ornaments go with it, what a player hung on it drops.
 *
 * <p>Kept on the bell (attachment {@code fairtrade:holiday_fir}): where the fir stands and the holiday's season, so a fir
 * broken in creative isn't put up again that season; with no room for it, the village looks again the next day.
 */
public final class VillageFir {
	/** The villages that put one up: fairtrade:rich_villages (a datapack can add others). */
	public static final TagKey<Structure> RICH_VILLAGES = TagKey.create(Registries.STRUCTURE, FairTrade.id("rich_villages"));
	/** The bare ground the fir goes up on. */
	private static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK, FairTrade.id("fir_ground"));
	private static final Attachment<Stand> STAND = Platform.INSTANCE.attachment(FairTrade.id("holiday_fir"), Stand.CODEC);
	private static final int UPDATE_INTERVAL = 100;
	private static final int HEIGHT = 8;
	/** Free room round the trunk, in blocks: the lowest branches reach about this far. */
	private static final int ROOM = 2;
	/** Not nearer the bell than this, nor higher or lower than this over it. */
	private static final int NEAREST = 3;
	private static final int RISE = 4;
	private static final Ornaments.Kind[] BALLS = {Ornaments.Kind.RED, Ornaments.Kind.GOLD, Ornaments.Kind.BLUE, Ornaments.Kind.SILVER};

	/** The bell's fir: where it stands (none if there was no room), the season it went up in, the day it was looked for. */
	public record Stand(Optional<BlockPos> foot, String season, long day) {
		public static final Codec<Stand> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			BlockPos.CODEC.optionalFieldOf("foot").forGetter(Stand::foot),
			Codec.STRING.fieldOf("season").forGetter(Stand::season),
			Codec.LONG.fieldOf("day").forGetter(Stand::day)
		).apply(i, (format, foot, season, day) -> new Stand(foot, season, day)));
	}

	private VillageFir() {
	}

	/** Registers the attachment: before any registry closes, or NeoForge refuses it. */
	public static void init() {
	}

	/** Every tick of a villager: now and then, with a player near its bell, puts its village's fir up or takes it down. */
	public static void tick(Villager villager, ServerLevel level) {
		if ((villager.tickCount + villager.getId()) % UPDATE_INTERVAL != 0 || FairTradeContent.firs().size() < 4) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		if (bell != null && level.getBlockEntity(bell) instanceof BellBlockEntity && !Holidays.nobodyNear(level, bell)) {
			update(level, bell, () -> rich(level, bell) || Ranks.perks(level, bell).villageFir());
		}
	}

	/** The bell stands in a rich village. */
	public static boolean rich(ServerLevel level, BlockPos bell) {
		return level.structureManager().getStructureWithPieceAt(bell, RICH_VILLAGES).isValid();
	}

	/**
	 * Puts the bell's fir up, if a holiday that has one is on and the village is rich ({@code rich} is asked only then),
	 * or takes it down when its season is over.
	 */
	public static void update(ServerLevel level, BlockPos bell, BooleanSupplier rich) {
		if (!(level.getBlockEntity(bell) instanceof BellBlockEntity entity)) {
			return;
		}

		HolidayManager.Entry entry = Holidays.activeEntry();
		String season = entry != null && entry.holiday().villageFir() && ConfigManager.get().holidays.villageFir ? HolidayGifts.season(entry) : null;
		Stand stand = STAND.get(entity);
		if (stand != null && !stand.season().equals(season)) {
			stand.foot().ifPresent(foot -> takeDown(level, foot));
			STAND.remove(entity);
			entity.setChanged();
			stand = null;
		}

		long today = Days.today(level);
		if (season == null || stand != null && (stand.foot().isPresent() || stand.day() == today) || !rich.getAsBoolean()) {
			return;
		}

		BlockPos foot = place(level, bell, ConfigManager.get().holidays.villageFirRadius);
		if (foot != null) {
			putUp(level, foot);
		}

		STAND.set(entity, new Stand(Optional.ofNullable(foot), season, today));
		entity.setChanged();
	}

	/** Where the bell's fir stands now; null if it has none. */
	public static @Nullable BlockPos standing(ServerLevel level, BlockPos bell) {
		if (level.getBlockEntity(bell) instanceof BellBlockEntity entity) {
			Stand stand = STAND.get(entity);
			if (stand != null && stand.foot().isPresent() && huge(level.getBlockState(stand.foot().get()))) {
				return stand.foot().get();
			}
		}

		return null;
	}

	/** Forgets the bell's fir (it stays where it is): for tests. */
	public static void forget(ServerLevel level, BlockPos bell) {
		if (level.getBlockEntity(bell) instanceof BellBlockEntity entity) {
			STAND.remove(entity);
		}
	}

	private static boolean huge(BlockState state) {
		return FairTradeContent.firs().size() >= 4 && state.is(FairTradeContent.firs().get(3)) && state.getValue(FirBlock.PART) == 0;
	}

	/**
	 * The nearest free place for the fir within this many blocks of the bell: on the ground under the open sky, level
	 * with the bell give or take a few blocks, on bare ground (not a street or a field), with room round it up to the top and nobody
	 * standing there. Null if there is none.
	 */
	static @Nullable BlockPos place(ServerLevel level, BlockPos bell, int radius) {
		List<BlockPos> around = new ArrayList<>();
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				if (dx * dx + dz * dz >= NEAREST * NEAREST && dx * dx + dz * dz <= radius * radius) {
					around.add(bell.offset(dx, 0, dz));
				}
			}
		}

		around.sort(Comparator.comparingInt(pos -> pos.distManhattan(bell)));
		for (BlockPos column : around) {
			if (!level.isLoaded(column)) {
				continue;
			}

			BlockPos foot = new BlockPos(column.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()), column.getZ());
			if (Math.abs(foot.getY() - bell.getY()) <= RISE && fits(level, foot)) {
				return foot;
			}
		}

		return null;
	}

	private static boolean fits(ServerLevel level, BlockPos foot) {
		BlockState ground = level.getBlockState(foot.below());
		// On bare ground (tag fairtrade:fir_ground: earth, grass, sand, snow); never on a street (a path, planks, stone,
		// gravel) or a field.
		boolean bare = ground.is(GROUND);
		if (!bare || !ground.isFaceSturdy(level, foot.below(), Direction.UP) || ground.is(Blocks.DIRT_PATH) || ground.is(Blocks.FARMLAND)) {
			return false;
		}

		for (int dx = -ROOM; dx <= ROOM; dx++) {
			for (int dz = -ROOM; dz <= ROOM; dz++) {
				for (int dy = 0; dy <= HEIGHT; dy++) {
					BlockPos pos = foot.offset(dx, dy, dz);
					BlockState state = level.getBlockState(pos);
					if (!state.isAir() && !(state.canBeReplaced() && level.getFluidState(pos).isEmpty()) || level.getBlockEntity(pos) != null) {
						return false;
					}
				}
			}
		}

		return level.getEntitiesOfClass(LivingEntity.class, new AABB(foot).expandTowards(0, HEIGHT, 0)).isEmpty();
	}

	/** Puts the fir up at its foot, dressed with the village's own ornaments. */
	public static void putUp(ServerLevel level, BlockPos foot) {
		Block fir = FairTradeContent.firs().get(3);
		for (int part = 0; part < HEIGHT; part++) {
			level.setBlock(foot.above(part), fir.defaultBlockState().setValue(FirBlock.PART, part), Block.UPDATE_ALL);
		}

		int spots = Ornaments.spots(HEIGHT).size();
		int rings = Ornaments.garlands(HEIGHT);
		Ornaments.hang(level, foot, HEIGHT, 0, Ornaments.Kind.STAR, true);
		for (int ring = 0; ring < rings; ring++) {
			// Lights and tinsel by turns up the tiers, lights on the lowest.
			int index = spots + ring + (ring % 2 == 0 ? 0 : rings);
			Ornaments.hang(level, foot, HEIGHT, index, Ornaments.garlandKind(HEIGHT, index), true);
		}

		for (int index = 1; index < spots; index++) {
			// Two places of three, a free one left here and there for what a player brings.
			if (index % 3 != 0) {
				Ornaments.Kind kind = index % 7 == 0 ? Ornaments.Kind.CANE : BALLS[index % BALLS.length];
				Ornaments.hang(level, foot, HEIGHT, index, kind, true);
			}
		}
	}

	/** Takes the fir at its foot down: its own ornaments go, a player's drop. Nothing if it is gone already. */
	public static void takeDown(ServerLevel level, BlockPos foot) {
		if (huge(level.getBlockState(foot))) {
			level.removeBlock(foot, false);
		}
	}
}
