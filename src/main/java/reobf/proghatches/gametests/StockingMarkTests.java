package reobf.proghatches.gametests;

import static appeng.util.item.AEFluidStackType.FLUID_STACK_TYPE;
import static appeng.util.item.AEItemStackType.ITEM_STACK_TYPE;

import java.lang.reflect.Field;
import java.util.Arrays;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.value.sync.FluidSlotSyncHandler;
import com.cleanroommc.modularui.value.sync.PhantomItemSlotSH;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import com.cleanroommc.modularui.value.sync.ValueSyncHandler;
import com.cleanroommc.modularui.widgets.slot.FluidSlot;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;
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
import cpw.mods.fml.relauncher.Side;
import gregtech.common.gui.modularui.util.StockingSlot;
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
                helper.setSlot("drive", 0, itemCell(helper, item, ITEMS));
                helper.setSlot("drive", 1, fluidCell(helper, fluid, FLUID));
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

    @GameTest(template = "sifter", timeoutTicks = 300)
    public static void autoPullTakesWhatReachesTheMinimum(GameTestHelper helper) {
        ItemStack few = new ItemStack(Blocks.carpet, 1, 1), enough = new ItemStack(Blocks.carpet, 1, 2);
        FluidStack little = new FluidStack(FluidRegistry.WATER, 1), plenty = new FluidStack(FluidRegistry.LAVA, 1);
        StockingDualInputHatchME[] hatch = new StockingDualInputHatchME[1];
        ServerGui[] gui = new ServerGui[1];
        helper.startSequence()
            .thenExecute("place the auto-pull hatch", () -> {
                hatch[0] = hatch(helper, 1);
                helper.setSlot("drive", 0, itemCell(helper, few, 49));
                helper.setSlot("drive", 1, itemCell(helper, enough, 50));
                helper.setSlot("drive", 2, fluidCell(helper, little, 999));
                helper.setSlot("drive", 3, fluidCell(helper, plenty, 3_000_000_000L));
            })
            .thenWaitUntil("wait for the ME network", 100, () -> assertActive(helper, hatch[0]))
            .thenExecute("set only the amount of items", () -> {
                gui[0] = new ServerGui(helper, hatch[0]);
                type(gui[0], 2, 50);
                setAutoPull(gui[0], true);
            })
            .thenIdle(5)
            .thenExecute("the amount of items leaves the fluids alone", () -> {
                assertMarks(helper, hatch[0], new ItemStack[] { enough }, new FluidStack[] { little, plenty });
                type(gui[0], 3, 1000);
            })
            .thenIdle(5)
            .thenExecute("the amount of fluid is its own", () -> {
                assertMarks(helper, hatch[0], new ItemStack[] { enough }, new FluidStack[] { plenty });
                gui[0].tick(10);
                gui[0].value("fluids", 0)
                    .updateCacheFromSource(false);
                helper.assertEquals(
                    3_000_000_000L,
                    gui[0].value("fluids", 0)
                        .getValue(),
                    "The open GUI should show the stock, even above the int range");
            })
            .thenSucceed();
    }

    @GameTest(template = "sifter", timeoutTicks = 200)
    public static void marksFollowTheGui(GameTestHelper helper) {
        ItemStack item = new ItemStack(Blocks.carpet, 1, 3);
        FluidStack fluid = new FluidStack(FluidRegistry.LAVA, 1);
        StockingDualInputHatchME[] hatch = new StockingDualInputHatchME[1];
        helper.startSequence()
            .thenExecute("place the auto-pull hatch", () -> hatch[0] = hatch(helper, 1))
            .thenWaitUntil("wait for the ME network", 100, () -> assertActive(helper, hatch[0]))
            .thenExecute("mark by hand and under auto-pull", () -> {
                ServerGui gui = new ServerGui(helper, hatch[0]);
                gui.player.inventory.setItemStack(item.copy());
                clickItem(gui, 0);
                clickItem(gui, 1);
                gui.player.inventory.setItemStack(new ItemStack(Items.lava_bucket));
                clickFluid(gui, 0);
                clickFluid(gui, 1);
                assertMarks(helper, hatch[0], new ItemStack[] { item }, new FluidStack[] { fluid });

                setAutoPull(gui, true);
                assertMarks(helper, hatch[0], new ItemStack[0], new FluidStack[0]);
                clickFluid(gui, 0);
                gui.player.inventory.setItemStack(item.copy());
                clickItem(gui, 0);
                assertMarks(helper, hatch[0], new ItemStack[0], new FluidStack[0]);
            })
            .thenExecute("the plain hatch has no auto-pull", () -> {
                hatch[0] = hatch(helper, 0);
                ServerGui gui = new ServerGui(helper, hatch[0]);
                helper.assertEquals(
                    2,
                    gui.all(TextFieldWidget.class)
                        .size(),
                    "The plain hatch should have no minimum amounts");
                setAutoPull(gui, true);
                helper.assertFalse(
                    hatch[0].getCopiedData(gui.player)
                        .getBoolean("autoPull"),
                    "The plain hatch should refuse auto-pull");
            })
            .thenSucceed();
    }

    private static StockingDualInputHatchME hatch(GameTestHelper helper, int variant) {
        return (StockingDualInputHatchME) ChancePatternTests
            .place(
                helper,
                ChancePatternTests.HATCH,
                Config.metaTileEntityOffset + Registration.StockingDualInputOffset + variant,
                ForgeDirection.WEST)
            .getMetaTileEntity();
    }

    private static void assertActive(GameTestHelper helper, StockingDualInputHatchME hatch) {
        helper.assertTrue(
            hatch.getProxy()
                .isActive(),
            "The stocking hatch should be on the network");
    }

    /** Types into a field of the settings page: refresh time, maximum, least items, least fluid. */
    private static void type(ServerGui gui, int field, int number) {
        gui.send(
            (SyncHandler<?>) gui.all(TextFieldWidget.class)
                .get(field)
                .getStringValue(),
            ValueSyncHandler.SYNC_VALUE,
            packet -> packet.writeVarIntToBuffer(number));
    }

    private static void setAutoPull(ServerGui gui, boolean on) {
        gui.send(gui.value("auto_pull", 0), ValueSyncHandler.SYNC_VALUE, packet -> packet.writeBoolean(on));
    }

    private static void clickItem(ServerGui gui, int mark) {
        gui.send(
            gui.all(StockingSlot.class)
                .get(mark)
                .getSyncHandler(),
            PhantomItemSlotSH.SYNC_CLICK,
            new MouseData(Side.SERVER, 0, false, false, false)::writeToPacket);
    }

    /** Every mark is followed by the slot with its stock. */
    private static void clickFluid(ServerGui gui, int mark) {
        gui.send(
            gui.all(FluidSlot.class)
                .get(2 * mark)
                .getSyncHandler(),
            FluidSlotSyncHandler.SYNC_CLICK,
            new MouseData(Side.SERVER, 0, false, false, false)::writeToPacket);
    }

    private static void assertMarks(GameTestHelper helper, StockingDualInputHatchME hatch, ItemStack[] items,
        FluidStack[] fluids) {
        ItemStack[] itemMarks = marks(hatch, "i_mark");
        FluidStack[] fluidMarks = marks(hatch, "f_mark");
        int count = 0;
        for (ItemStack mark : itemMarks) if (mark != null) count++;
        helper.assertEquals(items.length, count, "Marked items");
        count = 0;
        for (FluidStack mark : fluidMarks) if (mark != null) count++;
        helper.assertEquals(fluids.length, count, "Marked fluids");
        for (ItemStack item : items) helper.assertTrue(
            Arrays.stream(itemMarks)
                .anyMatch(mark -> mark != null && mark.stackSize == 1 && mark.isItemEqual(item)),
            item.getDisplayName() + " should be marked");
        for (FluidStack fluid : fluids) helper.assertTrue(
            Arrays.stream(fluidMarks)
                .anyMatch(mark -> mark != null && mark.amount == 1 && mark.isFluidEqual(fluid)),
            fluid.getUnlocalizedName() + " should be marked");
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

    private static ItemStack itemCell(GameTestHelper helper, ItemStack item, int amount) {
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
                    .setStackSize(amount),
                Actionable.MODULATE,
                new BaseActionSource()),
            "The cell should take the items");
        return cell;
    }

    private static ItemStack fluidCell(GameTestHelper helper, FluidStack fluid, long amount) {
        ItemStack cell = new ItemStack(ItemAndBlockHolder.CELL16384K);
        IMEInventoryHandler<IAEFluidStack> inv = AEApi.instance()
            .registries()
            .cell()
            .getHandler(cell)
            .getCellInventory(cell, null, FLUID_STACK_TYPE);
        helper.assertNull(
            inv.injectItems(
                AEFluidStack.create(fluid)
                    .setStackSize(amount),
                Actionable.MODULATE,
                new BaseActionSource()),
            "The cell should take the fluid");
        return cell;
    }
}
