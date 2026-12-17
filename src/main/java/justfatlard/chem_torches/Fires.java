package justfatlard.chem_torches;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/**
 * Fire with something thrown in. Where it lands is a patch that burns its colour for a while, longer
 * the more was thrown: the fire there now, and fire that lights within reach while the patch lasts,
 * as it does over and over on a burning log. A fire goes back to orange when its patch runs out or
 * it does. Held in memory only: fire is gone long before a restart would matter.
 */
public final class Fires {
	/** How far from where it lands the colour reaches, each way. */
	static final int REACH = 2;
	/** How long one item colours the fire, in ticks. */
	static final int TICKS_EACH = 20 * 20;
	/** The longest a fire keeps a colour, however much is thrown in. */
	static final int LONGEST = 20 * 60 * 5;

	private record Patch(BlockPos centre, Additive additive, long until) {}

	private record Burning(Additive additive, long until) {}

	/** Per level, newest last. */
	private static final Map<ServerLevel, List<Patch>> PATCHES = new HashMap<>();
	private static final Map<ServerLevel, Map<BlockPos, Burning>> BURNING = new HashMap<>();

	private Fires() {}

	static void register() {
		ServerTickEvents.END_SERVER_TICK.register(Fires::burnDown);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			PATCHES.clear();
			BURNING.clear();
		});
	}

	/** Colour the fire round {@code centre}. False if there is none to colour. */
	public static boolean thrownIn(ServerLevel level, BlockPos centre, Additive additive, int count) {
		Patch patch = new Patch(centre.immutable(), additive,
			level.getGameTime() + Math.min(LONGEST, (long) TICKS_EACH * count));
		if (!catchFire(level, patch, true)) return false;
		PATCHES.computeIfAbsent(level, l -> new ArrayList<>()).add(patch);
		Painting.flare(level, centre, additive);
		return true;
	}

	/**
	 * Paint the fire in a patch's reach. {@code all} for a fresh throw, which recolours fire another
	 * patch already painted; otherwise only fire nothing has painted yet. True if any was painted.
	 */
	private static boolean catchFire(ServerLevel level, Patch patch, boolean all) {
		Map<BlockPos, Burning> burning = BURNING.computeIfAbsent(level, l -> new HashMap<>());
		Map<BlockPos, Additive> shown = new HashMap<>();
		BlockPos centre = patch.centre();
		for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-REACH, -REACH, -REACH), centre.offset(REACH, REACH, REACH))) {
			if (!all && burning.containsKey(pos)) continue;
			if (!level.isLoaded(pos) || !level.getBlockState(pos).is(Blocks.FIRE)) continue;
			BlockPos at = pos.immutable();
			burning.put(at, new Burning(patch.additive(), patch.until()));
			shown.put(at, patch.additive());
		}
		Painting.show(level, Painting.Source.FIRE, shown);
		return !shown.isEmpty();
	}

	private static void burnDown(MinecraftServer server) {
		if (BURNING.isEmpty() || server.getTickCount() % 10 != 0) return;
		BURNING.forEach((level, burning) -> {
			long now = level.getGameTime();
			List<BlockPos> out = new ArrayList<>();
			burning.entrySet().removeIf(entry -> {
				// Not loaded is over too: reading it would load it, and nobody is there to see it.
				BlockPos pos = entry.getKey();
				boolean over = entry.getValue().until() <= now || !level.isLoaded(pos)
					|| !level.getBlockState(pos).is(Blocks.FIRE);
				if (over) out.add(entry.getKey());
				return over;
			});
			Painting.hide(level, Painting.Source.FIRE, out);

			// Fire that lit since, in reach of a patch still burning: the newest patch's colour.
			List<Patch> patches = PATCHES.get(level);
			if (patches == null) return;
			patches.removeIf(patch -> patch.until() <= now);
			for (int i = patches.size() - 1; i >= 0; i--) {
				Patch patch = patches.get(i);
				catchFire(level, patch, false);
			}
		});
	}
}
