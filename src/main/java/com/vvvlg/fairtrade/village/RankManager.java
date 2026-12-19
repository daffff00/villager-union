package com.vvvlg.fairtrade.village;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.core.RankMath;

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

import org.jspecify.annotations.Nullable;

/**
 * Loads the ranks of villages from data/&lt;namespace&gt;/fairtrade/village_ranks/&lt;name&gt;.json on every datapack (re)load
 * ({@link RankMath.Rank}). A datapack adds a rank with a new file, or changes the mod's own with a file of the same name.
 */
public final class RankManager extends SimplePreparableReloadListener<Map<Identifier, RankMath.Rank>> {
	public static final RankManager INSTANCE = new RankManager();
	private static final FileToIdConverter LISTER = FileToIdConverter.json(FairTrade.MOD_ID + "/village_ranks");

	private volatile Ladder ladder = new Ladder(List.of(), List.of());

	private RankManager() {
	}

	/** The ranks, the lowest first, and the ids of their files, in the same order. */
	public record Ladder(List<String> ids, List<RankMath.Rank> ranks) {
		public int size() {
			return this.ranks.size();
		}

		/** The rank of this id, or null. */
		public RankMath.@Nullable Rank byId(String id) {
			int place = this.ids.indexOf(id);
			return place < 0 ? null : this.ranks.get(place);
		}
	}

	@Override
	protected Map<Identifier, RankMath.Rank> prepare(ResourceManager manager, ProfilerFiller profiler) {
		Map<Identifier, RankMath.Rank> loaded = new HashMap<>();
		for (Map.Entry<Identifier, Resource> entry : LISTER.listMatchingResources(manager).entrySet()) {
			Identifier id = LISTER.fileToId(entry.getKey());
			try (Reader reader = entry.getValue().openAsReader()) {
				JsonElement json = JsonParser.parseReader(reader);
				RankMath.Rank.CODEC.parse(JsonOps.INSTANCE, json)
					.resultOrPartial(error -> FairTrade.LOGGER.error("Invalid village rank {} ({}): {}", id, entry.getKey(), error))
					.ifPresent(rank -> loaded.put(id, rank));
			} catch (Exception e) {
				FairTrade.LOGGER.error("Failed to read village rank {} ({})", id, entry.getKey(), e);
			}
		}

		return loaded;
	}

	@Override
	protected void apply(Map<Identifier, RankMath.Rank> loaded, ResourceManager manager, ProfilerFiller profiler) {
		List<Identifier> ids = new ArrayList<>(loaded.keySet());
		ids.sort(Comparator.comparingInt((Identifier id) -> loaded.get(id).order()).thenComparing(Identifier::toString));
		this.ladder = new Ladder(ids.stream().map(Identifier::toString).toList(), ids.stream().map(loaded::get).toList());
		FairTrade.LOGGER.info("Loaded {} village ranks", ids.size());
	}

	public Ladder ladder() {
		return this.ladder;
	}
}
