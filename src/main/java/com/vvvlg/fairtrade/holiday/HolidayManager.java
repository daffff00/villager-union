package com.vvvlg.fairtrade.holiday;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.FairTrade;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Loads holidays from data/&lt;namespace&gt;/fairtrade/holidays/&lt;name&gt;.json on every datapack (re)load. A datapack
 * adds a holiday with a new file, or changes the mod's own with a file of the same name.
 */
public final class HolidayManager extends SimplePreparableReloadListener<Map<Identifier, Holiday>> {
	public static final HolidayManager INSTANCE = new HolidayManager();
	private static final FileToIdConverter LISTER = FileToIdConverter.json(FairTrade.MOD_ID + "/holidays");

	/** By id, sorted: where two overlap, the first one is on. */
	private volatile List<Entry> holidays = List.of();

	private HolidayManager() {
	}

	/** A holiday with the id of its file. */
	public record Entry(Identifier id, Holiday holiday) {
	}

	@Override
	protected Map<Identifier, Holiday> prepare(ResourceManager manager, ProfilerFiller profiler) {
		Map<Identifier, Holiday> loaded = new HashMap<>();
		for (Map.Entry<Identifier, Resource> entry : LISTER.listMatchingResources(manager).entrySet()) {
			Identifier id = LISTER.fileToId(entry.getKey());
			try (Reader reader = entry.getValue().openAsReader()) {
				JsonElement json = JsonParser.parseReader(reader);
				Holiday.CODEC.parse(JsonOps.INSTANCE, json)
					.resultOrPartial(error -> FairTrade.LOGGER.error("Invalid holiday {} ({}): {}", id, entry.getKey(), error))
					.ifPresent(holiday -> loaded.put(id, holiday));
			} catch (Exception e) {
				FairTrade.LOGGER.error("Failed to read holiday {} ({})", id, entry.getKey(), e);
			}
		}

		return loaded;
	}

	@Override
	protected void apply(Map<Identifier, Holiday> loaded, ResourceManager manager, ProfilerFiller profiler) {
		List<Entry> sorted = new ArrayList<>();
		loaded.forEach((id, holiday) -> sorted.add(new Entry(id, holiday)));
		sorted.sort(Comparator.comparing(entry -> entry.id().toString()));
		this.holidays = List.copyOf(sorted);
		Holidays.reloaded();
		FairTrade.LOGGER.info("Loaded {} holidays", sorted.size());
	}

	public List<Entry> all() {
		return this.holidays;
	}
}
