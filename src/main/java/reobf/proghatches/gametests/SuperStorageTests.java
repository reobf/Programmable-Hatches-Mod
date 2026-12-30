package reobf.proghatches.gametests;

import static com.gtnewhorizons.horizonqa.api.TestPos.at;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.value.sync.FluidSlotSyncHandler;
import com.cleanroommc.modularui.value.sync.PhantomItemSlotSH;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import com.cleanroommc.modularui.value.sync.ValueSyncHandler;
import com.cleanroommc.modularui.widgets.slot.FluidSlot;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.glodblock.github.loader.ItemAndBlockHolder;
import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.TestPos;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;
import com.gtnewhorizons.horizonqa.internal.GameTestSequence;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.me.GridAccessException;
import appeng.me.helpers.AENetworkProxy;
import appeng.me.helpers.IGridProxyable;
import appeng.util.item.AEFluidStack;
import appeng.util.item.AEItemStack;
import cpw.mods.fml.relauncher.Side;
import gtPlusPlus.xmod.gregtech.api.metatileentity.implementations.nbthandlers.MTEHatchNbtConsumable;
import reobf.proghatches.gt.metatileentity.SuperChestME;
import reobf.proghatches.gt.metatileentity.SuperTankME;
import reobf.proghatches.main.Config;
import reobf.proghatches.main.MyMod;
import reobf.proghatches.main.registration.Registration;

/** The ME super chest and the ME super tank, used through their GUIs. */
@GameTestHolder(value = MyMod.MODID, templatePrefix = "chance")
public class SuperStorageTests {

    /** On top of the controller, the chest is beside it. */
    private static final TestPos TANK = at(0, 2, 2);
    /** Vanilla's kinds of slot clicks. */
    private static final int PICKUP = 0, QUICK_MOVE = 1, HOTBAR_KEY = 2;

    @GameTest(template = "sifter", timeoutTicks = 200)
    public static void networkFollowsTheSettings(GameTestHelper helper) {
        Setup s = new Setup(helper, 1);
        s.start()
            .thenExecute("change those of the chest", () -> changeSettings(s, s.items))
            // on its own: when either of them asks for it, AE sorts all storages of the network again
            .thenExecute("change those of the tank", () -> changeSettings(s, s.fluids))
            .thenExecute("the least limits", () -> {
                s.number(s.items, "capacity", 10);
                s.number(s.fluids, "capacity", 10);
                helper.assertEquals(
                    0,
                    s.chest.getCopiedData(s.items.player)
                        .getInteger("capOverride"),
                    "Less than a stack is no limit for the chest");
                helper.assertEquals(10, s.tank.getCapacity(), "The tank should take any limit");
            })
            .thenSucceed();
    }

    private static void changeSettings(Setup s, ServerGui gui) {
        // AE sorts the storages when it first needs them
        s.store(1);
        s.number(gui, "priority", 5);
        s.assertTakes(gui, 10, "a higher priority than the cells");
        s.number(gui, "priority", -5);
        s.assertTakes(gui, 0, "a lower priority than the cells");
        s.toggle(gui, "sticky", true);
        s.assertTakes(gui, 10, "a lower priority, but sticky");
        s.toggle(gui, "sticky", false);
        s.assertTakes(gui, 0, "a lower priority, no longer sticky");
        s.number(gui, "priority", 5);
        s.number(gui, "capacity", 100);
        s.store(1000);
        s.helper.assertEquals(100, s.stored(gui), "Stored with a limit of 100");
    }

    @GameTest(template = "sifter", timeoutTicks = 200)
    public static void filterAndUnlockExcludeEachOther(GameTestHelper helper) {
        Setup s = new Setup(helper, 1);
        s.start()
            .thenExecute("a filter keeps the rest out", () -> {
                s.numbers("priority", 5);
                s.toggles("auto_unlock", true);
                s.filter(new ItemStack(Blocks.dirt), new ItemStack(Items.water_bucket));
                helper.assertEquals(false, s.items.value("auto_unlock", 0).getValue(), "The filter should end the chest's unlocking");
                helper.assertEquals(false, s.fluids.value("auto_unlock", 0).getValue(), "The filter should end the tank's unlocking");
                s.store(10);
                s.assertStored(0, "with another filter");
            })
            .thenExecute("unlocking removes the filter", () -> {
                s.toggles("auto_unlock", true);
                s.store(10);
                s.assertStored(10, "once unlocked");
            })
            .thenExecute("a click removes it too", () -> {
                s.empty();
                s.filter(new ItemStack(Blocks.dirt), new ItemStack(Items.water_bucket));
                s.filter(null, null);
                s.store(10);
                s.assertStored(10, "with the filter clicked away");
            })
            .thenSucceed();
    }

