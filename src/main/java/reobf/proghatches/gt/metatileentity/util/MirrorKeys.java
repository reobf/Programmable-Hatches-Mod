package reobf.proghatches.gt.metatileentity.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraftforge.fluids.FluidStack;

import appeng.api.crafting.IPatternTargetKey;
import appeng.api.crafting.PatternMatch;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import gregtech.crossmod.ae2.PatternTargetKey;

/** Pattern target keys built on the patched copy of GT's key. */
public final class MirrorKeys {

    private MirrorKeys() {}

    /** Whether the copy of GT's key was built and patched. Without it, callers should keep GT's key. */
    public static boolean available() {
        try {
            return MirrorKeyMachineSupply.class.isAssignableFrom(MirrorPatternTargetKey.class);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * A key that checks like {@code key}, except that the machine supplies {@code machineFluids} in any amount. Returns
     * {@code key} itself when there are no such fluids or the copy of GT's key is unavailable.
     */
    public static IPatternTargetKey withMachineFluids(PatternTargetKey key, List<FluidStack> machineFluids) {
        List<FluidStack> fluids = new ArrayList<>();
        for (FluidStack fluid : machineFluids) if (fluid != null && fluid.getFluid() != null) fluids.add(fluid);
        if (fluids.isEmpty() || !available()) return key;
        MirrorPatternTargetKey mirror = new MirrorPatternTargetKey(
            key.recipeMaps(),
            key.maxRecipeEUt(),
            key.itemSets(),
            key.specialItem(),
            key.lockedRecipe(),
            key.recipeFilter());
        ((MirrorKeyMachineSupply) (Object) mirror).ph$setMachineFluids(fluids.toArray(new FluidStack[0]));
        return new MachineFluidsKey(mirror, fluids);
    }

    /**
     * The mirror key with the machine's fluids counted in its identity: AE2 caches match results per distinct key, and
     * the copy of GT's key only compares GT's own fields.
     */
    private static final class MachineFluidsKey implements IPatternTargetKey {

        private final IPatternTargetKey mirror;
        /** The machine fluids by kind; amounts do not matter, the machine supplies any amount. */
        private final List<String> fluidKinds;

        MachineFluidsKey(IPatternTargetKey mirror, List<FluidStack> fluids) {
            this.mirror = mirror;
            List<String> kinds = new ArrayList<>(fluids.size());
            for (FluidStack fluid : fluids) {
                String kind = fluid.getFluid()
                    .getName() + (fluid.tag == null ? "" : fluid.tag.toString());
                if (!kinds.contains(kind)) kinds.add(kind);
            }
            Collections.sort(kinds);
            this.fluidKinds = kinds;
        }

        @Override
        public PatternMatch match(ICraftingPatternDetails pattern) {
            return mirror.match(pattern);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof MachineFluidsKey other && mirror.equals(other.mirror)
                && fluidKinds.equals(other.fluidKinds);
        }

        @Override
        public int hashCode() {
            return 31 * mirror.hashCode() + fluidKinds.hashCode();
        }
    }
}
