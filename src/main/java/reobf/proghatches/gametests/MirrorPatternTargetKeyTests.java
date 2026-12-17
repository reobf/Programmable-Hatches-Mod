package reobf.proghatches.gametests;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;
import com.gtnewhorizons.horizonqa.api.gt.Multiblock;

import appeng.api.crafting.IPatternTargetKey;
import appeng.api.crafting.PatternMatch;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.storage.data.IAEStack;
import appeng.util.item.AEFluidStack;
import appeng.util.item.AEItemStack;
import gregtech.api.enums.GTValues;
import gregtech.api.enums.TierEU;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.util.GTRecipe;
import gregtech.crossmod.ae2.PatternTargetKey;
import reobf.proghatches.gt.metatileentity.PatternDualInputHatch;
import reobf.proghatches.gt.metatileentity.util.MirrorKeyMachineSupply;
import reobf.proghatches.gt.metatileentity.util.MirrorKeys;
import reobf.proghatches.gt.metatileentity.util.MirrorPatternTargetKey;
import reobf.proghatches.main.MyMod;

/**
 * PH's copy of GT's pattern target key: built from GT's class when it loads, patched by a mixin, and leaving GT's own
 * keys alone. An electric blast furnace recipe with a gas stands in for a hatch that pulls the gas from ME.
 */
@GameTestHolder(value = MyMod.MODID, templatePrefix = "chance")
public class MirrorPatternTargetKeyTests {

    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void mirrorIsGTsKeyLoadedLikeAnyOtherClass(GameTestHelper helper) {
        helper.startSequence()
            .thenExecute("inspect the mirror class", () -> {
                Class<?> mirror = MirrorPatternTargetKey.class;
                helper.assertTrue(
                    mirror.getClassLoader() == PatternTargetKey.class.getClassLoader(),
                    "The mirror should come from GT's class loader, not " + mirror.getClassLoader());
                helper.assertTrue(
                    mirror.getSuperclass() == PatternTargetKey.class.getSuperclass(),
                    "The mirror should be GT's class, not the placeholder; its superclass is " + mirror.getSuperclass());
                helper.assertTrue(hasMethod(mirror, "consumesAllFluids"), "The mirror should carry GT's private checks");
                helper.assertTrue(MirrorKeys.available(), "PH's mixin should have patched the mirror");
                helper.assertTrue(
                    !MirrorKeyMachineSupply.class.isAssignableFrom(PatternTargetKey.class),
                    "GT's own key should stay unpatched");
            })
            .thenSucceed();
    }

    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void gasFromTheMachineCountsOnlyForTheMirror(GameTestHelper helper) {
        helper.startSequence()
            .thenExecute("match blast furnace patterns with and without the gas", () -> {
                Case c = findCase();
                helper.assertNotNull(c, "Need a blast furnace recipe with a gas that GT's key matches");

                IPatternTargetKey plain = mirrorOf(c.gt);
                helper.assertEquals(PatternMatch.MATCH, plain.match(c.withGas), "Like GT, the mirror should match the full pattern");
                helper.assertEquals(
                    PatternMatch.NO_MATCH,
                    plain.match(c.withoutGas),
                    "Like GT, the mirror should reject the pattern without the gas when the machine supplies none");

                IPatternTargetKey gas = MirrorKeys.withMachineFluids(c.gt, Arrays.asList(c.gases));
                helper.assertEquals(
                    PatternMatch.MATCH,
                    gas.match(c.withoutGas),
                    "With the gas from the machine, the pattern without it should match");
                helper.assertEquals(
                    PatternMatch.MATCH,
                    gas.match(c.twiceWithoutGas),
                    "Two runs without the gas should match too: the machine supplies twice the gas");
                helper.assertEquals(
                    PatternMatch.MATCH,
                    gas.match(c.withGas),
                    "A pattern that brings the gas itself should still match");

                IPatternTargetKey other = MirrorKeys.withMachineFluids(c.gt, Collections.singletonList(c.otherFluid));
                helper.assertEquals(
                    PatternMatch.NO_MATCH,
                    other.match(c.withoutGas),
                    "Another fluid from the machine should not stand in for the gas");

                helper.assertEquals(
                    PatternMatch.NO_MATCH,
                    c.gt.match(c.withoutGas),
                    "GT's own key should still reject the pattern without the gas");
            })
            .thenSucceed();
    }

