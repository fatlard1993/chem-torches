package justfatlard.chem_torches;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * Every coloured flame in a loaded chunk, and getting it onto every player's screen.
 *
 * <p>What a client draws is a Pandorical paint, which no client keeps past a reconnect or a change
 * of dimension, and which is keyed by position alone. So whatever burns a colour (a campfire, a
 * torch, a patch of fire) is shown here while its chunk is loaded, and painted again for whoever
 * arrives.
 *
 * <p>A spot can change hands within a tick: fire burns out and a torch is set where it was, a torch
 * is broken and a campfire built in its place. So each shown flame remembers which {@link Source}
 * showed it, and only that one can hide it.
 */
public final class Painting {
	/**
	 * An unpainted flame's tint: white with no alpha, so the cutout shader drops the colour layer
	 * whole and vanilla's flame behind it shows untouched.
	 */
	public static final int UNPAINTED = 0x00FFFFFF;

	/** What burns a colour at a spot. */
	public enum Source { CAMPFIRE, TORCH, FIRE }

	private record Shown(Source source, Additive additive) {}

	private static final Map<ServerLevel, Map<BlockPos, Shown>> SHOWN = new HashMap<>();

	private Painting() {}

	static void register() {
		PandoricalApi.blockTints().positional(UNPAINTED,
			"minecraft:campfire", "minecraft:torch", "minecraft:wall_torch", "minecraft:fire");

		PandoricalApi.onPlayerReady(player -> paintAll(player, player.level()));
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, from, to) -> {
			// Left painted, a flame behind would colour whatever stands at the same spot here.
			unpaintAll(player, from);
			paintAll(player, to);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> SHOWN.clear());
	}

	public static void show(ServerLevel level, Source source, BlockPos pos, Additive additive) {
		show(level, source, Map.of(pos.immutable(), additive));
	}

	public static void show(ServerLevel level, Source source, Map<BlockPos, Additive> flames) {
		if (flames.isEmpty()) return;
		Map<BlockPos, Shown> shown = SHOWN.computeIfAbsent(level, l -> new HashMap<>());
		Map<BlockPos, Integer> paint = new HashMap<>();
		flames.forEach((pos, additive) -> {
			shown.put(pos, new Shown(source, additive));
			paint.put(pos, additive.argb);
		});
		for (ServerPlayer player : level.players()) PandoricalApi.blockTints().paint(player, paint);
	}

	public static void hide(ServerLevel level, Source source, BlockPos pos) {
		hide(level, source, List.of(pos.immutable()));
	}

	/** Hide what this source showed at these spots; a spot another source has since taken stays. */
	public static void hide(ServerLevel level, Source source, Collection<BlockPos> positions) {
		Map<BlockPos, Shown> shown = SHOWN.get(level);
		if (shown == null) return;
		List<BlockPos> hidden = positions.stream()
			.filter(pos -> shown.get(pos) instanceof Shown s && s.source() == source && shown.remove(pos) != null)
			.toList();
		if (hidden.isEmpty()) return;
		for (ServerPlayer player : level.players()) PandoricalApi.blockTints().unpaint(player, hidden);
	}

	/** A puff of the colour and a whoosh, where something was just fed to a flame. */
	public static void flare(ServerLevel level, BlockPos pos, Additive additive) {
		level.sendParticles(new DustParticleOptions(additive.argb & 0xFFFFFF, 1.2F),
			pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 16, 0.2, 0.3, 0.2, 0.0);
		level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS,
			0.5F, 1.4F + level.getRandom().nextFloat() * 0.4F);
	}

	private static void paintAll(ServerPlayer player, ServerLevel level) {
		Map<BlockPos, Shown> shown = SHOWN.get(level);
		if (shown == null || shown.isEmpty()) return;
		Map<BlockPos, Integer> paint = new HashMap<>();
		shown.forEach((pos, flame) -> paint.put(pos, flame.additive().argb));
		PandoricalApi.blockTints().paint(player, paint);
	}

	private static void unpaintAll(ServerPlayer player, ServerLevel level) {
		Map<BlockPos, Shown> shown = SHOWN.get(level);
		if (shown == null || shown.isEmpty()) return;
		PandoricalApi.blockTints().unpaint(player, List.copyOf(shown.keySet()));
	}
}
