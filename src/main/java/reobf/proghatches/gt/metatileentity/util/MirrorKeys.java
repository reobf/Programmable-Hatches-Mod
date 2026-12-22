package reobf.proghatches.gt.metatileentity.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import appeng.api.crafting.IPatternTargetKey;
import appeng.api.crafting.PatternMatch;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import gregtech.crossmod.ae2.PatternTargetKey;
import reobf.proghatches.main.asm.MirrorClassTransformer;

/** Pattern target keys built on the patched copy of GT's key. */
public final class MirrorKeys {

    /** Stack size or amount of a machine supply that gives as much as needed, such as an ME pull mark. */
    public static final int UNLIMITED = Integer.MAX_VALUE;

    private MirrorKeys() {}

    /**
     * Whether the copy of GT's key was built and patched. Without it, callers should keep GT's key. Safe to call at any
     * time: too early, it answers false and loads neither class.
     */
    public static boolean available() {
        // Loaded before the capture transformer is in place, GT's class could never be captured.
        if (!MirrorClassTransformer.isCaptureRegistered()) return false;
        try {
            // The copy is made from what is captured when GT's class loads, so that class has to load first.
            PatternTargetKey.class.getName();
            return MirrorKeyMachineSupply.class.isAssignableFrom(MirrorPatternTargetKey.class);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * A key that checks like {@code key}, except that the machine supplies {@code items} and {@code fluids}, up to their
     * stack sizes and amounts ({@link #UNLIMITED} for any amount). Returns {@code key} itself when the machine supplies
     * nothing or the copy of GT's key is unavailable.
     */
    public static IPatternTargetKey withMachineSupply(PatternTargetKey key, List<ItemStack> items,
        List<FluidStack> fluids) {
        List<ItemStack> supplyItems = new ArrayList<>();
        for (ItemStack item : items) if (item != null && item.getItem() != null && item.stackSize > 0) supplyItems.add(item);
        List<FluidStack> supplyFluids = new ArrayList<>();
        for (FluidStack fluid : fluids) if (fluid != null && fluid.getFluid() != null && fluid.amount > 0) supplyFluids.add(fluid);
        if ((supplyItems.isEmpty() && supplyFluids.isEmpty()) || !available()) return key;
        MirrorPatternTargetKey mirror = new MirrorPatternTargetKey(
            key.recipeMaps(),
            key.maxRecipeEUt(),
            key.itemSets(),
            key.specialItem(),
            key.lockedRecipe(),
            key.recipeFilter());
        ((MirrorKeyMachineSupply) (Object) mirror)
            .ph$setMachineSupply(supplyItems.toArray(new ItemStack[0]), supplyFluids.toArray(new FluidStack[0]));
        return new MachineSupplyKey(mirror, supplyItems, supplyFluids);
    }

    /**
     * The mirror key with the machine supply counted in its identity: AE2 caches match results per distinct key, and the
     * copy of GT's key only compares GT's own fields.
     */
    private static final class MachineSupplyKey implements IPatternTargetKey {

        private final IPatternTargetKey mirror;
        private final List<String> supply;

        MachineSupplyKey(IPatternTargetKey mirror, List<ItemStack> items, List<FluidStack> fluids) {
            this.mirror = mirror;
            List<String> entries = new ArrayList<>(items.size() + fluids.size());
            for (ItemStack item : items) entries.add(
                "i:" + Item.itemRegistry.getNameForObject(item.getItem()) + ":" + item.getItemDamage() + ":" + item.getTagCompound() + "*" + item.stackSize);
            for (FluidStack fluid : fluids) entries.add(
                "f:" + fluid.getFluid()
                    .getName() + ":" + fluid.tag + "*" + fluid.amount);
            Collections.sort(entries);
            this.supply = entries;
        }

        @Override
        public PatternMatch match(ICraftingPatternDetails pattern) {
            return mirror.match(pattern);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof MachineSupplyKey other && mirror.equals(other.mirror) && supply.equals(other.supply);
        }

        @Override
        public int hashCode() {
            return 31 * mirror.hashCode() + supply.hashCode();
        }
    }
}
