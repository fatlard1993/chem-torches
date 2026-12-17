package justfatlard.chem_torches;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/** Something a fire can be fed, thrown into one. */
public final class Thrown {
	private Thrown() {}

	public static void tick(ServerLevel level, ItemEntity thrown) {
		ItemStack stack = thrown.getItem();
		Optional<Additive> additive = Additive.of(stack);
		if (additive.isEmpty()) return;
		BlockPos pos = thrown.blockPosition();

		// Fire burns the lot, as it burns anything thrown in; the colour lasts by how much.
		if (level.getBlockState(pos).is(Blocks.FIRE)) {
			if (Fires.thrownIn(level, pos, additive.get(), stack.getCount())) thrown.discard();
			return;
		}
		// A campfire burns nothing that lies on it, so it takes one, as by hand.
		Campfires.takes(level, pos, additive.get()).ifPresent(campfire -> {
			stack.shrink(1);
			if (stack.isEmpty()) thrown.discard();
			else thrown.setItem(stack);
			Campfires.colour(level, campfire, additive.get());
		});
	}
}
