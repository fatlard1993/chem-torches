package justfatlard.chem_torches.mixin;

import java.util.List;

import justfatlard.chem_torches.Torches;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every way a block drops, by hand, by losing its wall or by explosion, comes through here. */
@Mixin(BlockBehaviour.class)
public abstract class TorchDropsMixin {
	@Inject(method = "getDrops", at = @At("RETURN"), cancellable = true)
	private void chemTorches$colouredDrops(BlockState state, LootParams.Builder params,
			CallbackInfoReturnable<List<ItemStack>> cir) {
		if (!Torches.isTorch(state)) return;
		Vec3 origin = params.getOptionalParameter(LootContextParams.ORIGIN);
		if (origin == null) return;
		cir.setReturnValue(Torches.drops(params.getLevel(), BlockPos.containing(origin), cir.getReturnValue()));
	}
}
