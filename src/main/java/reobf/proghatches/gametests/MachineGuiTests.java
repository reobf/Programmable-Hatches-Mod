package reobf.proghatches.gametests;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.value.sync.FluidSlotSyncHandler;
import com.cleanroommc.modularui.value.sync.ValueSyncHandler;
import com.cleanroommc.modularui.widgets.FluidDisplayWidget;
import com.cleanroommc.modularui.widgets.slot.FluidSlot;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.TestPos;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import cpw.mods.fml.relauncher.Side;
import gregtech.api.GregTechAPI;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import reobf.proghatches.gt.metatileentity.DualInputHatchSlaveBus;
import reobf.proghatches.gt.metatileentity.DualInputHatchSlaveHatch;
import reobf.proghatches.gt.metatileentity.IngredientBuffer;
import reobf.proghatches.gt.metatileentity.WaterProvider;
import reobf.proghatches.main.Config;
import reobf.proghatches.main.MyMod;
import reobf.proghatches.main.registration.Registration;

/** GUIs of single machines, built and used on the server. */
@GameTestHolder(value = MyMod.MODID, templatePrefix = "chance")
public class MachineGuiTests {

    private static final TestPos MACHINE = ChancePatternTests.HATCH;

    /** Opened at a mirror, these two show the GUI of the hatch they mirror. */
    private static final List<Class<?>> WITHOUT_GUI = Arrays.asList(DualInputHatchSlaveBus.class, DualInputHatchSlaveHatch.class);

    /** What cannot be built on the server never opens. */
    @GameTest(template = "sifter", timeoutTicks = 200)
    public static void everyMachineBuildsItsGui(GameTestHelper helper) {
        List<String> built = new ArrayList<>(), broken = new ArrayList<>();
        for (int id = 0; id < GregTechAPI.METATILEENTITIES.length; id++) {
            IMetaTileEntity type = GregTechAPI.METATILEENTITIES[id];
            if (type == null || !type.getClass()
                .getName()
                .startsWith("reobf.proghatches.") || WITHOUT_GUI.contains(type.getClass())
                || !((MetaTileEntity) type).hasMui2Gui()) continue;
            IGregTechTileEntity te = ChancePatternTests.place(helper, MACHINE, id, ForgeDirection.EAST);
            // GT fails to remove a multiblock that nobody owns.
            te.setOwnerName("MachineGuiTests");
            te.setOwnerUuid(UUID.nameUUIDFromBytes("MachineGuiTests".getBytes()));
            String name = id + " " + type.getClass()
                .getSimpleName();
            try {
                new ServerGui(helper, (MetaTileEntity) te.getMetaTileEntity()).container.detectAndSendChanges();
                built.add(name);
            } catch (Throwable e) {
                broken.add(name + ": " + e);
            }
            TestPos abs = helper.absolute(MACHINE);
            helper.getWorld()
                .setBlockToAir(abs.x(), abs.y(), abs.z());
        }
        helper.assertTrue(broken.isEmpty(), "GUIs that do not open: " + broken);
        helper.assertTrue(built.size() > 100, "Expected the PH machines, found " + built);
        helper.succeed();
    }

    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void ingredientBufferShowsAllItHolds(GameTestHelper helper) {
        int[][] slots = { { 9, 4 }, { 27, 7 } };
        for (int tier = 0; tier < slots.length; tier++) {
            IGregTechTileEntity te = ChancePatternTests
                .place(helper, MACHINE, Config.metaTileEntityOffset + Registration.IngBufferOffset + tier, ForgeDirection.WEST);
            IngredientBuffer buffer = (IngredientBuffer) te.getMetaTileEntity();
            ServerGui gui = new ServerGui(helper, buffer);
            List<ItemSlot> items = gui.all(ItemSlot.class);
            List<FluidSlot> fluids = gui.all(FluidSlot.class);
            helper.assertEquals(slots[tier][0] + 36, items.size(), "Item slots with the player's");
            helper.assertEquals(slots[tier][1], fluids.size(), "Fluid slots");

            int last = slots[tier][0] - 1;
            gui.player.inventory.setItemStack(new ItemStack(Blocks.stone, 64));
            gui.click(gui.slot(last), 0, 0);
            helper.assertEquals(64, buffer.getStackInSlot(last).stackSize, "Stone in the last slot");
            gui.player.inventory.setItemStack(new ItemStack(Items.lava_bucket));
            gui.send(
                fluids.get(slots[tier][1] - 1)
                    .getSyncHandler(),
                FluidSlotSyncHandler.SYNC_CLICK,
                new MouseData(Side.SERVER, 0, false, false, false)::writeToPacket);
            helper.assertEquals(1000, buffer.getFluid(slots[tier][1] - 1).amount, "Lava in the last tank");

            for (String button : new String[] { "item_output", "fluid_output" })
                gui.send(gui.handler(button), ValueSyncHandler.SYNC_VALUE, packet -> packet.writeBoolean(true));
            NBTTagCompound saved = new NBTTagCompound();
            buffer.saveNBTData(saved);
            helper.assertTrue(
                saved.getBoolean("mItemTransfer") && saved.getBoolean("mFluidTransfer"),
                "The buttons should switch the automatic output on");
        }
        helper.succeed();
    }

