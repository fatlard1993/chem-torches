package justfatlard.chem_torches.mixin;

import justfatlard.chem_torches.Torches;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Picking a block is the server's: it asks the state for the stack, and a coloured torch answers. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class TorchPickMixin {
	@Inject(method = "getCloneItemStack", at = @At("RETURN"), cancellable = true)
	private void chemTorches$pickColoured(LevelReader level, BlockPos pos, boolean includeData,
			CallbackInfoReturnable<ItemStack> cir) {
		if (level instanceof ServerLevel server && Torches.isTorch((BlockState) (Object) this)) {
			cir.setReturnValue(Torches.picked(server, pos, cir.getReturnValue()));
		}
	}
}
