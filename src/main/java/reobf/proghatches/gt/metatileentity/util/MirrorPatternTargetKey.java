package reobf.proghatches.gt.metatileentity.util;

import java.util.List;
import java.util.function.Predicate;

import appeng.api.crafting.IPatternTargetKey;
import appeng.api.crafting.PatternMatch;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTUtility.ItemId;

/**
 * Placeholder for a copy of GT's {@link gregtech.crossmod.ae2.PatternTargetKey} under this name. When this class loads,
 * {@code MirrorClassTransformer} replaces it with GT's class renamed, and PH's mixins then patch the copy; GT's own keys
 * stay as they are. Only the members PH calls are declared here, and they must match GT's class. Use
 * {@link MirrorKeys} rather than this class directly.
 */
public final class MirrorPatternTargetKey implements IPatternTargetKey {

    public MirrorPatternTargetKey(List<RecipeMap<?>> recipeMaps, long maxRecipeEUt, List<List<ItemId>> itemSets,
        ItemId specialItem, GTRecipe lockedRecipe, Predicate<GTRecipe> recipeFilter) {
        throw new IllegalStateException("GT's PatternTargetKey was not mirrored");
    }

    @Override
    public PatternMatch match(ICraftingPatternDetails pattern) {
        throw new IllegalStateException("GT's PatternTargetKey was not mirrored");
    }
}
