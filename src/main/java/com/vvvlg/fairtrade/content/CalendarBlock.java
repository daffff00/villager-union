package com.vvvlg.fairtrade.content;

import com.mojang.serialization.MapCodec;
import com.vvvlg.fairtrade.calendar.Calendars;
import com.vvvlg.fairtrade.version.VersionBridge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jspecify.annotations.Nullable;

/**
 * The calendar: a sheet on a wall, facing out, or a little one standing on the floor or a counter ({@link #FLOOR}).
 * Right-click shows the month (see {@link Calendars}): today, the
 * days off and market days of the nearest bell that keeps the calendar, and the marks the players of that village
 * put on days. No block entity: the marks are kept on the bell. Falls when its wall or floor goes.
 */
public class CalendarBlock extends HorizontalDirectionalBlock {
	private static final VoxelShape SHAPE_NORTH = Block.box(2, 1, 15, 14, 15, 16);
	private static final VoxelShape SHAPE_SOUTH = Block.box(2, 1, 0, 14, 15, 1);
	private static final VoxelShape SHAPE_WEST = Block.box(15, 1, 2, 16, 15, 14);
	private static final VoxelShape SHAPE_EAST = Block.box(0, 1, 2, 1, 15, 14);

	private static final VoxelShape SHAPE_DESK_X = Block.box(2, 0, 1, 14, 12, 15);
	private static final VoxelShape SHAPE_DESK_Z = Block.box(1, 0, 2, 15, 12, 14);
	/** Stands on the block below instead of hanging on the wall behind. */
	public static final BooleanProperty FLOOR = BooleanProperty.create("floor");

	public CalendarBlock(BlockBehaviour.Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FLOOR, false));
	}

	/** Minecraft 26.2 asks every block for a codec of its type; in 26.3 this overrides nothing. */
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return VersionBridge.blockCodec(CalendarBlock::new);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, FLOOR);
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		// On the side of a wall that was clicked, or standing on top of a block, facing the player.
		Direction face = context.getClickedFace();
		if (face == Direction.DOWN) {
			return null;
		}

		BlockState state = face == Direction.UP
			? this.defaultBlockState().setValue(FLOOR, true).setValue(FACING, context.getHorizontalDirection().getOpposite())
			: this.defaultBlockState().setValue(FACING, face);
		return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
	}

	/** The block behind it, or below it, can hold it. */
	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		if (state.getValue(FLOOR)) {
			return Block.canSupportCenter(level, pos.below(), Direction.UP);
		}

		Direction facing = state.getValue(FACING);
		BlockPos wall = pos.relative(facing.getOpposite());
		return level.getBlockState(wall).isFaceSturdy(level, wall, facing);
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
		BlockPos neighborPos, BlockState neighborState, RandomSource random) {
		if (direction == (state.getValue(FLOOR) ? Direction.DOWN : state.getValue(FACING).getOpposite()) && !state.canSurvive(level, pos)) {
			return Blocks.AIR.defaultBlockState();
		}

		return super.updateShape(state, level, ticks, pos, direction, neighborPos, neighborState, random);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		if (state.getValue(FLOOR)) {
			return state.getValue(FACING).getAxis() == Direction.Axis.X ? SHAPE_DESK_X : SHAPE_DESK_Z;
		}

		return switch (state.getValue(FACING)) {
			case SOUTH -> SHAPE_SOUTH;
			case WEST -> SHAPE_WEST;
			case EAST -> SHAPE_EAST;
			default -> SHAPE_NORTH;
		};
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		if (player instanceof ServerPlayer serverPlayer) {
			Calendars.open(serverPlayer, pos);
		}

		return InteractionResult.SUCCESS;
	}
}
