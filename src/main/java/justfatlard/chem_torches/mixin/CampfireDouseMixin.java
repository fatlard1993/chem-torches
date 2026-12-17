package justfatlard.chem_torches.mixin;

import justfatlard.chem_torches.Campfires;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CampfireBlock.class)
public abstract class CampfireDouseMixin {
	@Inject(method = "douse", at = @At("HEAD"))
	private static void chemTorches$washOut(Entity source, LevelAccessor level, BlockPos pos, BlockState state,
			CallbackInfo ci) {
		Campfires.doused(level, pos);
	}
}
