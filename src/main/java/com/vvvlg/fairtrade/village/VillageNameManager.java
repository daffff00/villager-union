package com.vvvlg.fairtrade.village;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.vvvlg.fairtrade.FairTrade;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * How many made-up village names there are for each type of village: data/&lt;namespace&gt;/fairtrade/village_names.json, a
 * number per villager type ({@code {"plains": 10}}). The names themselves are only in the lang files
 * (fairtrade.village.name.&lt;type&gt;.&lt;number&gt;, from 1), so every player reads them in their own language. A datapack adds
 * types in a file of its own; of two numbers for a type the larger counts.
 */
public final class VillageNameManager extends SimplePreparableReloadListener<Map<String, Integer>> {
	public static final VillageNameManager INSTANCE = new VillageNameManager();
	private static final String FILE = FairTrade.MOD_ID + "/village_names.json";

	private volatile Map<String, Integer> counts = Map.of();

	private VillageNameManager() {
	}

	@Override
	protected Map<String, Integer> prepare(ResourceManager manager, ProfilerFiller profiler) {
		Map<String, Integer> loaded = new HashMap<>();
		for (String namespace : manager.getNamespaces()) {
			Identifier id = Identifier.fromNamespaceAndPath(namespace, FILE);
			Optional<Resource> resource = manager.getResource(id);
			if (resource.isEmpty()) {
				continue;
			}

			try (Reader reader = resource.get().openAsReader()) {
				for (Map.Entry<String, JsonElement> entry : JsonParser.parseReader(reader).getAsJsonObject().entrySet()) {
					int count = entry.getValue().getAsInt();
					if (count > 0) {
						loaded.merge(entry.getKey(), count, Math::max);
					}
				}
			} catch (Exception e) {
				FairTrade.LOGGER.error("Failed to read the village names {}", id, e);
			}
		}

		return loaded;
	}

	@Override
	protected void apply(Map<String, Integer> loaded, ResourceManager manager, ProfilerFiller profiler) {
		this.counts = Map.copyOf(loaded);
		FairTrade.LOGGER.info("Loaded village names for {} types of villages", loaded.size());
	}

	/** How many names each type has. */
	public Map<String, Integer> counts() {
		return this.counts;
	}
}
