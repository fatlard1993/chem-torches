package justfatlard.chem_torches.integration;

import justfatlard.block_tip.api.BlockTipApi;
import justfatlard.chem_torches.Torches;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * A coloured torch is a plain torch block with its colour kept beside it, so Block Tip would call
 * every one a Torch and draw the plain one. Named and drawn as the item it breaks into instead.
 */
public final class TorchTips {
	private TorchTips() {}

	public static void register() {
		// The item's key, as Block Tip sends a block's own name: the player's game puts it in their language.
		BlockTipApi.name((level, pos, state, player) -> {
			Item item = Torches.isTorch(state) ? Torches.itemAt(level, pos) : null;
			return item == null ? null : item.getDescriptionId();
		});
		BlockTipApi.icon((level, pos, state, player) -> {
			Item item = Torches.isTorch(state) ? Torches.itemAt(level, pos) : null;
			return item == null ? null : new ItemStack(item);
		});
	}
}
