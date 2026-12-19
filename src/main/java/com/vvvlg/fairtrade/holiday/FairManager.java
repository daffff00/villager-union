package com.vvvlg.fairtrade.holiday;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.FairTrade;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import org.jspecify.annotations.Nullable;

/** Loads the towns' fairs from data/&lt;namespace&gt;/fairtrade/fairs/&lt;name&gt;.json on every datapack (re)load ({@link Fair}). */
public final class FairManager extends SimplePreparableReloadListener<Map<Identifier, Fair>> {
	public static final FairManager INSTANCE = new FairManager();
	private static final FileToIdConverter LISTER = FileToIdConverter.json(FairTrade.MOD_ID + "/fairs");

	private volatile Map<String, Fair> fairs = Map.of();

	private FairManager() {
	}

	@Override
	protected Map<Identifier, Fair> prepare(ResourceManager manager, ProfilerFiller profiler) {
		Map<Identifier, Fair> loaded = new HashMap<>();
		for (Map.Entry<Identifier, Resource> entry : LISTER.listMatchingResources(manager).entrySet()) {
			Identifier id = LISTER.fileToId(entry.getKey());
			try (Reader reader = entry.getValue().openAsReader()) {
				JsonElement json = JsonParser.parseReader(reader);
				Fair.CODEC.parse(JsonOps.INSTANCE, json)
					.resultOrPartial(error -> FairTrade.LOGGER.error("Invalid fair {} ({}): {}", id, entry.getKey(), error))
					.ifPresent(fair -> loaded.put(id, fair));
			} catch (Exception e) {
				FairTrade.LOGGER.error("Failed to read fair {} ({})", id, entry.getKey(), e);
			}
		}

		return loaded;
	}

	@Override
	protected void apply(Map<Identifier, Fair> loaded, ResourceManager manager, ProfilerFiller profiler) {
		Map<String, Fair> byId = new HashMap<>();
		loaded.forEach((id, fair) -> byId.put(id.toString(), fair));
		this.fairs = Map.copyOf(byId);
		FairTrade.LOGGER.info("Loaded {} fairs", byId.size());
	}

	/** The fair of this id ("fairtrade:town"), or null. */
	public @Nullable Fair byId(String id) {
		return this.fairs.get(id);
	}
}