    @GameTest(template = "sifter", timeoutTicks = 300)
    public static void hatchCountsTheFluidItPullsFromME(GameTestHelper helper) {
        ItemStack input = new ItemStack(Blocks.wool, 1, 9);
        ItemStack output = new ItemStack(Blocks.lapis_block, 1);
        FluidStack water = new FluidStack(FluidRegistry.WATER, 100);
        PatternDualInputHatch[] hatch = new PatternDualInputHatch[1];
        helper.startSequence()
            .thenExecute("build a sifter with a recipe that needs water", () -> {
                Multiblock sifter = ChancePatternTests.buildSifter(helper, true, false);
                helper.gtnh()
                    .withTestRecipe(
                        sifter,
                        GTValues.RA.stdBuilder()
                            .itemInputs(input.copy())
                            .fluidInputs(water.copy())
                            .itemOutputs(output.copy())
                            .duration(20)
                            .eut(TierEU.RECIPE_LV));
                hatch[0] = helper.assertInstanceOf(
                    PatternDualInputHatch.class,
                    helper.gtnh()
                        .metaTileEntity(ChancePatternTests.HATCH),
                    "The pattern hatch should be placed");
            })
            .thenWaitUntil(
                "wait for the sifter to form",
                200,
                () -> helper.assertTrue(!hatch[0].getTargetKeys()
                    .isEmpty(), "The hatch should report its sifter's key"))
            .thenExecute("match patterns with and without the water", () -> {
                List<ItemStack> items = Collections.singletonList(input);
                List<ItemStack> outputs = Collections.singletonList(output);
                ICraftingPatternDetails withWater = pattern(items, new FluidStack[] { water }, outputs, 1);
                ICraftingPatternDetails dry = pattern(items, new FluidStack[0], outputs, 1);

                IPatternTargetKey before = hatch[0].getPatternTargetKeys()
                    .get(0);
                helper.assertEquals(PatternMatch.MATCH, before.match(withWater), "A pattern with the water should match");
                helper.assertEquals(
                    PatternMatch.NO_MATCH,
                    before.match(dry),
                    "Without a water mark, a pattern without the water should not match");

                markedFluids(hatch[0]).add(new FluidStack(FluidRegistry.WATER, 1));
                IPatternTargetKey after = hatch[0].getPatternTargetKeys()
                    .get(0);
                helper.assertEquals(
                    PatternMatch.MATCH,
                    after.match(dry),
                    "With water marked for ME pull, a pattern without the water should match");
                helper.assertEquals(PatternMatch.MATCH, after.match(withWater), "A pattern with the water should still match");
                helper.assertTrue(!before.equals(after), "The water mark should give the hatch a different key");
            })
            .thenSucceed();
    }

    /** A copy of GT's key with no machine fluids. */
    private static IPatternTargetKey mirrorOf(PatternTargetKey key) {
        return new MirrorPatternTargetKey(
            key.recipeMaps(),
            key.maxRecipeEUt(),
            key.itemSets(),
            key.specialItem(),
            key.lockedRecipe(),
            key.recipeFilter());
    }

