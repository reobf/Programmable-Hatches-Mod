package reobf.proghatches.gametests;

import static appeng.util.item.AEFluidStackType.FLUID_STACK_TYPE;
import static appeng.util.item.AEItemStackType.ITEM_STACK_TYPE;

import java.lang.reflect.Field;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.glodblock.github.loader.ItemAndBlockHolder;
import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.storage.IMEInventoryHandler;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.util.item.AEFluidStack;
import appeng.util.item.AEItemStack;
import gregtech.common.tileentities.machines.IDualInputInventory;
import reobf.proghatches.gt.metatileentity.StockingDualInputHatchME;
import reobf.proghatches.main.Config;
import reobf.proghatches.main.MyMod;
import reobf.proghatches.main.registration.Registration;

/** Marks of the stocking dual input hatch. Each mark offers the whole network stock of its kind to the machine. */
@GameTestHolder(value = MyMod.MODID, templatePrefix = "chance")
public class StockingMarkTests {

    private static final int ITEMS = 100;
    private static final int FLUID = 5000;

    @GameTest(template = "sifter", timeoutTicks = 200)
    public static void repeatedMarksOfferTheStockOnce(GameTestHelper helper) {
        ItemStack item = new ItemStack(Blocks.carpet, 1, 5);
        FluidStack fluid = new FluidStack(FluidRegistry.LAVA, 1);
        StockingDualInputHatchME[] hatch = new StockingDualInputHatchME[1];
        helper.startSequence()
            .thenExecute("build a sifter with a stocking hatch", () -> {
                ChancePatternTests
                    .buildSifter(helper, true, Config.metaTileEntityOffset + Registration.StockingDualInputOffset);
                hatch[0] = helper.assertInstanceOf(
                    StockingDualInputHatchME.class,
                    helper.gtnh()
                        .metaTileEntity(ChancePatternTests.HATCH),
                    "The stocking hatch should be placed");
                helper.setSlot("drive", 0, itemCell(helper, item));
                helper.setSlot("drive", 1, fluidCell(helper, fluid));
            })
            .thenWaitUntil(
                "wait for the ME network",
                100,
                () -> helper.assertTrue(
                    hatch[0].getProxy()
                        .isActive(),
                    "The stocking hatch should be on the network"))
            .thenExecute("offer the stock with repeated marks", () -> {
                ItemStack[] items = marks(hatch[0], "i_mark");
                FluidStack[] fluids = marks(hatch[0], "f_mark");
                items[0] = item.copy();
                items[3] = item.copy();
                fluids[0] = fluid.copy();
                fluids[3] = fluid.copy();

                hatch[0].startRecipeProcessing();
                try {
                    IDualInputInventory inputs = hatch[0].inventories()
                        .next();
                    long itemSum = 0, fluidSum = 0;
                    for (ItemStack s : inputs.getItemInputs()) if (s != null && s.isItemEqual(item)) itemSum += s.stackSize;
                    for (FluidStack s : inputs.getFluidInputs()) if (s != null && s.isFluidEqual(fluid)) fluidSum += s.amount;
                    helper.assertEquals((long) ITEMS, itemSum, "Two marks of one item should offer its stock once");
                    helper.assertEquals((long) FLUID, fluidSum, "Two marks of one fluid should offer its stock once");
                } finally {
                    hatch[0].endRecipeProcessing(null);
                }
                helper.assertTrue(items[3] != null && fluids[3] != null, "The repeated marks should stay as set");
            })
            .thenSucceed();
    }

    @SuppressWarnings("unchecked")
    private static <T> T[] marks(StockingDualInputHatchME hatch, String name) {
        try {
            Field field = StockingDualInputHatchME.class.getDeclaredField(name);
            field.setAccessible(true);
            return (T[]) field.get(hatch);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static ItemStack itemCell(GameTestHelper helper, ItemStack item) {
        ItemStack cell = AEApi.instance()
            .definitions()
            .items()
            .cell64k()
            .maybeStack(1)
            .get();
        IMEInventoryHandler<IAEItemStack> inv = AEApi.instance()
            .registries()
            .cell()
            .getHandler(cell)
            .getCellInventory(cell, null, ITEM_STACK_TYPE);
        helper.assertNull(
            inv.injectItems(
                AEItemStack.create(item)
                    .setStackSize(ITEMS),
                Actionable.MODULATE,
                new BaseActionSource()),
            "The cell should take the items");
        return cell;
    }

    private static ItemStack fluidCell(GameTestHelper helper, FluidStack fluid) {
        ItemStack cell = new ItemStack(ItemAndBlockHolder.CELL16384K);
        IMEInventoryHandler<IAEFluidStack> inv = AEApi.instance()
            .registries()
            .cell()
            .getHandler(cell)
            .getCellInventory(cell, null, FLUID_STACK_TYPE);
        helper.assertNull(
            inv.injectItems(
                AEFluidStack.create(fluid)
                    .setStackSize(FLUID),
                Actionable.MODULATE,
                new BaseActionSource()),
            "The cell should take the fluid");
        return cell;
    }
}
