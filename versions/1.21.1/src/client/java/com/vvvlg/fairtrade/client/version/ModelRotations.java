package com.vvvlg.fairtrade.client.version;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.client.renderer.block.model.BlockElementRotation;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * 26.x's element rotations that 1.21.1's models lack: about all three axes at once ("x", "y", "z" in degrees, turned
 * about z, then y, then x, as 26.x's CuboidRotation.EulerXYZRotation does). BlockModelAngleMixin reads one into a
 * stand-in rotation (no turn about y) kept here with its turn; FaceBakeryMixin turns the element's corners by it.
 * Kept by the stand-in itself, not by its value: two such rotations about the same point stay apart.
 */
public final class ModelRotations {
	private static final Map<BlockElementRotation, Matrix4f> TURNS = Collections.synchronizedMap(new IdentityHashMap<>());

	private ModelRotations() {
	}

	public static BlockElementRotation euler(Vector3f origin, float x, float y, float z, boolean rescale) {
		Matrix4f turn = new Matrix4f().rotationZYX((float) Math.toRadians(z), (float) Math.toRadians(y), (float) Math.toRadians(x));
		if (rescale) {
			turn.scale(scale(turn, new Vector3f(1.0F, 0.0F, 0.0F)), scale(turn, new Vector3f(0.0F, 1.0F, 0.0F)), scale(turn, new Vector3f(0.0F, 0.0F, 1.0F)));
		}

		BlockElementRotation standIn = new BlockElementRotation(origin, net.minecraft.core.Direction.Axis.Y, 0.0F, rescale);
		TURNS.put(standIn, turn);
		return standIn;
	}

	private static float scale(Matrix4f turn, Vector3f axis) {
		Vector3f turned = turn.transformDirection(axis);
		return 1.0F / Math.max(Math.max(Math.abs(turned.x), Math.abs(turned.y)), Math.abs(turned.z));
	}

	/** The turn of a rotation read from a model of 26.x's, or null for 1.21.1's own kind. */
	public static @Nullable Matrix4f turn(BlockElementRotation rotation) {
		return TURNS.get(rotation);
	}
}
