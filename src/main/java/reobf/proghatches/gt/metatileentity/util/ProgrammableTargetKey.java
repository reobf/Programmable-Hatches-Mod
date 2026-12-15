package reobf.proghatches.gt.metatileentity.util;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import net.minecraft.item.ItemStack;

import appeng.api.crafting.IPatternTargetKey;
import appeng.api.crafting.PatternMatch;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import appeng.util.item.AEItemStack;
import gregtech.api.util.GTUtility;
import gregtech.api.util.GTUtility.ItemId;
import gregtech.crossmod.ae2.PatternTargetKey;
import reobf.proghatches.item.ItemProgrammingCircuit;
import reobf.proghatches.main.MyMod;

/**
 * AE2 pattern target key of a hatch that understands programming circuits. A pattern carrying a programming circuit
 * replaces the hatch's own circuits when it is pushed, so it is checked with the circuit it wraps and without the
 * hatch's circuits; any other pattern is checked against the hatch as it is.
 */
public final class ProgrammableTargetKey implements IPatternTargetKey {

    private final IPatternTargetKey withHatchCircuits;
    private final IPatternTargetKey withoutHatchCircuits;

    public ProgrammableTargetKey(IPatternTargetKey withHatchCircuits, IPatternTargetKey withoutHatchCircuits) {
        this.withHatchCircuits = withHatchCircuits;
        this.withoutHatchCircuits = withoutHatchCircuits;
    }

    /**
     * Wraps the key of a GT machine or bus with a programming cover, which also swaps its circuits for the ones a
     * pattern brings.
     */
    public static IPatternTargetKey forProgrammedMachine(IPatternTargetKey key) {
        if (!(key instanceof PatternTargetKey gtKey)) return key;
        List<List<ItemId>> sets = new ArrayList<>(gtKey.itemSets()
            .size());
        for (List<ItemId> set : gtKey.itemSets()) {
            List<ItemId> noCircuits = new ArrayList<>(set.size());
            for (ItemId id : set) {
                if (!GTUtility.isAnyIntegratedCircuit(id.getItemStack(1))) noCircuits.add(id);
            }
            sets.add(noCircuits);
        }
        return new ProgrammableTargetKey(
            gtKey,
            new PatternTargetKey(
                gtKey.recipeMaps(),
                gtKey.maxRecipeEUt(),
                sets,
                gtKey.specialItem(),
                gtKey.lockedRecipe(),
                gtKey.recipeFilter()));
    }

    @Override
    public PatternMatch match(ICraftingPatternDetails pattern) {
        IAEStack<?>[] inputs = pattern.getCondensedAEInputs();
        IAEStack<?>[] unwrapped = null;
        for (int i = 0; i < inputs.length; i++) {
            if (!(inputs[i] instanceof IAEItemStack item) || item.getItem() != MyMod.progcircuit) continue;
            ItemStack circuit = ItemProgrammingCircuit.getCircuit(item.getItemStack())
                .orElse(null);
            if (unwrapped == null) unwrapped = inputs.clone();
            // A programming circuit without a target only clears the hatch circuits; there is nothing to check.
            unwrapped[i] = circuit == null ? null : AEItemStack.create(GTUtility.copyAmount(1, circuit));
        }
        if (unwrapped == null) return withHatchCircuits.match(pattern);
        return withoutHatchCircuits.match(withInputs(pattern, compact(unwrapped)));
    }

    private static IAEStack<?>[] compact(IAEStack<?>[] stacks) {
        return java.util.Arrays.stream(stacks)
            .filter(Objects::nonNull)
            .toArray(IAEStack<?>[]::new);
    }

    private static ICraftingPatternDetails withInputs(ICraftingPatternDetails pattern, IAEStack<?>[] inputs) {
        return (ICraftingPatternDetails) Proxy.newProxyInstance(
            ICraftingPatternDetails.class.getClassLoader(),
            new Class<?>[] { ICraftingPatternDetails.class },
            (proxy, method, args) -> {
                if (method.getName()
                    .equals("getCondensedAEInputs") && method.getParameterCount() == 0) {
                    return inputs;
                }
                try {
                    return method.invoke(pattern, args);
                } catch (InvocationTargetException e) {
                    throw e.getCause();
                }
            });
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ProgrammableTargetKey other && withHatchCircuits.equals(other.withHatchCircuits)
            && withoutHatchCircuits.equals(other.withoutHatchCircuits);
    }

    @Override
    public int hashCode() {
        return 31 * withHatchCircuits.hashCode() + withoutHatchCircuits.hashCode();
    }
}
