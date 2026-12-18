package com.vvvlg.fairtrade.content;

import com.mojang.serialization.MapCodec;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.version.VersionBridge;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jspecify.annotations.Nullable;

/**
 * A holiday stocking on a wall. Every few days ({@code holidays.stockingDays}) something pleasant turns up in it: it
 * keeps the day of the world it is due ({@link StockingBlockEntity}), so days skipped with a command or slept through
 * count; a random tick, or a right-click, finds it due and fills it. Right-click takes it out, rolled from the loot
 * table {@code fairtrade:holiday/stocking} (sweets, a firework, an ornament for the fir; nothing that would make the
 * game easier).
 */
public class StockingBlock extends HorizontalDirectionalBlock implements EntityBlock {
	public static final BooleanProperty FULL = BooleanProperty.create("full");
	public static final ResourceKey<LootTable> GIFTS = ResourceKey.create(Registries.LOOT_TABLE, FairTrade.id("holiday/stocking"));
	private static final long DAY = 24000L;
	private static final VoxelShape SHAPE_NORTH = Block.box(2.5, 2, 13.5, 11, 16, 16);
	private static final VoxelShape SHAPE_SOUTH = Block.box(5, 2, 0, 13.5, 16, 2.5);
	private static final VoxelShape SHAPE_WEST = Block.box(13.5, 2, 5, 16, 16, 13.5);
	private static final VoxelShape SHAPE_EAST = Block.box(0, 2, 2.5, 2.5, 16, 11);

	public StockingBlock(BlockBehaviour.Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FULL, false));
	}

	/** Minecraft 26.2 asks every block for a codec of its type; in 26.3 this overrides nothing. */
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return VersionBridge.blockCodec(StockingBlock::new);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, FULL);
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction face = context.getClickedFace();
		if (face.getAxis().isVertical()) {
			return null;
		}

		BlockState state = this.defaultBlockState().setValue(FACING, face);
		return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		Direction facing = state.getValue(FACING);
		BlockPos wall = pos.relative(facing.getOpposite());
		return level.getBlockState(wall).isFaceSturdy(level, wall, facing);
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
		BlockPos neighborPos, BlockState neighborState, RandomSource random) {
		if (direction == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)) {
			return Blocks.AIR.defaultBlockState();
		}

		return super.updateShape(state, level, ticks, pos, direction, neighborPos, neighborState, random);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return switch (state.getValue(FACING)) {
			case SOUTH -> SHAPE_SOUTH;
			case WEST -> SHAPE_WEST;
			case EAST -> SHAPE_EAST;
			default -> SHAPE_NORTH;
		};
	}

	@Override
	protected boolean isRandomlyTicking(BlockState state) {
		return !state.getValue(FULL);
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		this.settle(level, pos, state);
	}

	@Override
	public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new StockingBlockEntity(pos, state);
	}

	/** The day of the world now. */
	private static long today(ServerLevel level) {
		return Math.floorDiv(level.getOverworldClockTime(), DAY);
	}

	/**
	 * Fills it if its day has come. A stocking with no day yet (just placed, or from before the day was kept) is due in
	 * the configured number of days from now.
	 */
	private boolean settle(ServerLevel level, BlockPos pos, BlockState state) {
		int days = ConfigManager.get().holidays.stockingDays;
		if (days <= 0 || state.getValue(FULL) || !(level.getBlockEntity(pos) instanceof StockingBlockEntity stocking)) {
			return false;
		}

		long today = today(level);
		if (stocking.readyDay < 0 || stocking.readyDay > today + days) {
			stocking.readyDay = today + days;
			stocking.setChanged();
			return false;
		}

		if (today < stocking.readyDay) {
			return false;
		}

		fill(level, pos, state);
		return true;
	}

	/** Puts a gift in it. */
	public static void fill(ServerLevel level, BlockPos pos, BlockState state) {
		level.setBlock(pos, state.setValue(FULL, true), Block.UPDATE_ALL);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		if (!state.getValue(FULL) && !(level instanceof ServerLevel server && this.settle(server, pos, state))) {
			return InteractionResult.PASS;
		}

		if (level instanceof ServerLevel serverLevel) {
			level.setBlock(pos, state.setValue(FULL, false), Block.UPDATE_ALL);
			if (level.getBlockEntity(pos) instanceof StockingBlockEntity stocking) {
				stocking.readyDay = today(serverLevel) + ConfigManager.get().holidays.stockingDays;
				stocking.setChanged();
			}

			for (ItemStack stack : gifts(serverLevel, pos, player)) {
				if (!player.getInventory().add(stack)) {
					level.addFreshEntity(new ItemEntity(level, player.getX(), player.getY(), player.getZ(), stack));
				}
			}

			level.playSound(null, pos, SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.BLOCKS, 1.0F, 1.0F);
		}

		return InteractionResult.SUCCESS;
	}

	private static List<ItemStack> gifts(ServerLevel level, BlockPos pos, Player player) {
		LootTable table = level.getServer().reloadableRegistries().getLootTable(GIFTS);
		LootParams params = new LootParams.Builder(level)
			.withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
			.withParameter(LootContextParams.THIS_ENTITY, player)
			.create(LootContextParamSets.GIFT);
		return table.getRandomItems(params);
	}
}
