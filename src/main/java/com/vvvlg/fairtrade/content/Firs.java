package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.network.FirHangPayload;
import com.vvvlg.fairtrade.network.FirPayload;
import com.vvvlg.fairtrade.platform.Platform;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * Dressing a fir: the server's side of its screen. Right-click on a fir sends what hangs on it ({@link FirPayload});
 * the screen asks to hang or take off one ornament at a time ({@link FirHangPayload}), and the server checks the
 * player stands by the fir and has the ornament, then answers with the fir as it is now. The star goes only on the top,
 * a garland only round a ring (see {@link Ornaments} for the places).
 */
public final class Firs {
	/** How far from the fir's foot a player may dress it. */
	private static final double REACH = 8.0;

	private Firs() {
	}

	/** Sends the player the fir's screen; without the mod on the client, nothing (the fir is still a fir). */
	public static void open(ServerPlayer player, ServerLevel level, BlockPos foot) {
		FirBlock fir = fir(level, foot);
		if (fir != null && Platform.INSTANCE.canSend(player, FirPayload.TYPE)) {
			Platform.INSTANCE.send(player, payload(level, foot, fir.height()));
		}
	}

	private static FirPayload payload(ServerLevel level, BlockPos foot, int height) {
		byte[] hung = new byte[Ornaments.places(height)];
		Arrays.fill(hung, (byte) -1);
		Set<Integer> locked = Ornaments.locked(level, foot, height);
		for (Map.Entry<Integer, Ornaments.Kind> entry : Ornaments.hung(level, foot, height).entrySet()) {
			if (entry.getKey() >= 0 && entry.getKey() < hung.length) {
				hung[entry.getKey()] = (byte) (entry.getValue().ordinal() + (locked.contains(entry.getKey()) ? FirPayload.VILLAGE : 0));
			}
		}

		return new FirPayload(foot, height, hung);
	}

	/** Whether the player can be dressing this fir: it is there, loaded, and within reach. */
	public static boolean dressing(ServerPlayer player, ServerLevel level, BlockPos foot) {
		return level.isLoaded(foot) && fir(level, foot) != null && player.distanceToSqr(Vec3.atCenterOf(foot)) <= REACH * REACH;
	}

	private static @Nullable FirBlock fir(ServerLevel level, BlockPos foot) {
		BlockState state = level.getBlockState(foot);
		return state.getBlock() instanceof FirBlock fir && state.getValue(FirBlock.PART) == 0 ? fir : null;
	}

	/** From the screen: hangs or takes off one ornament, if the player may. */
	public static void hang(ServerPlayer player, FirHangPayload request) {
		if (!(player.level() instanceof ServerLevel level) || player.isSpectator()) {
			return;
		}

		BlockPos foot = request.foot();
		FirBlock fir = fir(level, foot);
		if (fir == null || player.distanceToSqr(Vec3.atCenterOf(foot)) > REACH * REACH || !level.isLoaded(foot)) {
			return;
		}

		int height = fir.height();
		int spot = request.spot();
		if (spot < 0 || spot >= Ornaments.places(height)) {
			return;
		}

		if (request.kind() < 0) {
			Ornaments.Kind taken = Ornaments.takeOff(level, foot, height, spot);
			if (taken != null) {
				ItemStack back = new ItemStack(FairTradeContent.ornament(taken));
				if (!player.getInventory().add(back)) {
					level.addFreshEntity(new ItemEntity(level, player.getX(), player.getY(), player.getZ(), back));
				}

				level.playSound(null, foot, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.BLOCKS, 0.6F, 1.4F);
			}
		} else if (request.kind() < Ornaments.Kind.values().length) {
			Ornaments.Kind kind = Ornaments.Kind.values()[request.kind()];
			if (Ornaments.fits(height, spot, kind) && !Ornaments.hung(level, foot, height).containsKey(spot) && take(player, kind)) {
				Ornaments.hang(level, foot, height, spot, kind);
				level.playSound(null, foot, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8F, 1.2F + level.getRandom().nextFloat() * 0.4F);
			}
		}

		Platform.INSTANCE.send(player, payload(level, foot, height));
	}

	/** Takes one ornament of the kind out of the player's inventory; a player in creative has any. */
	private static boolean take(ServerPlayer player, Ornaments.Kind kind) {
		if (player.isCreative()) {
			return true;
		}

		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (Ornaments.kind(stack) == kind) {
				stack.shrink(1);
				inventory.setChanged();
				return true;
			}
		}

		return false;
	}
}
