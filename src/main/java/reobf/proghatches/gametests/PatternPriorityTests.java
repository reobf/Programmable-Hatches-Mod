package reobf.proghatches.gametests;

import static appeng.util.item.AEItemStackType.ITEM_STACK_TYPE;
import static com.gtnewhorizons.horizonqa.api.TestPos.at;
import static reobf.proghatches.gametests.ChancePatternTests.ae;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Future;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ForgeDirection;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.api.RecipeViewerSettings;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.ValueSyncHandler;
import com.cleanroommc.modularui.widget.WidgetTree;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.TestPos;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;
import com.mojang.authlib.GameProfile;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.implementations.ICraftingPatternItem;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.crafting.ICraftingJob;
import appeng.api.networking.crafting.ICraftingMedium;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingProviderHelper;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.security.MachineSource;
import appeng.api.storage.IMEInventoryHandler;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import appeng.api.storage.data.IItemList;
import appeng.api.util.IInterfaceViewable;
import appeng.me.helpers.IGridProxyable;
import appeng.tile.misc.TileInterface;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.metatileentity.BaseMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import io.netty.buffer.Unpooled;
import reobf.proghatches.gt.metatileentity.CyclicPatternDualInputHatch;
import reobf.proghatches.gt.metatileentity.PatternDualInputHatch;
import reobf.proghatches.gt.metatileentity.PatternDualInputHatchInventoryMappingSlave;
import reobf.proghatches.gt.metatileentity.RecipeFilterCRIB;
import reobf.proghatches.gt.metatileentity.util.IDataCopyablePlaceHolder;
import reobf.proghatches.gt.metatileentity.util.PatternPriority;
import reobf.proghatches.main.Config;
import reobf.proghatches.main.MyMod;
import reobf.proghatches.main.registration.Registration;

/**
 * The priority of the pattern hatches next to that of real ME interfaces. Every pattern makes the same product from a
 * carpet of its own color, so the color tells which one AE uses.
 */
@GameTestHolder(value = MyMod.MODID, templatePrefix = "chance")
public class PatternPriorityTests {

    private static final int STOCK = 4;
    private static final int PRIORITY = 2;

