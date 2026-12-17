package justfatlard.chem_torches;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Places a vanilla torch, standing or on a wall as the torch would, and colours it. Not a block item:
 * claiming the torch block for this item would make every plain torch pick and drop as this one.
 */
public class ColouredTorchItem extends Item {
	private final Additive additive;

	public ColouredTorchItem(Additive additive, Properties properties) {
		super(properties);
		this.additive = additive;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		BlockHitResult hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(),
			context.getClickedPos(), context.isInside());
		BlockPlaceContext place = new BlockPlaceContext(context.getLevel(), context.getPlayer(),
			context.getHand(), new ItemStack(Items.TORCH), hit);
		InteractionResult result = ((BlockItem) Items.TORCH).place(place);
		if (!result.consumesAction()) return result;

		if (context.getLevel() instanceof ServerLevel level) {
			Torches.lit(level, place.getClickedPos(), this.additive);
		}
		context.getItemInHand().consume(1, context.getPlayer());
		return result;
	}
}
