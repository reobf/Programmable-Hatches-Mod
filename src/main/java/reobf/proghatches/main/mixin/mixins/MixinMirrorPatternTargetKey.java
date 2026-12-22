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
import gregtech.api.util.GTOreDictUnificator;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTUtility;
import reobf.proghatches.gt.metatileentity.util.MirrorKeyMachineSupply;

/**
 * PH's copy of GT's pattern target key also counts what the machine supplies itself: the recipe search sees those items
 * and fluids, and whatever the pattern lacks of a consumed recipe input is taken from them, if they hold enough. GT's
 * own check then runs on the pattern plus that share. Only PH's copy is patched, so GT's keys need no switch.
 */
@Mixin(targets = "reobf.proghatches.gt.metatileentity.util.MirrorPatternTargetKey", remap = false)
public abstract class MixinMirrorPatternTargetKey implements MirrorKeyMachineSupply {

    @Unique
    private ItemStack[] ph$machineItems;
    @Unique
    private FluidStack[] ph$machineFluids;

    @Override
    public void ph$setMachineSupply(ItemStack[] items, FluidStack[] fluids) {
        ph$machineItems = items;
        ph$machineFluids = fluids;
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

    @Unique
    private boolean ph$suppliesNothing() {
        return (ph$machineItems == null || ph$machineItems.length == 0)
            && (ph$machineFluids == null || ph$machineFluids.length == 0);
    }

    @ModifyArg(
        method = "fits",
        at = @At(
            value = "INVOKE",
            target = "Lgregtech/api/recipe/FindRecipeQuery;items([Lnet/minecraft/item/ItemStack;)Lgregtech/api/recipe/FindRecipeQuery;"),
        require = 1)
    private ItemStack[] ph$searchWithMachineItems(ItemStack[] inputs) {
        if (ph$machineItems == null || ph$machineItems.length == 0) return inputs;
        ItemStack[] all = Arrays.copyOf(inputs, inputs.length + ph$machineItems.length);
        System.arraycopy(ph$machineItems, 0, all, inputs.length, ph$machineItems.length);
        return all;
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
        System.arraycopy(ph$machineFluids, 0, all, patternFluids.length, ph$machineFluids.length);
        return all;
    }

    @WrapOperation(
        method = "fits",
        at = @At(
            value = "INVOKE",
            target = "Lreobf/proghatches/gt/metatileentity/util/MirrorPatternTargetKey;isRecipeMultiple(Lgregtech/api/util/GTRecipe;Lappeng/api/networking/crafting/ICraftingPatternDetails;Ljava/util/List;[Lnet/minecraftforge/fluids/FluidStack;)Z"),
        require = 1)
    private boolean ph$machineFillsWhatThePatternLacks(GTRecipe recipe, ICraftingPatternDetails pattern,
        List<ItemStack> patternItems, FluidStack[] patternFluids, Operation<Boolean> original) {
        if (ph$suppliesNothing()) return original.call(recipe, pattern, patternItems, patternFluids);
        long multiplier = outputMultiplier(recipe, pattern);
        if (multiplier == 0) multiplier = inputMultiplier(recipe, patternItems, patternFluids);
        if (multiplier <= 0) return original.call(recipe, pattern, patternItems, patternFluids);

        List<ItemStack> items = new ArrayList<>(patternItems);
        if (ph$machineItems != null) {
            for (GTRecipe.RecipeItemInput input : recipe.getCachedCombinedItemInputs()) {
                if (input.inputAmount <= 0) continue;
                long missing = input.inputAmount * multiplier;
                for (ItemStack stack : patternItems) {
                    if (input.matchesRecipe(GTOreDictUnificator.getAssociation(stack), stack)) missing -= stack.stackSize;
                }
                for (ItemStack stack : ph$machineItems) {
                    if (missing <= 0) break;
                    if (!input.matchesRecipe(GTOreDictUnificator.getAssociation(stack), stack)) continue;
                    long taken = Math.min(missing, stack.stackSize);
                    items.add(GTUtility.copyAmountUnsafe((int) taken, stack));
                    missing -= taken;
                }
            }
        }

        List<FluidStack> fluids = new ArrayList<>(Arrays.asList(patternFluids));
        if (ph$machineFluids != null && recipe.mFluidInputs != null) {
            for (int slot = 0; slot < recipe.mFluidInputs.length; slot++) {
                if (recipe.mFluidInputs[slot] == null) continue;
                FluidStack wanted = firstProvided(recipe, slot, patternFluids);
                long missing;
                if (wanted == null) {
                    wanted = firstProvided(recipe, slot, ph$machineFluids);
                    if (wanted == null) continue;
                    // A fluid the recipe does not consume only has to be there.
                    if (wanted.amount <= 0) {
                        fluids.add(new FluidStack(wanted, 0));
                        continue;
                    }
                    missing = (long) wanted.amount * multiplier;
                } else {
                    missing = (long) wanted.amount * multiplier;
                    for (FluidStack fluid : patternFluids) if (fluid.isFluidEqual(wanted)) missing -= fluid.amount;
                }
                for (FluidStack fluid : ph$machineFluids) {
                    if (missing <= 0) break;
                    if (!fluid.isFluidEqual(wanted)) continue;
                    long taken = Math.min(missing, fluid.amount);
                    fluids.add(new FluidStack(wanted, (int) taken));
                    missing -= taken;
                }
            }
        }
        return original.call(recipe, pattern, items, fluids.toArray(new FluidStack[0]));
    }
}