    @GameTest(template = "sifter", timeoutTicks = 600)
    public static void hatchesAndInterfacesShareOneOrder(GameTestHelper helper) {
        TestPos near = ChancePatternTests.HATCH, far = at(1, 2, 2);
        PatternDualInputHatch[] hatch = new PatternDualInputHatch[1];
        List<Future<ICraftingJob>> job = new ArrayList<>();
        var sequence = helper.startSequence()
            .thenExecute("place two interfaces and a hatch", () -> {
                Block iface = AEApi.instance()
                    .definitions()
                    .blocks()
                    .iface()
                    .maybeBlock()
                    .get();
                helper.setBlock(near, iface);
                helper.setBlock(far, iface);
                hatch[0] = (PatternDualInputHatch) machine(helper, at(2, 1, 2), Registration.PatternOffset, ForgeDirection.WEST);
                helper.setSlot("drive", 0, cell(helper));
            })
            .thenWaitUntil("wait for the network", 100, () -> {
                helper.assertTrue(iface(helper, near).getProxy().isActive(), "The near interface should be on the network");
                helper.assertTrue(iface(helper, far).getProxy().isActive(), "The far interface should be on the network");
                helper.assertTrue(hatch[0].isActive(), "The hatch should be on the network");
            })
            .thenExecute("insert the patterns", () -> {
                IInventory patterns = iface(helper, near).getInterfaceDuality()
                    .getPatterns();
                patterns.setInventorySlotContents(0, pattern(0));
                patterns.setInventorySlotContents(1, pattern(1));
                iface(helper, far).getInterfaceDuality()
                    .getPatterns()
                    .setInventorySlotContents(0, pattern(2));
                iface(helper, far).getInterfaceDuality()
                    .setPriority(5);
                hatch[0].getPatterns()
                    .setInventorySlotContents(0, pattern(3));
                hatch[0].getPatterns()
                    .setInventorySlotContents(1, pattern(4));
            });
        // colors 0 and 1 are the interface at 0, color 2 is the interface at 5, colors 3 and 4 are the hatch
        int[] priorities = { 3, -1, 7 };
        int[][] orders = { { 1, 0, 4, 3, 2 }, { 4, 3, 1, 0, 2 }, { 1, 0, 2, 4, 3 } };
        for (int i = 0; i < priorities.length; i++) {
            int priority = priorities[i];
            int[] order = orders[i];
            sequence = sequence
                .thenExecute("set the hatch to " + priority, () -> hatch[0].patternPriority.set(priority))
                .thenIdle(5)
                .thenExecute("compare the order at " + priority, () -> {
                    helper.assertEquals(
                        Arrays.toString(order),
                        Arrays.toString(order(helper, near)),
                        "The patterns AE tries first to last with the hatch at " + priority);
                    job.clear();
                    job.add(plan(helper, near, STOCK + 1));
                })
                .thenWaitUntil(
                    "wait for the plan",
                    100,
                    () -> helper.assertTrue(
                        job.get(0)
                            .isDone(),
                        "The plan should be calculated"))
                .thenExecute("check the ingredients", () -> {
                    long[] used = used(job.get(0));
                    long[] expected = new long[5];
                    expected[order[0]] = STOCK;
                    expected[order[1]] = 1;
                    helper.assertEquals(
                        Arrays.toString(expected),
                        Arrays.toString(used),
                        "The plan should use up the first pattern's ingredient and take the rest from the second");
                });
        }
        sequence.thenSucceed();
    }

