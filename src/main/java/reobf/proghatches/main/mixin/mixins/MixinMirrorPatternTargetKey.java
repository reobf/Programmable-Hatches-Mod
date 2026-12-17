package reobf.proghatches.main.mixin.mixins;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import appeng.api.networking.crafting.ICraftingPatternDetails;
import gregtech.api.util.GTRecipe;
import reobf.proghatches.gt.metatileentity.util.MirrorKeyMachineSupply;

/**
 * PH's copy of GT's pattern target key also counts the fluids the machine supplies: the recipe search sees them, and a
 * recipe fluid the pattern lacks is taken from them in the exact amount. Everything else is GT's own check. Only PH's
 * copy is patched, so GT's keys need no switch.
 */
@Mixin(targets = "reobf.proghatches.gt.metatileentity.util.MirrorPatternTargetKey", remap = false)
public abstract class MixinMirrorPatternTargetKey implements MirrorKeyMachineSupply {

    @Unique
    private FluidStack[] ph$machineFluids;

    @Override
    public void ph$setMachineFluids(FluidStack[] fluids) {
        ph$machineFluids = fluids;
    }

    @Override
    public FluidStack[] ph$getMachineFluids() {
        return ph$machineFluids;
    }

    @Shadow
    private static long outputMultiplier(GTRecipe recipe, ICraftingPatternDetails pattern) {
        throw new AssertionError();
    }

    @Shadow
    private static long inputMultiplier(GTRecipe recipe, List<ItemStack> patternItems, FluidStack[] patternFluids) {
        throw new AssertionError();
    }

    @Shadow
    private static FluidStack firstProvided(GTRecipe recipe, int slot, FluidStack[] patternFluids) {
        throw new AssertionError();
    }

    @ModifyArg(
        method = "fits",
        at = @At(
            value = "INVOKE",
            target = "Lgregtech/api/recipe/FindRecipeQuery;fluids([Lnet/minecraftforge/fluids/FluidStack;)Lgregtech/api/recipe/FindRecipeQuery;"),
        require = 1)
    private FluidStack[] ph$searchWithMachineFluids(FluidStack[] patternFluids) {
        if (ph$machineFluids == null || ph$machineFluids.length == 0) return patternFluids;
        FluidStack[] all = Arrays.copyOf(patternFluids, patternFluids.length + ph$machineFluids.length);
        for (int i = 0; i < ph$machineFluids.length; i++) {
            all[patternFluids.length + i] = new FluidStack(ph$machineFluids[i], Integer.MAX_VALUE);
        }
        return all;
    }

    @WrapOperation(
        method = "fits",
        at = @At(
            value = "INVOKE",
            target = "Lreobf/proghatches/gt/metatileentity/util/MirrorPatternTargetKey;isRecipeMultiple(Lgregtech/api/util/GTRecipe;Lappeng/api/networking/crafting/ICraftingPatternDetails;Ljava/util/List;[Lnet/minecraftforge/fluids/FluidStack;)Z"),
        require = 1)
    private boolean ph$machineFillsMissingFluids(GTRecipe recipe, ICraftingPatternDetails pattern,
        List<ItemStack> patternItems, FluidStack[] patternFluids, Operation<Boolean> original) {
        if (ph$machineFluids == null || ph$machineFluids.length == 0 || recipe.mFluidInputs == null) {
            return original.call(recipe, pattern, patternItems, patternFluids);
        }
        long multiplier = outputMultiplier(recipe, pattern);
        if (multiplier == 0) multiplier = inputMultiplier(recipe, patternItems, patternFluids);
        if (multiplier <= 0) return original.call(recipe, pattern, patternItems, patternFluids);

        List<FluidStack> fluids = new ArrayList<>(Arrays.asList(patternFluids));
        for (int slot = 0; slot < recipe.mFluidInputs.length; slot++) {
            if (recipe.mFluidInputs[slot] == null || firstProvided(recipe, slot, patternFluids) != null) continue;
            FluidStack supplied = firstProvided(recipe, slot, ph$machineFluids);
            if (supplied == null) continue;
            long amount = supplied.amount * multiplier;
            if (amount > Integer.MAX_VALUE) return false;
            fluids.add(new FluidStack(supplied, (int) amount));
        }
        return original.call(recipe, pattern, patternItems, fluids.toArray(new FluidStack[0]));
    }
}
