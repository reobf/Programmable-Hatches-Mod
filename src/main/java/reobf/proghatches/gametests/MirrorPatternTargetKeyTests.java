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
import gregtech.api.util.GTUtility;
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
                // First, as in the game: it makes GT's class load before the mirror.
                helper.assertTrue(MirrorKeys.available(), "PH's mixin should have patched the mirror");
                Class<?> mirror = MirrorPatternTargetKey.class;
                helper.assertTrue(
                    mirror.getClassLoader() == PatternTargetKey.class.getClassLoader(),
                    "The mirror should come from GT's class loader, not " + mirror.getClassLoader());
                helper.assertTrue(
                    mirror.getSuperclass() == PatternTargetKey.class.getSuperclass(),
                    "The mirror should be GT's class, not the placeholder; its superclass is " + mirror.getSuperclass());
                helper.assertTrue(hasMethod(mirror, "consumesAllFluids"), "The mirror should carry GT's private checks");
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

                IPatternTargetKey gas = MirrorKeys.withMachineSupply(c.gt, Collections.emptyList(), unlimited(c.gases));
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

                IPatternTargetKey other = MirrorKeys
                    .withMachineSupply(c.gt, Collections.emptyList(), unlimited(new FluidStack[] { c.otherFluid }));
                helper.assertEquals(
                    PatternMatch.NO_MATCH,
                    other.match(c.withoutGas),
                    "Another fluid from the machine should not stand in for the gas");

                IPatternTargetKey once = MirrorKeys.withMachineSupply(c.gt, Collections.emptyList(), Arrays.asList(c.gases));
                helper.assertEquals(
                    PatternMatch.MATCH,
                    once.match(c.withoutGas),
                    "A machine holding the gas for one run should match one run");
                helper.assertEquals(
                    PatternMatch.NO_MATCH,
                    once.match(c.twiceWithoutGas),
                    "A machine holding the gas for one run should not match two runs");

                helper.assertEquals(
                    PatternMatch.NO_MATCH,
                    c.gt.match(c.withoutGas),
                    "GT's own key should still reject the pattern without the gas");
            })
            .thenSucceed();
    }

    @GameTest(template = "sifter", timeoutTicks = 300)
    public static void hatchSuppliesWhatItPullsFromMEOrHolds(GameTestHelper helper) {
        // Tests run side by side and share the sifter's recipe map; others sift wool, clay and glass.
        ItemStack input = new ItemStack(Blocks.carpet, 1, 9);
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
            .thenExecute("match patterns against ME marks and manual slots", () -> {
                PatternDualInputHatch h = hatch[0];
                List<ItemStack> carpet = Collections.singletonList(input);
                List<ItemStack> outputs = Collections.singletonList(output);
                FluidStack[] waterOnce = { water };
                ICraftingPatternDetails full = pattern(carpet, waterOnce, outputs, 1);
                ICraftingPatternDetails dry = pattern(carpet, new FluidStack[0], outputs, 1);
                ICraftingPatternDetails dryTwice = pattern(carpet, new FluidStack[0], outputs, 2);
                ICraftingPatternDetails carpetless = pattern(Collections.emptyList(), waterOnce, outputs, 1);
                ICraftingPatternDetails carpetlessTwice = pattern(Collections.emptyList(), waterOnce, outputs, 2);

                IPatternTargetKey before = key(h);
                helper.assertEquals(PatternMatch.MATCH, before.match(full), "The full pattern should match");
                helper.assertEquals(PatternMatch.NO_MATCH, before.match(dry), "Without any water, the dry pattern should not match");
                helper.assertEquals(PatternMatch.NO_MATCH, before.match(carpetless), "Without any carpet, the carpetless pattern should not match");

                List<FluidStack> markedFluids = sharedList(h, "markedFluid");
                markedFluids.add(new FluidStack(FluidRegistry.WATER, 1));
                IPatternTargetKey marked = key(h);
                helper.assertEquals(PatternMatch.MATCH, marked.match(dry), "Water marked for ME pull should supply one run");
                helper.assertEquals(PatternMatch.MATCH, marked.match(dryTwice), "Water marked for ME pull should supply any number of runs");
                helper.assertEquals(PatternMatch.MATCH, marked.match(full), "The full pattern should still match");
                helper.assertTrue(!before.equals(marked), "The water mark should give the hatch a different key");
                markedFluids.clear();

                List<FluidStack> manualFluids = sharedList(h, "manualFluids");
                manualFluids.add(water.copy());
                IPatternTargetKey manualWater = key(h);
                helper.assertEquals(PatternMatch.MATCH, manualWater.match(dry), "100 L of water in a manual slot should supply one run");
                helper.assertEquals(PatternMatch.NO_MATCH, manualWater.match(dryTwice), "100 L of water in a manual slot should not supply two runs");
                manualFluids.clear();

                List<ItemStack> markedItems = sharedList(h, "markedItems");
                markedItems.add(GTUtility.copyAmountUnsafe(0, input));
                IPatternTargetKey markedCarpet = key(h);
                helper.assertEquals(PatternMatch.MATCH, markedCarpet.match(carpetless), "Carpet marked for ME pull should supply one run");
                helper.assertEquals(PatternMatch.MATCH, markedCarpet.match(carpetlessTwice), "Carpet marked for ME pull should supply any number of runs");
                markedItems.clear();

                List<ItemStack> manualItems = sharedList(h, "manualItems");
                manualItems.add(input.copy());
                IPatternTargetKey manualCarpet = key(h);
                helper.assertEquals(PatternMatch.MATCH, manualCarpet.match(carpetless), "One carpet in a manual slot should supply one run");
                helper.assertEquals(PatternMatch.NO_MATCH, manualCarpet.match(carpetlessTwice), "One carpet in a manual slot should not supply two runs");
                manualItems.clear();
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

    private static IPatternTargetKey key(PatternDualInputHatch hatch) {
        return hatch.getPatternTargetKeys()
            .get(0);
    }

    private static List<FluidStack> unlimited(FluidStack[] fluids) {
        List<FluidStack> list = new ArrayList<>();
        for (FluidStack fluid : fluids) list.add(new FluidStack(fluid, MirrorKeys.UNLIMITED));
        return list;
    }

    /** One of the hatch's shared lists: ME pull marks or manual slots. */
    @SuppressWarnings("unchecked")
    private static <T> List<T> sharedList(PatternDualInputHatch hatch, String name) {
        for (Class<?> c = hatch.shared.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                return (List<T>) field.get(hatch.shared);
            } catch (NoSuchFieldException e) {
                // look further up
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        for (Class<?> c = hatch.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                return (List<T>) field.get(hatch);
            } catch (NoSuchFieldException e) {
                // look further up
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        throw new AssertionError("No list " + name + " on " + hatch.getClass());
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
