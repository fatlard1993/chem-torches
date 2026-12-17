package justfatlard.chem_torches.mixin;

import justfatlard.chem_torches.Thrown;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void chemTorches$intoTheFire(CallbackInfo ci) {
		ItemEntity self = (ItemEntity) (Object) this;
		if (!self.isRemoved() && self.level() instanceof ServerLevel level) Thrown.tick(level, self);
	}
}