    /** Whatever the settings are, nothing is lost: what the others have no room for stays. */
    @GameTest(template = "sifter", timeoutTicks = 200)
    public static void refundFillsTheOtherStorages(GameTestHelper helper) {
        int all = 1_000_000;
        Setup s = new Setup(helper, 1);
        GameTestSequence sequence = s.start();
        for (int settings = 0; settings < 8; settings++) {
            boolean priority = (settings & 1) != 0, sticky = (settings & 2) != 0, filter = (settings & 4) != 0;
            String with = "priority " + priority + ", sticky " + sticky + ", filter " + filter;
            sequence = sequence.thenExecute("set " + with, () -> {
                s.numbers("priority", priority ? 5 : 0);
                s.toggles("sticky", sticky);
                if (s.items.slot(3).getHasStack() != filter) s.filter(filter ? new ItemStack(Blocks.stone) : null, filter ? new ItemStack(Items.lava_bucket) : null);
                s.fillWith(all);
            })
                .thenIdle(3)
                .thenExecute("press the button with " + with, () -> {
                    for (ServerGui gui : new ServerGui[] { s.items, s.fluids })
                        gui.send(gui.handler("refund"), 1, leftClick()::writeToPacket);
                    s.assertNetworkItems(all);
                    s.assertNetworkFluid(all);
                    helper.assertTrue(s.stored(s.items) < all && s.stored(s.fluids) < all, "The cells should take some with " + with);
                });
        }
        sequence.thenSucceed();
    }

    /** Items that only differ in their NBT are different items, on the way in and on the way out. */
    @GameTest(template = "sifter", timeoutTicks = 200)
    public static void itemsOfDifferentNbtStayApart(GameTestHelper helper) {
        Setup s = new Setup(helper, 1);
        ItemStack a = new ItemStack(Items.diamond_sword).setStackDisplayName("A");
        ItemStack b = new ItemStack(Items.diamond_sword).setStackDisplayName("B");
        s.start()
            .thenExecute("store and take the other one", () -> {
                s.number(s.items, "priority", 5);
                s.chest.setInventorySlotContents(0, a.copy());
                IMEMonitor<IAEItemStack> network = s.storage()
                    .getItemInventory();
                helper.assertNull(
                    network.injectItems(AEItemStack.create(b), Actionable.MODULATE, new BaseActionSource()),
                    "The network should take B");
                helper.assertItemEqual(a, s.chest.getStackInSlot(0), "The chest should keep A and leave B to the cells");
                IAEItemStack taken = network.extractItems(AEItemStack.create(b), Actionable.MODULATE, new BaseActionSource());
                helper.assertItemEqual(b, taken == null ? null : taken.getItemStack(), "B should come back as B");
                helper.assertNull(
                    network.extractItems(AEItemStack.create(b), Actionable.MODULATE, new BaseActionSource()),
                    "A should not be given as a second B");
            })
            .thenExecute("the input slots", () -> {
                for (ItemStack stack : new ItemStack[] { a, b }) {
                    helper.assertEquals(stack == a, s.chest.isItemValidForSlot(1, stack), stack.getDisplayName() + " by hand");
                    helper.assertEquals(
                        stack == a,
                        s.chest.allowPutStack(s.chest.getBaseMetaTileEntity(), 1, ForgeDirection.UP, stack),
                        stack.getDisplayName() + " by pipe");
                }
            })
            .thenSucceed();
    }

