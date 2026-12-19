package com.vvvlg.fairtrade.content;

import com.mojang.serialization.MapCodec;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.version.VersionBridge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jspecify.annotations.Nullable;

/**
 * A fir to dress for the holidays, one, two, four or eight blocks tall: right-click opens it (see {@link Firs}), and the
 * ornaments found in stockings and gifts hang on it ({@link Ornaments}). Its upper blocks are parts of it, as a door's:
 * any of them broken, the whole fir goes, its ornaments dropping.
 * With lights or the star on it, every block of it gives light (LIGHT, config {@code holidays.firLight}). The huge one (eight
 * blocks) is a rich village's on the holidays (see VillageFir): it can't be broken but in creative.
 */
public class FirBlock extends Block {
	public static final IntegerProperty PART = IntegerProperty.create("part", 0, 7);
	/** The light it gives, 0 for none. */
	public static final IntegerProperty LIGHT = IntegerProperty.create("light", 0, 15);
	private static final VoxelShape SMALL = Block.box(3, 0, 3, 13, 16, 13);
	private static final VoxelShape TRUNK = Block.box(2, 0, 2, 14, 16, 14);
	private final int height;

	public FirBlock(int height, BlockBehaviour.Properties properties) {
		super(properties);
		this.height = height;
		this.registerDefaultState(this.stateDefinition.any().setValue(PART, 0).setValue(LIGHT, 0));
	}

	/** Minecraft 26.2 asks every block for a codec of its type; in 26.3 this overrides nothing. */
	protected MapCodec<? extends Block> codec() {
		int tall = this.height;
		return VersionBridge.blockCodec(properties -> new FirBlock(tall, properties));
	}

	public int height() {
		return this.height;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(PART, LIGHT);
	}

	/** Lights the fir up (lights or the star hang on it) or puts it out: every block of it, as bright as the config says. */
	public static void light(ServerLevel level, BlockPos foot, int height, boolean lit) {
		int light = lit ? ConfigManager.get().holidays.firLight : 0;
		for (int part = 0; part < height; part++) {
			BlockPos pos = foot.above(part);
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof FirBlock && state.getValue(LIGHT) != light) {
				level.setBlock(pos, state.setValue(LIGHT, light), Block.UPDATE_ALL);
			}
		}
	}

	/** The fir's foot, from any of its blocks. */
	public static BlockPos foot(BlockState state, BlockPos pos) {
		return pos.below(state.getValue(PART));
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockPos pos = context.getClickedPos();
		Level level = context.getLevel();
		for (int part = 1; part < this.height; part++) {
			BlockPos above = pos.above(part);
			if (!level.getBlockState(above).canBeReplaced(context)) {
				return null;
			}
		}

		return this.defaultBlockState();
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
		for (int part = 1; part < this.height; part++) {
			level.setBlock(pos.above(part), state.setValue(PART, part), Block.UPDATE_ALL);
		}
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		if (state.getValue(PART) > 0) {
			BlockState below = level.getBlockState(pos.below());
			return below.is(this) && below.getValue(PART) == state.getValue(PART) - 1;
		}

		return Block.canSupportCenter(level, pos.below(), Direction.UP);
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
		BlockPos neighborPos, BlockState neighborState, RandomSource random) {
		int part = state.getValue(PART);
		boolean lost = direction == Direction.DOWN && !state.canSurvive(level, pos)
			|| direction == Direction.UP && part + 1 < this.height && !(neighborState.is(this) && neighborState.getValue(PART) == part + 1);
		return lost ? Blocks.AIR.defaultBlockState() : super.updateShape(state, level, ticks, pos, direction, neighborPos, neighborState, random);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return this.height == 1 ? SMALL : TRUNK;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
			Firs.open(serverPlayer, serverLevel, foot(state, pos));
		}

		return InteractionResult.SUCCESS;
	}

	/**
	 * Broken by a player at an upper block: the foot goes with it and drops the fir by its loot table, once. In creative
	 * the foot is taken first without dropping anything, as vanilla does with a tall flower's lower half.
	 */
	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (level instanceof ServerLevel serverLevel && state.getValue(PART) > 0 && player.isCreative()) {
			BlockPos foot = foot(state, pos);
			BlockState footState = serverLevel.getBlockState(foot);
			if (footState.is(this) && footState.getValue(PART) == 0) {
				serverLevel.setBlock(foot, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
				serverLevel.levelEvent(player, 2001, foot, Block.getId(footState));
			}
		}

		return super.playerWillDestroy(level, pos, state, player);
	}

	/** Gone, by a player, a blast or anything: its ornaments drop where they hung. */
	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		BlockPos foot = foot(state, pos);
		for (Ornaments.Kind kind : Ornaments.takeAll(level, foot, this.height)) {
			drop(level, foot, new ItemStack(FairTradeContent.ornament(kind)));
		}

		super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
	}

	private static void drop(ServerLevel level, BlockPos foot, ItemStack stack) {
		level.addFreshEntity(new ItemEntity(level, foot.getX() + 0.5, foot.getY() + 0.5, foot.getZ() + 0.5, stack));
	}
}
