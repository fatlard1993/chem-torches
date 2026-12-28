package justfatlard.chem_torches;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipePropertySet;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Campfires fed by hand or by throwing. The colour lives on the campfire's block entity, so it is
 * saved with the chunk and goes when the campfire does, or when the fire is put out.
 */
public final class Campfires {
	public static final AttachmentType<Additive> ADDITIVE = AttachmentRegistry.createPersistent(
		ChemTorches.id("additive"), Additive.CODEC);

	/** Campfires loaded this tick, read at the end of it, once their saved data is in. */
	private static final List<CampfireBlockEntity> ARRIVED = new ArrayList<>();

	private Campfires() {}

	static void register() {
		UseBlockCallback.EVENT.register(Campfires::feed);

		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, level) -> {
			if (blockEntity instanceof CampfireBlockEntity campfire) ARRIVED.add(campfire);
		});
		// Comes for a campfire broken as well as one whose chunk unloads.
		ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((blockEntity, level) -> {
			if (blockEntity instanceof CampfireBlockEntity) Painting.hide(level, Painting.Source.CAMPFIRE, blockEntity.getBlockPos());
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> showArrived());
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> ARRIVED.clear());
	}

	public static Optional<Additive> at(Level level, BlockPos pos) {
		if (!(level.getBlockEntity(pos) instanceof CampfireBlockEntity campfire)) return Optional.empty();
		return Optional.ofNullable(campfire.getAttached(ADDITIVE));
	}

	/** A lit campfire that would take this, its colour not already that. */
	public static Optional<CampfireBlockEntity> takes(Level level, BlockPos pos, Additive additive) {
		BlockState state = level.getBlockState(pos);
		if (!state.is(Blocks.CAMPFIRE) || !state.getValue(CampfireBlock.LIT)) return Optional.empty();
		if (!(level.getBlockEntity(pos) instanceof CampfireBlockEntity campfire)) return Optional.empty();
		if (campfire.getAttached(ADDITIVE) == additive) return Optional.empty();
		return Optional.of(campfire);
	}

	private static InteractionResult feed(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (player.isSpectator()) return InteractionResult.PASS;
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		if (!state.is(Blocks.CAMPFIRE) || !state.getValue(CampfireBlock.LIT)) return InteractionResult.PASS;
		ItemStack stack = player.getItemInHand(hand);
		Optional<Additive> additive = Additive.of(stack);
		if (additive.isEmpty() || cooks(level, stack)) return InteractionResult.PASS;

		// Taken even when nothing changes, or the click carries on to the item: dried kelp gets
		// eaten and a sulfur block gets placed against the fire.
		if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
		takes(level, pos, additive.get()).ifPresent(campfire -> {
			stack.consume(1, player);
			colour(server, campfire, additive.get());
		});
		return InteractionResult.SUCCESS;
	}

	/** A potato held to a campfire is there to be baked. */
	private static boolean cooks(Level level, ItemStack stack) {
		return level.recipeAccess().propertySet(RecipePropertySet.CAMPFIRE_INPUT).test(stack);
	}

	public static void colour(ServerLevel level, CampfireBlockEntity campfire, Additive additive) {
		campfire.setAttached(ADDITIVE, additive);
		campfire.setChanged();
		Painting.show(level, Painting.Source.CAMPFIRE, campfire.getBlockPos(), additive);
		Painting.flare(level, campfire.getBlockPos(), additive);
	}

	/** Water, a shovel or a splash potion puts the fire out, and the colour goes with it. */
	public static void doused(LevelAccessor accessor, BlockPos pos) {
		if (!(accessor instanceof ServerLevel level)) return;
		if (!(level.getBlockEntity(pos) instanceof CampfireBlockEntity campfire)) return;
		if (campfire.removeAttached(ADDITIVE) == null) return;
		campfire.setChanged();
		Painting.hide(level, Painting.Source.CAMPFIRE, pos);
	}

	private static void showArrived() {
		if (ARRIVED.isEmpty()) return;
		for (CampfireBlockEntity campfire : ARRIVED) {
			if (campfire.isRemoved() || !(campfire.getLevel() instanceof ServerLevel level)) continue;
			Additive additive = campfire.getAttached(ADDITIVE);
			if (additive != null) Painting.show(level, Painting.Source.CAMPFIRE, campfire.getBlockPos(), additive);
		}
		ARRIVED.clear();
	}
}
