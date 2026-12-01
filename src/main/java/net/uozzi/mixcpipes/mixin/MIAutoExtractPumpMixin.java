package net.uozzi.mixcpipes.mixin;

import aztech.modern_industrialization.inventory.MIInventory;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.uozzi.mixcpipes.VirtualPump;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MIInventory.class, remap = false)
public abstract class MIAutoExtractPumpMixin {
    @WrapOperation(method = "autoExtractFluids", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getCapability(Lnet/neoforged/neoforge/capabilities/BlockCapability;Lnet/minecraft/core/BlockPos;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object uozzi$virtualPump(Level level, BlockCapability cap, BlockPos target, Object side, Operation original) {
        Object handler = original.call(level, cap, target, side);
        if (handler == null) VirtualPump.tryPressurize(level, target, (Direction) side);
        return handler;
    }
}