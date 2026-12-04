package reobf.proghatches.main.mixin;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;

import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.StackInfo;
import gregtech.common.items.ItemFluidDisplay;
import reobf.proghatches.item.ItemProgrammingCircuit;

/**
 * The programming toolkit's rewrite of an NEI recipe's inputs for pattern encoding, for recipe-transfer handlers that
 * read the inputs straight from NEI (GT-Never-Reset's 2-in-1 terminal) rather than through NEE.
 */
public final class ProgCircuitNEIInputs {

    private ProgCircuitNEIInputs() {}

    /**
     * Wraps every non-consumed input (NEI shows it with stack size 0: circuits, lenses, molds) into a programming
     * circuit. The result lists the programming circuits first, then the other inputs in their order and as the same
     * objects. With no non-consumed input, an empty programming circuit leads the list if {@code addEmptyIfNone} is
     * set; otherwise the inputs come back unchanged. The given list and its stacks are never modified.
     */
    public static List<PositionedStack> wrapNonConsumed(List<PositionedStack> inputs, boolean addEmptyIfNone) {
        if (inputs == null) return null;
        List<PositionedStack> circuits = new ArrayList<>();
        List<PositionedStack> rest = new ArrayList<>();
        for (PositionedStack input : inputs) {
            if (isNonConsumedItem(input)) {
                circuits.add(
                    new PositionedStack(ItemProgrammingCircuit.wrap(input.item), input.relx, input.rely, false));
            } else {
                rest.add(input);
            }
        }
        if (circuits.isEmpty()) {
            if (!addEmptyIfNone) return inputs;
            circuits.add(new PositionedStack(ItemProgrammingCircuit.wrap(null), 0, 0, false));
        }
        circuits.addAll(rest);
        return circuits;
    }

    private static boolean isNonConsumedItem(PositionedStack input) {
        if (input == null) return false;
        ItemStack item = input.item;
        return item != null && item.getItem() != null
            && item.stackSize == 0
            && !(item.getItem() instanceof ItemFluidDisplay)
            && !StackInfo.isFluidDisplayItem(item);
    }
}
