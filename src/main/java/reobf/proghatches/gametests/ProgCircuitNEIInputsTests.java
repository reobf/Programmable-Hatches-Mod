package reobf.proghatches.gametests;

import java.util.Arrays;
import java.util.List;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import codechicken.nei.PositionedStack;
import gregtech.api.util.GTUtility;
import reobf.proghatches.item.ItemProgrammingCircuit;
import reobf.proghatches.main.MyMod;
import reobf.proghatches.main.mixin.ProgCircuitNEIInputs;

/**
 * The programming toolkit's rewrite of NEI recipe inputs, as GT-Never-Reset's 2-in-1 terminal receives it: each
 * non-consumed input (stack size 0) turns into a programming circuit that leads the list, and mode 2 adds an empty
 * programming circuit when the recipe has none.
 */
@GameTestHolder(value = MyMod.MODID, templatePrefix = "chance")
public class ProgCircuitNEIInputsTests {

    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void nonConsumedInputsBecomeProgrammingCircuits(GameTestHelper helper) {
        PositionedStack ingot = new PositionedStack(new ItemStack(Items.iron_ingot, 2), 5, 7, false);
        ItemStack circuit = GTUtility.getIntegratedCircuit(3);
        circuit.stackSize = 0;
        PositionedStack circuitInput = new PositionedStack(circuit, 23, 7, false);
        ItemStack water = GTUtility.getFluidDisplayStack(new FluidStack(FluidRegistry.WATER, 1000), true);
        water.stackSize = 0;
        PositionedStack waterInput = new PositionedStack(water, 41, 7, false);
        List<PositionedStack> inputs = Arrays.asList(ingot, circuitInput, waterInput);

        List<PositionedStack> out = ProgCircuitNEIInputs.wrapNonConsumed(inputs, false);
        helper.assertEquals(3, out.size(), "One input in, one out");
        ItemStack wrapped = out.get(0).item;
        helper.assertTrue(
            wrapped.getItem() == MyMod.progcircuit && wrapped.stackSize == 1,
            "The circuit leads the list as one programming circuit, saw " + wrapped);
        helper.assertTrue(
            ItemProgrammingCircuit.getCircuit(wrapped)
                .map(c -> c.isItemEqual(GTUtility.getIntegratedCircuit(3)))
                .orElse(false),
            "The programming circuit carries circuit 3");
        helper.assertTrue(out.get(1) == ingot, "The ingot follows, as the same object");
        helper.assertTrue(out.get(2) == waterInput, "A fluid display is never wrapped, even at size 0");
        helper.assertTrue(
            inputs.get(1) == circuitInput && circuitInput.item.stackSize == 0
                && circuitInput.item.getItem() != MyMod.progcircuit,
            "The given list and its stacks stay as they were");

        List<PositionedStack> plain = Arrays.asList(ingot);
        helper.assertTrue(
            ProgCircuitNEIInputs.wrapNonConsumed(plain, false) == plain,
            "Without a non-consumed input, mode 1 leaves the inputs alone");
        List<PositionedStack> withEmpty = ProgCircuitNEIInputs.wrapNonConsumed(plain, true);
        helper.assertEquals(2, withEmpty.size(), "Mode 2 adds one input");
        helper.assertTrue(
            withEmpty.get(0).item.getItem() == MyMod.progcircuit
                && !ItemProgrammingCircuit.getCircuit(withEmpty.get(0).item)
                    .isPresent(),
            "Mode 2 puts an empty programming circuit first");
        helper.assertTrue(withEmpty.get(1) == ingot, "The ingot follows the empty programming circuit");
        helper.assertTrue(
            ProgCircuitNEIInputs.wrapNonConsumed(inputs, true)
                .size() == 3,
            "Mode 2 adds nothing when the recipe has a non-consumed input");
        helper.assertTrue(ProgCircuitNEIInputs.wrapNonConsumed(null, true) == null, "No inputs stay no inputs");
        helper.succeed();
    }
}
