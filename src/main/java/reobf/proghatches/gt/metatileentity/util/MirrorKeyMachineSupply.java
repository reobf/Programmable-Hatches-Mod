package reobf.proghatches.gt.metatileentity.util;

import net.minecraftforge.fluids.FluidStack;

/**
 * Added to {@link MirrorPatternTargetKey} by a mixin: the fluids the machine supplies itself, such as gas a hatch pulls
 * from ME, which a pattern then does not need to bring.
 */
public interface MirrorKeyMachineSupply {

    void ph$setMachineFluids(FluidStack[] fluids);

    FluidStack[] ph$getMachineFluids();
}