    @GameTest(template = "sifter", timeoutTicks = 200)
    public static void waterProviderShowsTheNetwork(GameTestHelper helper) {
        WaterProvider provider = (WaterProvider) ChancePatternTests
            .place(helper, MACHINE, Config.metaTileEntityOffset + Registration.WaterProviderOffset, ForgeDirection.WEST)
            .getMetaTileEntity();
        ServerGui offline = new ServerGui(helper, provider);
        helper.assertEquals(false, offline.value("active", 0).getValue(), "The provider should start offline");
        helper.startSequence()
            .thenWaitUntil("wait for the ME network", 100, () -> {
                offline.container.detectAndSendChanges();
                helper.assertEquals(true, offline.value("active", 0).getValue(), "The open GUI should turn online");
            })
            .thenSucceed();
    }

    /** They void nothing any more, but still tell what they were set to. */
    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void deprecatedVoidHatchesShowTheirMarks(GameTestHelper helper) {
        NBTTagCompound stone = new ItemStack(Blocks.stone).writeToNBT(new NBTTagCompound());
        ServerGui bus = withMark(helper, Registration.VBus, stone);
        helper.assertItemEqual(new ItemStack(Blocks.stone), bus.slot(15).getStack(), "The bus should show its last mark");
        bus.click(bus.slot(15), 0, 0);
        helper.assertNull(bus.player.inventory.getItemStack(), "The mark is not an item to take");

        NBTTagCompound lava = new FluidStack(FluidRegistry.LAVA, 1).writeToNBT(new NBTTagCompound());
        FluidStack shown = withMark(helper, Registration.VHatch, lava).all(FluidDisplayWidget.class)
            .get(15)
            .getValue()
            .getValue();
        helper.assertSame(FluidRegistry.LAVA, shown == null ? null : shown.getFluid(), "The hatch should show its last mark");
        helper.succeed();
    }

    private static ServerGui withMark(GameTestHelper helper, int machine, NBTTagCompound mark) {
        IGregTechTileEntity te = ChancePatternTests
            .place(helper, MACHINE, Config.metaTileEntityOffset + machine, ForgeDirection.WEST);
        NBTTagCompound saved = new NBTTagCompound();
        ((TileEntity) te).writeToNBT(saved);
        mark.setByte("Slot", (byte) 15);
        NBTTagList marks = new NBTTagList();
        marks.appendTag(mark);
        saved.setTag("Items", marks);
        ((TileEntity) te).readFromNBT(saved);
        ServerGui gui = new ServerGui(helper, (MetaTileEntity) te.getMetaTileEntity());
        gui.container.detectAndSendChanges();
        return gui;
    }
}