    /** The slot the network sees in these two holds one item, whose wear is in its NBT. */
    @GameTest(template = "sifter", timeoutTicks = 400)
    public static void wornItemsAreNotGivenAsNew(GameTestHelper helper) {
        GameTestSequence sequence = helper.startSequence();
        for (int offset : new int[] { Registration.MECatalystOffset, Registration.MEFocusOffset }) {
            MTEHatchNbtConsumable[] hatch = new MTEHatchNbtConsumable[1];
            sequence = sequence.thenExecute("place " + offset, () -> hatch[0] = (MTEHatchNbtConsumable) ChancePatternTests
                .place(helper, ChancePatternTests.HATCH, Config.metaTileEntityOffset + offset, ForgeDirection.WEST)
                .getMetaTileEntity())
                .thenWaitUntil("wait for the ME network", 100, () -> {
                    AENetworkProxy proxy = ((IGridProxyable) hatch[0]).getProxy();
                    helper.assertTrue(proxy.isActive(), "The hatch should be on the network");
                })
                // it hands its storage to AE one tick later
                .thenIdle(2)
                .thenExecute("ask for a new one", () -> {
                    ItemStack worn = null;
                    for (Object item : Item.itemRegistry) for (int damage = 0; worn == null && damage < 64; damage++) {
                        ItemStack stack = new ItemStack((Item) item, 1, damage);
                        if (hatch[0].isItemValidForInputSlot(stack)) worn = stack;
                    }
                    helper.assertNotNull(worn, "Some item should fit the hatch");
                    IAEItemStack unused = AEItemStack.create(worn);
                    worn.setTagCompound(new NBTTagCompound());
                    worn.getTagCompound()
                        .setInteger("wear", 1);
                    int slot = hatch[0].getInputSlotCount();
                    hatch[0].mInventory[slot] = worn.copy();
                    IMEMonitor<IAEItemStack> network = storage((IGridProxyable) hatch[0]).getItemInventory();
                    helper.assertNotNull(
                        network.extractItems(AEItemStack.create(worn), Actionable.SIMULATE, new BaseActionSource()),
                        "The network should see the worn item");
                    helper.assertNull(
                        network.extractItems(unused, Actionable.MODULATE, new BaseActionSource()),
                        "The hatch should not give its worn item as a new one");
                    IAEItemStack taken = network
                        .extractItems(AEItemStack.create(worn), Actionable.MODULATE, new BaseActionSource());
                    helper.assertItemEqual(worn, taken == null ? null : taken.getItemStack(), "It should give the worn item as it is");
                    helper.assertNull(hatch[0].mInventory[slot], "The hatch should be empty then");
                });
        }
        sequence.thenSucceed();
    }

    /** An empty storage that is unlocked takes its turn by priority like any other. */
    @GameTest(template = "sifter", timeoutTicks = 200)
    public static void unlockedStorageWaitsForItsTurn(GameTestHelper helper) {
        Setup s = new Setup(helper, 1);
        GameTestSequence sequence = s.start();
        for (boolean tank : new boolean[] { false, true }) sequence = sequence
            .thenExecute("a sticky " + (tank ? "tank" : "chest") + " of low priority", () -> {
                ServerGui gui = tank ? s.fluids : s.items;
                s.number(gui, "priority", -5);
                s.toggle(gui, "sticky", true);
                s.toggle(gui, "auto_unlock", true);
                if (tank) s.tank.fill(new FluidStack(FluidRegistry.WATER, 10), true);
                else s.chest.setInventorySlotContents(0, new ItemStack(Blocks.dirt, 10));
            })
            .thenIdle(3)
            // AE sorts the storages when it first needs them, now with the sticky one in front
            .thenExecute("use the network, then empty it", () -> {
                s.store(1);
                s.empty();
            })
            .thenIdle(3)
            .thenExecute("something new arrives", () -> {
                s.store(10);
                s.helper.assertEquals(0, s.stored(tank ? s.fluids : s.items), "Taken before the cells of a higher priority");
                if (tank) s.tank.fill(new FluidStack(FluidRegistry.LAVA, 10), true);
                else s.chest.setInventorySlotContents(0, new ItemStack(Blocks.stone, 10));
            })
            .thenIdle(3)
            .thenExecute("it is not empty anymore", () -> {
                ServerGui gui = tank ? s.fluids : s.items;
                s.assertTakes(gui, 10, "something in it again");
                // another change of its state would sort the storages for the tank
                s.toggle(gui, "auto_unlock", false);
            });
        sequence.thenSucceed();
    }

