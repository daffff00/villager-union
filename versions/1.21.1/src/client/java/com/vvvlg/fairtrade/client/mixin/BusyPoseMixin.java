package com.vvvlg.fairtrade.client.mixin;

import com.vvvlg.fairtrade.client.BusyPoses;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player busy with the union tablet, the ledger or a fir holds the arms so ({@link BusyPoses}), after the game has
 * posed them. 1.21.1: the model is posed from the entity, and the sleeves are copies of the arms, copied again.
 */
@Mixin(PlayerModel.class)
public class BusyPoseMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
	private void fairtrade$busy(LivingEntity entity, float walked, float walking, float age, float yaw, float pitch, CallbackInfo ci) {
		PlayerModel<?> model = (PlayerModel<?>) (Object) this;
		if (BusyPoses.pose(model, entity.getId(), entity.getMainArm(), age)) {
			model.leftSleeve.copyFrom(model.leftArm);
			model.rightSleeve.copyFrom(model.rightArm);
		}
	}
}
