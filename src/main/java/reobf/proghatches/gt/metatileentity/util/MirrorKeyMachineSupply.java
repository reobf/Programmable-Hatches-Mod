package reobf.proghatches.gt.metatileentity.util;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/**
 * Added to {@link MirrorPatternTargetKey} by a mixin: the items and fluids the machine supplies itself, such as what a
 * hatch pulls from ME, which a pattern then does not need to bring. Their stack sizes and amounts are how much the
 * machine can give; {@link MirrorKeys#UNLIMITED} stands for as much as needed.
 */
public interface MirrorKeyMachineSupply {

    void ph$setMachineSupply(ItemStack[] items, FluidStack[] fluids);
}
