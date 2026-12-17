package com.vvvlg.fairtrade.client.mixin;

import com.google.gson.JsonObject;
import com.vvvlg.fairtrade.client.version.ModelRotations;

import net.minecraft.client.renderer.block.model.BlockElementRotation;
import net.minecraft.util.GsonHelper;

import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Model elements turned as 26.x turns them: the frames of the ledger and the tablet in the hand (models/item/ledger,
 * models/item/tablet), the market board's flyers, the calendars and the garland in the hand. 1.21.1 reads an element's rotation only about one axis, in steps of 22.5 degrees, and fails the
 * model otherwise. Any angle: baking turns an element by any angle already, only the reading is let through. About all
 * three axes ("x", "y", "z" instead of "axis" and "angle"): see ModelRotations. The reader doesn't know which model it
 * reads, so this holds for every model (one the game refused before loads now).
 */
@Mixin(targets = "net.minecraft.client.renderer.block.model.BlockElement$Deserializer")
public abstract class BlockModelAngleMixin {
	@Inject(method = "getAngle", at = @At("HEAD"), cancellable = true)
	private void fairtrade$anyAngle(JsonObject json, CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(GsonHelper.getAsFloat(json, "angle"));
	}

	@Inject(method = "getRotation", at = @At("HEAD"), cancellable = true)
	private void fairtrade$threeAxes(JsonObject element, CallbackInfoReturnable<BlockElementRotation> cir) {
		if (!element.has("rotation")) {
			return;
		}

		JsonObject rotation = GsonHelper.getAsJsonObject(element, "rotation");
		if (rotation.has("axis") || !rotation.has("x") && !rotation.has("y") && !rotation.has("z")) {
			return;
		}

		float[] origin = new float[3];
		if (rotation.has("origin")) {
			for (int i = 0; i < 3; i++) {
				origin[i] = rotation.getAsJsonArray("origin").get(i).getAsFloat() / 16.0F;
			}
		}

		cir.setReturnValue(ModelRotations.euler(new Vector3f(origin[0], origin[1], origin[2]), GsonHelper.getAsFloat(rotation, "x", 0.0F),
			GsonHelper.getAsFloat(rotation, "y", 0.0F), GsonHelper.getAsFloat(rotation, "z", 0.0F), GsonHelper.getAsBoolean(rotation, "rescale", false)));
	}
}