    @GameTest(template = "sifter", timeoutTicks = 300)
    public static void everyPatternHatchOffersItsPriority(GameTestHelper helper) {
        int[] ids = { Registration.PatternOffset, Registration.PatternOffsetBus, Registration.ExPatternOffset,
            Registration.SuperPatternOffset, Registration.PatternMappingSlaveOffset, Registration.CyclicPatternOffset,
            Registration.ExPatternOffsetAutogen };
        MetaTileEntity[] machines = new MetaTileEntity[ids.length];
        helper.startSequence()
            .thenExecute("place the hatches around a column of controllers", () -> {
                TestPos controller = helper.absolute("controller");
                Block block = helper.getWorld()
                    .getBlock(controller.x(), controller.y(), controller.z());
                int meta = helper.getWorld()
                    .getBlockMetadata(controller.x(), controller.y(), controller.z());
                for (int y = 2; y < 6; y++) helper.setBlock(at(0, y, 2), block, meta);
                for (int i = 0; i < ids.length; i++) machines[i] = i < 5
                    ? machine(helper, at(1, i + 1, 2), ids[i], ForgeDirection.WEST)
                    : machine(helper, at(0, i - 3, 3), ids[i], ForgeDirection.NORTH);
            })
            .thenWaitUntil("wait for the network", 100, () -> {
                for (int i = 0; i < ids.length; i++) helper.assertTrue(
                    ((IGridProxyable) machines[i]).getProxy()
                        .isActive(),
                    "Machine " + ids[i] + " should be on the network");
            })
            .thenExecute("collect the patterns", () -> {
                for (int i = 0; i < ids.length; i++) {
                    priority(machines[i]).set(PRIORITY);
                    int[] expected;
                    if (machines[i] instanceof CyclicPatternDualInputHatch) {
                        setField(machines[i], "published", new ICraftingPatternDetails[] { details(helper), details(helper) });
                        invoke(machines[i], "rebuildOffered");
                        expected = new int[] { -72, -72 };
                    } else if (machines[i] instanceof RecipeFilterCRIB) {
                        setField(
                            machines[i],
                            "genPatternsDetails",
                            new ICraftingPatternDetails[] { details(helper), details(helper) });
                        expected = new int[] { -72, -72 };
                    } else {
                        IInventory patterns = ((IInterfaceViewable) machines[i]).getPatterns();
                        patterns.setInventorySlotContents(0, pattern(0));
                        patterns.setInventorySlotContents(35, pattern(1));
                        expected = new int[] { -72, -37 };
                    }
                    helper.assertEquals(
                        Arrays.toString(expected),
                        Arrays.toString(offered(machines[i])),
                        "Priorities of the first and the last pattern of machine " + ids[i]);
                    // the second time the hatches take the patterns from their cache
                    priority(machines[i]).set(-PRIORITY);
                    for (int k = 0; k < expected.length; k++) expected[k] += 144;
                    helper.assertEquals(
                        Arrays.toString(expected),
                        Arrays.toString(offered(machines[i])),
                        "Machine " + ids[i] + " should follow the change");
                }
            })
            .thenExecute("fill the first page of the super hatch", () -> {
                PatternDualInputHatch hatch = (PatternDualInputHatch) machines[3];
                hatch.patternPriority.set(PRIORITY);
                for (int slot = 0; slot < 36; slot++) hatch.getPatterns()
                    .setInventorySlotContents(slot, pattern(0));
                helper.assertEquals(
                    72,
                    hatch.getPatterns()
                        .getSizeInventory(),
                    "A full page unlocks the next");
                hatch.getPatterns()
                    .setInventorySlotContents(71, pattern(1));
                int[] offered = offered(hatch);
                helper.assertEquals(-72, offered[0], "The first slot of two pages");
                helper.assertEquals(-37, offered[36], "The last slot of two pages stays before the next priority");
                for (int i = 1; i < offered.length; i++)
                    helper.assertTrue(offered[i] >= offered[i - 1], "A later slot is never used later");
            })
            .thenSucceed();
    }

    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void priorityIsSavedAndCopied(GameTestHelper helper) {
        FakePlayer player = player(helper);
        for (int id : new int[] { Registration.PatternOffset, Registration.PatternMappingSlaveOffset }) {
            MetaTileEntity from = machine(helper, at(1, 1, 2), id, ForgeDirection.WEST);
            MetaTileEntity to = machine(helper, at(1, 2, 2), id, ForgeDirection.WEST);
            priority(from).set(-12);

            NBTTagCompound saved = new NBTTagCompound();
            ((TileEntity) from.getBaseMetaTileEntity()).writeToNBT(saved);
            helper.assertEquals(-12, priority(restore(helper, saved)).get(), "The priority should survive a reload");
            saved.removeTag("patternPriority");
            helper.assertEquals(0, priority(restore(helper, saved)).get(), "A machine from an older save starts at 0");

            NBTTagCompound copied = ((IDataCopyablePlaceHolder) from).getCopiedData(player);
            helper.assertTrue(((IDataCopyablePlaceHolder) to).pasteCopiedData(player, copied), "The settings should be pasted");
            helper.assertEquals(-12, priority(to).get(), "The priority should be copied");
            copied.removeTag("patternPriority");
            helper.assertTrue(((IDataCopyablePlaceHolder) to).pasteCopiedData(player, copied), "Older settings should be pasted");
            helper.assertEquals(-12, priority(to).get(), "Settings without a priority should leave it alone");

            priority(to).set(Integer.MAX_VALUE);
            helper.assertEquals(PatternPriority.LIMIT, priority(to).get(), "The priority should stay in AE's range");
        }
        helper.succeed();
    }

