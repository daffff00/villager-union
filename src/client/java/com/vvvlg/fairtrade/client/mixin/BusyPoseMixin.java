package com.vvvlg.fairtrade.client.mixin;

import com.vvvlg.fairtrade.client.BusyPoses;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player busy with the union tablet, the ledger or a fir holds the arms so ({@link BusyPoses}), after the game has
 * posed them. 26.x: the sleeves hang from the arms and follow; 1.21.1 has its own file.
 */
@Mixin(PlayerModel.class)
public class BusyPoseMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
	private void fairtrade$busy(AvatarRenderState state, CallbackInfo ci) {
		BusyPoses.pose((HumanoidModel<?>) (Object) this, state.id, state.mainArm, state.ageInTicks);
	}
}
