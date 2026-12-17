package com.vvvlg.fairtrade.client.version;

import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import org.jspecify.annotations.Nullable;

/** 26.x's MapRenderState: on 1.21.1 only which map to draw (see Submits#map). */
public final class MapRenderState {
	private @Nullable MapId id;
	private @Nullable MapItemSavedData data;

	public void set(MapId id, MapItemSavedData data) {
		this.id = id;
		this.data = data;
	}

	public @Nullable MapId id() {
		return this.id;
	}

	public @Nullable MapItemSavedData data() {
		return this.data;
	}
}
