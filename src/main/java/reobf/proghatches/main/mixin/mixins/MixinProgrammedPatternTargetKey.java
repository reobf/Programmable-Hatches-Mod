package reobf.proghatches.main.mixin.mixins;

import net.minecraftforge.common.util.ForgeDirection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.api.crafting.IPatternTargetKeyProvider;
import gregtech.api.interfaces.IConfigurationCircuitSupport;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import reobf.proghatches.gt.cover.IProgrammer;
import reobf.proghatches.gt.metatileentity.util.IProgrammingCoverBlacklisted;
import reobf.proghatches.gt.metatileentity.util.ProgrammableTargetKey;

/**
 * A GT machine or bus with a programming cover takes its circuits from the programming circuits a pattern brings, so
 * AE2's "Send to interface" panel has to check such patterns with the circuit they carry, not the one the machine
 * holds now.
 */
@Mixin(value = MetaTileEntity.class, remap = false)
public abstract class MixinProgrammedPatternTargetKey {

    @Inject(method = "getCapability", at = @At("HEAD"), cancellable = true, require = 1)
    private void proghatches$programmedTargetKey(Class<?> capability, ForgeDirection side,
        CallbackInfoReturnable<Object> cir) {
        if (capability != IPatternTargetKeyProvider.class) return;
        MetaTileEntity self = (MetaTileEntity) (Object) this;
        if (!(self instanceof IConfigurationCircuitSupport) || self instanceof IProgrammingCoverBlacklisted) return;
        IGregTechTileEntity base = self.getBaseMetaTileEntity();
        if (base == null || !hasProgrammer(base)) return;
        cir.setReturnValue((IPatternTargetKeyProvider) () -> ProgrammableTargetKey.forProgrammedMachine(self.getTargetKey()));
    }

    private static boolean hasProgrammer(IGregTechTileEntity base) {
        for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
            if (base.getCoverAtSide(d) instanceof IProgrammer) return true;
        }
        return false;
    }
}