    /** The GUI as the server builds it. The buttons and the text field act here as they do on the client. */
    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void rightClickOpensThePriorityWindow(GameTestHelper helper) {
        int[] ids = { Registration.PatternOffset, Registration.SuperPatternOffset, Registration.CyclicPatternOffset,
            Registration.ExPatternOffsetAutogen, Registration.PatternMappingSlaveOffset };
        for (int id : ids) {
            MetaTileEntity machine = machine(helper, at(1, 1, 2), id, ForgeDirection.WEST);
            boolean generated = machine instanceof RecipeFilterCRIB;
            String button = generated ? "open_multiplier" : "open_patterns";
            String window = generated ? "gen_multiplier_panel" : "pattern_panel";

            Gui left = new Gui(helper, machine);
            left.click(button, 0);
            helper.assertTrue(left.isOpen(window), "The left click should open the button's own window of machine " + id);
            helper.assertFalse(left.isOpen("pattern_priority_panel"), "The left click should not open the priority of " + id);

            Gui right = new Gui(helper, machine);
            right.click(button, 1);
            helper.assertTrue(right.isOpen("pattern_priority_panel"), "The right click should open the priority of " + id);
            helper.assertFalse(right.isOpen(window), "The right click should not open the other window of " + id);

            right.type(8);
            helper.assertEquals(8, priority(machine).get(), "The number typed by the client should reach machine " + id);
            helper.assertTrue(right.tooltipChanged(), "The tooltip on the client should learn the number of " + id);
        }
        helper.succeed();
    }

    private static final class Gui {

        private final ModularSyncManager sync = new ModularSyncManager(false);
        private final PanelSyncManager main = new PanelSyncManager(sync, true);
        private final ModularPanel panel;

        @SuppressWarnings("unchecked")
        Gui(GameTestHelper helper, MetaTileEntity machine) {
            FakePlayer player = player(helper);
            var tile = machine.getBaseMetaTileEntity();
            PosGuiData data = new PosGuiData(player, tile.getXCoord(), tile.getYCoord(), tile.getZCoord());
            UISettings settings = new UISettings(RecipeViewerSettings.DUMMY);
            panel = ((IGuiHolder<PosGuiData>) machine).buildUI(data, main, settings);
            WidgetTree.collectSyncValues(main, panel);
            new ModularContainer().construct(player, sync, settings, panel.getName(), data);
        }

        void click(String name, int mouseButton) {
            ButtonWidget<?> button = WidgetTree.findFirstWithName(panel, name, ButtonWidget.class);
            button.playClickSound(false);
            button.onMousePressed(mouseButton);
        }

        boolean isOpen(String window) {
            return main.findPanelHandlerNullable(window)
                .isPanelOpen();
        }

        void type(int number) {
            PacketBuffer packet = new PacketBuffer(Unpooled.buffer());
            packet.writeVarIntToBuffer(number);
            try {
                sync.receiveWidgetUpdate(
                    "pattern_priority_window",
                    "auto_sync:pattern_priority_window:0",
                    false,
                    ValueSyncHandler.SYNC_VALUE,
                    packet);
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        }

        boolean tooltipChanged() {
            return ((ValueSyncHandler<?, ?>) main.findSyncHandlerNullable("patternPriority", 0)).updateCacheFromSource(false);
        }
    }

    private static MetaTileEntity machine(GameTestHelper helper, TestPos pos, int offset, ForgeDirection facing) {
        return (MetaTileEntity) ChancePatternTests.place(helper, pos, Config.metaTileEntityOffset + offset, facing)
            .getMetaTileEntity();
    }

    private static PatternPriority priority(IMetaTileEntity machine) {
        return machine instanceof PatternDualInputHatchInventoryMappingSlave<?> mirror ? mirror.patternPriority
            : ((PatternDualInputHatch) machine).patternPriority;
    }

    private static IMetaTileEntity restore(GameTestHelper helper, NBTTagCompound saved) {
        BaseMetaTileEntity tile = new BaseMetaTileEntity();
        tile.setWorldObj(helper.getWorld());
        tile.readFromNBT((NBTTagCompound) saved.copy());
        return tile.getMetaTileEntity();
    }