    /** The slot of the storage works with ordinary stacks, the amount behind it does not fit into any other slot. */
    @GameTest(template = "sifter", timeoutTicks = 200)
    public static void storageSlotMovesOrdinaryStacks(GameTestHelper helper) {
        Setup s = new Setup(helper, 10);
        ItemStack stone = new ItemStack(Blocks.stone);
        s.start()
            .thenExecute("click with items", () -> {
                int full = s.chest.cap();
                s.chest.setInventorySlotContents(0, ChancePatternTests.sized(stone, 1_000_000));
                Slot slot = s.items.slot(0);
                var inventory = s.items.player.inventory;

                s.items.click(slot, 0, PICKUP);
                assertAmount(helper, 64, inventory.getItemStack(), "A click should take a stack");
                s.assertItems(1_000_000 - 64, "after taking a stack");
                s.assertNetworkItems(1_000_000 - 64);
                s.items.click(slot, 0, PICKUP);
                helper.assertNull(inventory.getItemStack(), "A click should put it back");
                s.assertItems(1_000_000, "after putting it back");
                s.assertNetworkItems(1_000_000);

                inventory.setItemStack(new ItemStack(Blocks.dirt, 5));
                s.items.click(slot, 0, PICKUP);
                assertAmount(helper, 5, inventory.getItemStack(), "Another item should stay on the cursor");
                s.assertItems(1_000_000, "after clicking with another item");
                inventory.setItemStack(null);

                s.items.click(slot, 0, HOTBAR_KEY);
                for (ItemStack stack : inventory.mainInventory)
                    helper.assertTrue(stack == null || stack.stackSize <= 64, "A number key should not move the storage");
                s.assertItems(1_000_000, "after pressing a number key");

                s.items.click(slot, 0, QUICK_MOVE);
                s.assertItems(1_000_000 - 36 * 64, "after filling the inventory");
                s.chest.setInventorySlotContents(0, ChancePatternTests.sized(stone, full - 100));
                s.items.click(s.items.playerSlot(0), 0, QUICK_MOVE);
                s.assertItems(full - 36, "after moving a stack in");
                s.items.click(s.items.playerSlot(1), 0, QUICK_MOVE);
                s.assertItems(full - 36, "after moving in a stack that does not fit");
                assertAmount(helper, 64, s.chest.getStackInSlot(1), "The stack should wait in the first input slot");
            })
            .thenSucceed();
    }

    @GameTest(template = "sifter", timeoutTicks = 200)
    public static void tankSlotTakesContainers(GameTestHelper helper) {
        Setup s = new Setup(helper, 1);
        s.start()
            .thenExecute("click with buckets", () -> {
                var inventory = s.fluids.player.inventory;
                inventory.setItemStack(new ItemStack(Items.lava_bucket));
                s.clickFluid(0);
                helper.assertSame(
                    Items.bucket,
                    inventory.getItemStack()
                        .getItem(),
                    "The click should empty the bucket");
                s.assertNetworkFluid(1000);
                s.clickFluid(0);
                helper.assertSame(
                    Items.lava_bucket,
                    inventory.getItemStack()
                        .getItem(),
                    "The click should fill the bucket");
                s.assertNetworkFluid(0);
            })
            .thenSucceed();
    }

    private static IStorageGrid storage(IGridProxyable machine) {
        try {
            return machine.getProxy()
                .getStorage();
        } catch (GridAccessException e) {
            throw new AssertionError(e);
        }
    }

    private static void assertAmount(GameTestHelper helper, int amount, ItemStack stack, String message) {
        helper.assertEquals(amount, stack == null ? 0 : stack.stackSize, message);
    }

    private static MouseData leftClick() {
        return new MouseData(Side.SERVER, 0, false, false, false);
    }

    /** A chest and a tank with open GUIs beside a drive that holds an empty cell for either. */
    private static final class Setup {

        final GameTestHelper helper;
        final int tier;
        SuperChestME chest;
        SuperTankME tank;
        ServerGui items, fluids;

        Setup(GameTestHelper helper, int tier) {
            this.helper = helper;
            this.tier = tier;
        }

        GameTestSequence start() {
            return helper.startSequence()
                .thenExecute("place them", () -> {
                    chest = (SuperChestME) ChancePatternTests
                        .place(
                            helper,
                            ChancePatternTests.HATCH,
                            Config.metaTileEntityOffset + Registration.MEChest + tier - 1,
                            ForgeDirection.EAST)
                        .getMetaTileEntity();
                    tank = (SuperTankME) ChancePatternTests
                        .place(helper, TANK, Config.metaTileEntityOffset + Registration.METank + tier - 1, ForgeDirection.UP)
                        .getMetaTileEntity();
                    helper.setSlot(
                        "drive",
                        0,
                        AEApi.instance()
                            .definitions()
                            .items()
                            .cell64k()
                            .maybeStack(1)
                            .get());
                    helper.setSlot("drive", 1, new ItemStack(ItemAndBlockHolder.CELL64K));
                })
                .thenWaitUntil(
                    "wait for the ME network",
                    100,
                    () -> helper.assertTrue(chest.isActive() && tank.isActive(), "Both should be on the network"))
                .thenExecute("open their GUIs", () -> {
                    items = new ServerGui(helper, chest);
                    fluids = new ServerGui(helper, tank);
                });
        }

        void number(ServerGui gui, String name, int value) {
            gui.send(gui.handler(name), ValueSyncHandler.SYNC_VALUE, packet -> packet.writeVarIntToBuffer(value));
        }

