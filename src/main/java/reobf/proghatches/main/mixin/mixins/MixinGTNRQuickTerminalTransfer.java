package reobf.proghatches.main.mixin.mixins;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.IRecipeHandler;
import gregtech.nei.GTNEIDefaultHandler;
import reobf.proghatches.item.ItemProgrammingToolkit;
import reobf.proghatches.main.mixin.MixinCallback;
import reobf.proghatches.main.mixin.ProgCircuitNEIInputs;

/**
 * GT-Never-Reset's 2-in-1 terminal transfers NEI recipes with its own overlay handler, which never reaches NEE's
 * GregTech5RecipeProcessor (see MixinPatternEncodingCiruitSpecialTreatment2). Rewrite the inputs it reads from NEI the
 * same way, so the programming toolkit works there too. GT recipes only, as with NEE.
 */
@Pseudo
@Mixin(targets = "com.xyp.gtneverreset.compat.nei.QuickTerminalRecipeTransferHandler", remap = false)
public class MixinGTNRQuickTerminalTransfer {

    @ModifyExpressionValue(
        method = "overlayRecipe",
        at = @At(
            value = "INVOKE",
            target = "Lcodechicken/nei/recipe/IRecipeHandler;getIngredientStacks(I)Ljava/util/List;"),
        require = 0)
    private List<PositionedStack> proghatches$wrapNonConsumed(List<PositionedStack> inputs,
        @Local(argsOnly = true) IRecipeHandler recipe) {
        if (!(recipe instanceof GTNEIDefaultHandler) || !MixinCallback.encodingSpecialBehaviour
            || !ItemProgrammingToolkit.holding()) return inputs;
        return ProgCircuitNEIInputs.wrapNonConsumed(inputs, ItemProgrammingToolkit.addEmptyProgCiruit());
    }
}