    @SuppressWarnings("unchecked")
    private static List<FluidStack> markedFluids(PatternDualInputHatch hatch) {
        try {
            Field field = hatch.shared.getClass()
                .getDeclaredField("markedFluid");
            field.setAccessible(true);
            return (List<FluidStack>) field.get(hatch.shared);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static boolean hasMethod(Class<?> type, String name) {
        for (Method method : type.getDeclaredMethods()) {
            if (method.getName()
                .equals(name)) return true;
        }
        return false;
    }

    private static final class Case {

        PatternTargetKey gt;
        FluidStack[] gases;
        FluidStack otherFluid;
        ICraftingPatternDetails withGas;
        ICraftingPatternDetails withoutGas;
        ICraftingPatternDetails twiceWithoutGas;
    }

    /** The first blast furnace recipe with a gas whose full pattern GT's key matches and whose gasless one it rejects. */
    private static Case findCase() {
        for (GTRecipe recipe : RecipeMaps.blastFurnaceRecipes.getAllRecipes()) {
            Case c = caseFor(recipe);
            if (c != null) return c;
        }
        return null;
    }

    private static Case caseFor(GTRecipe recipe) {
        if (recipe.mFluidInputs == null || recipe.mFluidInputs.length == 0 || recipe.mInputs == null) return null;
        for (FluidStack fluid : recipe.mFluidInputs) {
            if (fluid == null || fluid.amount <= 0) return null;
        }
        List<ItemStack> consumed = new ArrayList<>();
        List<ItemStack> machineItems = new ArrayList<>();
        for (ItemStack input : recipe.mInputs) {
            if (input == null) return null;
            if (input.stackSize > 0) consumed.add(input);
            else machineItems.add(input);
        }
        List<ItemStack> outputs = new ArrayList<>();
        for (int i = 0; i < recipe.mOutputs.length; i++) {
            if (recipe.mOutputs[i] != null && recipe.getOutputChance(i) >= 10000) outputs.add(recipe.mOutputs[i]);
        }
        if (consumed.isEmpty() || outputs.isEmpty()) return null;

        Case c = new Case();
        c.gt = PatternTargetKey.ofSets(
            Collections.<RecipeMap<?>>singletonList(RecipeMaps.blastFurnaceRecipes),
            Long.MAX_VALUE,
            Collections.singletonList(machineItems),
            null,
            null);
        c.gases = recipe.mFluidInputs;
        c.otherFluid = new FluidStack(usesFluid(recipe, FluidRegistry.WATER.getName()) ? FluidRegistry.LAVA : FluidRegistry.WATER, 1000);
        c.withGas = pattern(consumed, recipe.mFluidInputs, outputs, 1);
        c.withoutGas = pattern(consumed, new FluidStack[0], outputs, 1);
        c.twiceWithoutGas = pattern(consumed, new FluidStack[0], outputs, 2);
        if (c.gt.match(c.withGas) != PatternMatch.MATCH || c.gt.match(c.withoutGas) != PatternMatch.NO_MATCH) return null;
        return c;
    }

    private static boolean usesFluid(GTRecipe recipe, String name) {
        for (FluidStack fluid : recipe.mFluidInputs) {
            if (fluid.getFluid()
                .getName()
                .equals(name)) return true;
        }
        return false;
    }

    /** A processing pattern for {@code runs} runs; GT's key only reads its inputs and outputs. */
    private static ICraftingPatternDetails pattern(List<ItemStack> items, FluidStack[] fluids, List<ItemStack> outputs,
        int runs) {
        List<IAEStack<?>> in = new ArrayList<>();
        for (ItemStack item : items) in.add(
            AEItemStack.create(item)
                .setStackSize((long) item.stackSize * runs));
        for (FluidStack fluid : fluids) in.add(
            AEFluidStack.create(fluid)
                .setStackSize((long) fluid.amount * runs));
        List<IAEStack<?>> out = new ArrayList<>();
        for (ItemStack output : outputs) out.add(
            AEItemStack.create(output)
                .setStackSize((long) output.stackSize * runs));
        IAEStack<?>[] inputs = in.toArray(new IAEStack<?>[0]);
        IAEStack<?>[] results = out.toArray(new IAEStack<?>[0]);
        return (ICraftingPatternDetails) Proxy.newProxyInstance(
            ICraftingPatternDetails.class.getClassLoader(),
            new Class<?>[] { ICraftingPatternDetails.class },
            (proxy, method, args) -> {
                String name = method.getName();
                if (name.equals("isCraftable")) return false;
                if (name.equals("getCondensedAEInputs")) return inputs;
                if (name.equals("getCondensedAEOutputs")) return results;
                if (name.equals("hashCode")) return System.identityHashCode(proxy);
                if (name.equals("equals")) return proxy == args[0];
                if (name.equals("toString")) return "test pattern";
                throw new UnsupportedOperationException(name);
            });
    }
}
