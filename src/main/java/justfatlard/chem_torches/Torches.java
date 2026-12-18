package justfatlard.chem_torches;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import justfatlard.pandorical.api.ItemRegistration;
import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Coloured torches. Each is a vanilla torch, standing or on a wall, painted its colour: the client
 * draws a real torch, flame particles and all, and Pandorical colours those as it colours the
 * flame. Which torches are coloured is kept on their chunk.
 *
 * <p>Copper has none: vanilla's copper torch is the green one.
 */
public final class Torches {
	private record Coloured(BlockPos pos, Additive additive) {
		static final Codec<Coloured> CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("pos").forGetter(Coloured::pos),
			Additive.CODEC.fieldOf("additive").forGetter(Coloured::additive)).apply(i, Coloured::new));
	}

	/** The coloured torches standing in a chunk. Replaced whole on every change, never mutated. */
	public static final AttachmentType<Map<BlockPos, Additive>> COLOURED = AttachmentRegistry.createPersistent(
		ChemTorches.id("torches"), Coloured.CODEC.listOf().xmap(
			list -> {
				Map<BlockPos, Additive> map = new HashMap<>();
				list.forEach(c -> map.put(c.pos(), c.additive()));
				return Map.copyOf(map);
			},
			map -> map.entrySet().stream().map(e -> new Coloured(e.getKey(), e.getValue())).toList()));

	public static final Map<Additive, Item> ITEMS = new EnumMap<>(Additive.class);

	/** Torches that stopped being torches this tick, let go of at the end of it. */
	private static final Map<ServerLevel, List<BlockPos>> GONE = new HashMap<>();

	private Torches() {}

	static void register() {
		Item after = Items.COPPER_TORCH;
		List<Item> made = new ArrayList<>();
		for (Additive additive : Additive.values()) {
			if (additive == Additive.COPPER) continue;
			String name = additive.getSerializedName() + "_torch";
			ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, ChemTorches.id(name));
			Item item = Registry.register(BuiltInRegistries.ITEM, key,
				new ColouredTorchItem(additive, new Item.Properties().setId(key)));
			PandoricalApi.content().registerItem(ChemTorches.MOD_ID + ":" + name, new ItemRegistration()
				.model(ChemTorches.MOD_ID + ":item/" + name));
			ITEMS.put(additive, item);
			made.add(item);
		}
		// Beside the copper torch, the one vanilla already colours.
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> {
			Item previous = after;
			for (Item item : made) {
				output.insertAfter(previous, item);
				previous = item;
			}
		});

		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, newlyGenerated) -> {
			Map<BlockPos, Additive> coloured = chunk.getAttached(COLOURED);
			if (coloured != null) Painting.show(level, Painting.Source.TORCH, coloured);
		});
		ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
			Map<BlockPos, Additive> coloured = chunk.getAttached(COLOURED);
			if (coloured != null) Painting.hide(level, Painting.Source.TORCH, coloured.keySet());
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> letGo());
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> GONE.clear());
	}

	public static boolean isTorch(BlockState state) {
		return state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH);
	}

	public static Additive at(ServerLevel level, BlockPos pos) {
		Map<BlockPos, Additive> coloured = level.getChunkAt(pos).getAttached(COLOURED);
		return coloured == null ? null : coloured.get(pos);
	}

	public static void lit(ServerLevel level, BlockPos pos, Additive additive) {
		LevelChunk chunk = level.getChunkAt(pos);
		Map<BlockPos, Additive> coloured = new HashMap<>(chunk.getAttachedOrElse(COLOURED, Map.of()));
		coloured.put(pos.immutable(), additive);
		chunk.setAttached(COLOURED, Map.copyOf(coloured));
		chunk.markUnsaved();
		// A coloured torch set where one was taken down this tick is this one, not the one gone.
		List<BlockPos> gone = GONE.get(level);
		if (gone != null) gone.remove(pos);
		Painting.show(level, Painting.Source.TORCH, pos, additive);
	}

	/**
	 * A torch block changed into something else. Not let go of yet: when a torch is broken its drops
	 * are worked out after it is gone as often as before, and they need its colour.
	 */
	public static void changed(LevelChunk chunk, BlockPos pos) {
		if (!(chunk.getLevel() instanceof ServerLevel level)) return;
		Map<BlockPos, Additive> coloured = chunk.getAttached(COLOURED);
		if (coloured == null || !coloured.containsKey(pos)) return;
		GONE.computeIfAbsent(level, l -> new ArrayList<>()).add(pos.immutable());
	}

	/** The coloured torch item standing here, or null for a plain torch or none. */
	public static Item itemAt(ServerLevel level, BlockPos pos) {
		Additive additive = at(level, pos);
		return additive == null ? null : ITEMS.get(additive);
	}

	/** What a coloured torch picks as in creative: itself, where vanilla would give a plain torch. */
	public static ItemStack picked(ServerLevel level, BlockPos pos, ItemStack vanilla) {
		Additive additive = at(level, pos);
		Item item = additive == null ? null : ITEMS.get(additive);
		return item == null || !vanilla.is(Items.TORCH) ? vanilla : new ItemStack(item, vanilla.getCount());
	}

	/** What a broken torch drops: its own coloured torch, where vanilla would give a plain one. */
	public static List<ItemStack> drops(ServerLevel level, BlockPos pos, List<ItemStack> vanilla) {
		Additive additive = at(level, pos);
		Item item = additive == null ? null : ITEMS.get(additive);
		if (item == null) return vanilla;
		return vanilla.stream()
			.map(stack -> stack.is(Items.TORCH) ? new ItemStack(item, stack.getCount()) : stack)
			.toList();
	}

	private static void letGo() {
		if (GONE.isEmpty()) return;
		GONE.forEach((level, positions) -> {
			List<BlockPos> hidden = new ArrayList<>();
			// Gone whatever stands there now: a plain torch set in its place the same tick is plain.
			for (BlockPos pos : positions) {
				LevelChunk chunk = level.getChunkAt(pos);
				Map<BlockPos, Additive> coloured = new HashMap<>(chunk.getAttachedOrElse(COLOURED, Map.of()));
				if (coloured.remove(pos) == null) continue;
				if (coloured.isEmpty()) chunk.removeAttached(COLOURED);
				else chunk.setAttached(COLOURED, Map.copyOf(coloured));
				chunk.markUnsaved();
				hidden.add(pos);
			}
			Painting.hide(level, Painting.Source.TORCH, hidden);
		});
		GONE.clear();
	}
}