    private static FakePlayer player(GameTestHelper helper) {
        return new FakePlayer(helper.getWorld(), new GameProfile(UUID.randomUUID(), "PriorityTest"));
    }

    private static TileInterface iface(GameTestHelper helper, TestPos pos) {
        TestPos abs = helper.absolute(pos);
        return (TileInterface) helper.getWorld()
            .getTileEntity(abs.x(), abs.y(), abs.z());
    }

    private static ItemStack ingredient(int color) {
        return new ItemStack(Blocks.carpet, 1, color);
    }

    private static ItemStack product() {
        return new ItemStack(Blocks.sponge);
    }

    private static ItemStack pattern(int color) {
        return PalladiumLineTests.Line.pattern(
            new IAEStack<?>[] { ae(ingredient(color), 1) },
            new IAEStack<?>[] { ae(product(), 1) },
            false);
    }

    private static ICraftingPatternDetails details(GameTestHelper helper) {
        ItemStack pattern = pattern(0);
        return ((ICraftingPatternItem) pattern.getItem()).getPatternForItem(pattern, helper.getWorld());
    }

    /** The colors in the order in which AE tries their patterns. */
    private static int[] order(GameTestHelper helper, TestPos network) {
        List<Integer> colors = new ArrayList<>();
        for (ICraftingPatternDetails pattern : crafting(helper, network).getCraftingFor(ae(product(), 1), null, 0, helper.getWorld()))
            colors.add(pattern.getCondensedInputs()[0].getItemDamage());
        return colors.stream()
            .mapToInt(i -> i)
            .toArray();
    }

    private static Future<ICraftingJob> plan(GameTestHelper helper, TestPos network, int amount) {
        TileInterface iface = iface(helper, network);
        try {
            return crafting(helper, network).beginCraftingJob(
                helper.getWorld(),
                iface.getProxy()
                    .getGrid(),
                new MachineSource(iface),
                ae(product(), amount),
                null);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    /** How much of each color a plan takes from the network. */
    private static long[] used(Future<ICraftingJob> job) {
        IItemList<IAEItemStack> plan = AEApi.instance()
            .storage()
            .createItemList();
        try {
            job.get()
                .populatePlan(plan);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        long[] used = new long[5];
        for (IAEItemStack stack : plan)
            if (stack.getItem() == ingredient(0).getItem()) used[stack.getItemDamage()] += stack.getStackSize();
        return used;
    }

    private static ICraftingGrid crafting(GameTestHelper helper, TestPos network) {
        try {
            return iface(helper, network).getProxy()
                .getCrafting();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static int[] offered(MetaTileEntity machine) {
        List<Integer> priorities = new ArrayList<>();
        ((ICraftingProvider) machine).provideCrafting(new ICraftingProviderHelper() {

            @Override
            public void addCraftingOption(ICraftingMedium medium, ICraftingPatternDetails pattern) {
                priorities.add(pattern.getPriority());
            }

            @Override
            public void setEmitable(IAEItemStack stack) {}

            @Override
            public void setEmitable(IAEStack<?> stack) {}
        });
        return priorities.stream()
            .mapToInt(i -> i)
            .toArray();
    }

    private static void setField(Object target, String name, Object value) {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
            return;
        } catch (NoSuchFieldException ignored) {} catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
        throw new AssertionError("Missing field " + name);
    }

    private static void invoke(Object target, String name) {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) try {
            Method method = type.getDeclaredMethod(name);
            method.setAccessible(true);
            method.invoke(target);
            return;
        } catch (NoSuchMethodException ignored) {} catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        throw new AssertionError("Missing method " + name);
    }

    private static ItemStack cell(GameTestHelper helper) {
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
        for (int color = 0; color < 5; color++) helper.assertNull(
            inv.injectItems(ae(ingredient(color), STOCK), Actionable.MODULATE, new BaseActionSource()),
            "The cell should take the ingredients");
        return cell;
    }
}