        void toggle(ServerGui gui, String name, boolean on) {
            gui.send(gui.handler(name), ValueSyncHandler.SYNC_VALUE, packet -> packet.writeBoolean(on));
        }

        void numbers(String name, int value) {
            number(items, name, value);
            number(fluids, name, value);
        }

        void toggles(String name, boolean on) {
            toggle(items, name, on);
            toggle(fluids, name, on);
        }

        /** Clicks the filter slots with something on the cursor. */
        void filter(ItemStack item, ItemStack container) {
            items.player.inventory.setItemStack(item);
            SyncHandler<?> itemFilter = items.all(ItemSlot.class)
                .get(3)
                .getSyncHandler();
            items.send(itemFilter, PhantomItemSlotSH.SYNC_CLICK, leftClick()::writeToPacket);
            items.container.detectAndSendChanges();
            fluids.player.inventory.setItemStack(container);
            clickFluid(1);
        }

        /** Clicks the storage or the filter of the tank. */
        void clickFluid(int slot) {
            SyncHandler<?> handler = fluids.all(FluidSlot.class)
                .get(slot)
                .getSyncHandler();
            fluids.send(handler, FluidSlotSyncHandler.SYNC_CLICK, leftClick()::writeToPacket);
            fluids.container.detectAndSendChanges();
        }

        /** Puts stone and lava into the network. */
        void store(int amount) {
            helper.assertNull(
                storage().getItemInventory()
                    .injectItems(
                        AEItemStack.create(new ItemStack(Blocks.stone))
                            .setStackSize(amount),
                        Actionable.MODULATE,
                        new BaseActionSource()),
                "The network should take the stone");
            helper.assertNull(
                storage().getFluidInventory()
                    .injectItems(
                        AEFluidStack.create(new FluidStack(FluidRegistry.LAVA, 1))
                            .setStackSize(amount),
                        Actionable.MODULATE,
                        new BaseActionSource()),
                "The network should take the lava");
        }

        /** The only stone and lava of the network, all of it in the chest and the tank. */
        void fillWith(int amount) {
            storage().getItemInventory()
                .extractItems(
                    AEItemStack.create(new ItemStack(Blocks.stone))
                        .setStackSize(Integer.MAX_VALUE),
                    Actionable.MODULATE,
                    new BaseActionSource());
            storage().getFluidInventory()
                .extractItems(
                    AEFluidStack.create(new FluidStack(FluidRegistry.LAVA, 1))
                        .setStackSize(Integer.MAX_VALUE),
                    Actionable.MODULATE,
                    new BaseActionSource());
            chest.setInventorySlotContents(0, ChancePatternTests.sized(new ItemStack(Blocks.stone), amount));
            tank.fill(new FluidStack(FluidRegistry.LAVA, amount), true);
        }

        void empty() {
            chest.setInventorySlotContents(0, null);
            tank.drain(ForgeDirection.UNKNOWN, Integer.MAX_VALUE, true);
        }

        /** What the machine of a GUI holds. */
        int stored(ServerGui gui) {
            if (gui == fluids) return tank.getFluid() == null ? 0 : tank.getFluid().amount;
            ItemStack stack = chest.getStackInSlot(0);
            return stack == null ? 0 : stack.stackSize;
        }

        /** Of ten more in the network, the machine of the GUI should take as many. */
        void assertTakes(ServerGui gui, int amount, String with) {
            int before = stored(gui);
            store(10);
            helper.assertEquals(amount, stored(gui) - before, "Taken with " + with);
        }

        void assertStored(int amount, String when) {
            assertItems(amount, when);
            helper.assertEquals(amount, stored(fluids), "Lava in the tank " + when);
        }

        void assertItems(int amount, String when) {
            helper.assertEquals(amount, stored(items), "Stone in the chest " + when);
        }

        long networkFluid() {
            IAEFluidStack lava = storage().getFluidInventory()
                .getStorageList()
                .findPrecise(AEFluidStack.create(new FluidStack(FluidRegistry.LAVA, 1)));
            return lava == null ? 0 : lava.getStackSize();
        }

        long networkItems() {
            IAEItemStack stone = storage().getItemInventory()
                .getStorageList()
                .findPrecise(AEItemStack.create(new ItemStack(Blocks.stone)));
            return stone == null ? 0 : stone.getStackSize();
        }

        void assertNetworkFluid(int amount) {
            helper.assertEquals((long) amount, networkFluid(), "Lava in the network");
        }

        void assertNetworkItems(int amount) {
            helper.assertEquals((long) amount, networkItems(), "Stone in the network");
        }

        IStorageGrid storage() {
            return SuperStorageTests.storage(chest);
        }
    }
}
