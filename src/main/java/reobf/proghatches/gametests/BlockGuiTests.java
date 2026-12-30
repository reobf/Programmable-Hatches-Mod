package reobf.proghatches.gametests;

import static appeng.util.item.AEFluidStackType.FLUID_STACK_TYPE;
import static appeng.util.item.AEItemStackType.ITEM_STACK_TYPE;
import static com.gtnewhorizons.horizonqa.api.TestPos.at;
import static reobf.proghatches.gametests.ChancePatternTests.ae;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.value.sync.FluidSlotSyncHandler;
import com.cleanroommc.modularui.value.sync.PhantomItemSlotSH;
import com.cleanroommc.modularui.value.sync.ValueSyncHandler;
import com.cleanroommc.modularui.widgets.slot.FluidSlot;
import com.cleanroommc.modularui.widgets.slot.PhantomItemSlot;
import com.glodblock.github.loader.ItemAndBlockHolder;
import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.TestPos;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.definitions.IItemDefinition;
import appeng.api.networking.IGridHost;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.parts.IPartHost;
import appeng.api.parts.IPartItem;
import appeng.api.storage.IMEInventoryHandler;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import appeng.api.util.AEColor;
import appeng.util.item.AEFluidStack;
import cpw.mods.fml.common.network.ByteBufUtils;
import gregtech.api.enums.ItemList;
import gregtech.api.util.GTUtility;
import reobf.proghatches.ae.ItemEmitterPattern;
import reobf.proghatches.ae.TileStorageProxy;
import reobf.proghatches.block.TileIOHub;
import reobf.proghatches.item.ItemProgrammingCircuit;
import reobf.proghatches.main.MyMod;
import shedar.mods.ic2.nuclearcontrol.api.IPanelDataSource;

/** GUIs of blocks, cable parts and held items, built and used on the server. */
@GameTestHolder(value = MyMod.MODID, templatePrefix = "chance")
public class BlockGuiTests {

    /** Beside the network's controller. */
    private static final TestPos BLOCK = ChancePatternTests.HATCH;
    private static final TestPos NEXT_TO_DRIVE = at(1, 1, 1), OTHER_CABLE = at(2, 1, 2), OTHER_CONTROLLER = at(3, 1, 2);
    private static final ForgeDirection SIDE = ForgeDirection.UP;
    private static final BaseActionSource SOURCE = new BaseActionSource();
    private static final ItemStack STONE = new ItemStack(Blocks.stone), DIRT = new ItemStack(Blocks.dirt),
        LOG = new ItemStack(Blocks.log);

    /** What cannot be built on the server never opens. */
    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void everythingBuildsItsGui(GameTestHelper helper) {
        Set<Class<?>> built = new HashSet<>();
        List<String> broken = new ArrayList<>();
        for (Object o : Block.blockRegistry) {
            Block block = (Block) o;
            for (int n = 0; n < 16 && isOurs(block); n++) {
                int meta = n;
                if (block.hasTileEntity(meta))
                    build(built, broken, block.createTileEntity(helper.getWorld(), meta), () -> new ServerGui(helper, place(helper, block, meta)));
            }
        }
        for (Object o : Item.itemRegistry) {
            Item item = (Item) o;
            if (!isOurs(item)) continue;
            build(built, broken, item, () -> new ServerGui(helper, new ItemStack(item)));
            for (int damage = 0; damage < 3 && item instanceof IPartItem; damage++) {
                ItemStack stack = new ItemStack(item, 1, damage);
                build(built, broken, ((IPartItem) item).createPartFromItemStack(stack), () -> new ServerGui(helper, part(helper, stack), SIDE));
            }
        }
        helper.assertTrue(broken.isEmpty(), "GUIs that do not open: " + broken);
        helper.assertTrue(built.size() >= 16, "Expected 8 blocks, 5 parts and 3 items, found " + built);
        helper.succeed();
    }

    private static boolean isOurs(Object o) {
        return o.getClass()
            .getName()
            .startsWith("reobf.proghatches.");
    }

    private static void build(Set<Class<?>> built, List<String> broken, Object holder, Supplier<ServerGui> gui) {
        if (!(holder instanceof IGuiHolder)) return;
        try {
            gui.get().container.detectAndSendChanges();
            built.add(holder.getClass());
        } catch (Throwable e) {
            broken.add(holder.getClass() + ": " + e);
        }
    }

    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void submitterKeepsItsPatternsAndSettings(GameTestHelper helper) {
        TileEntity submitter = place(helper, MyMod.submitter, 0);
        ServerGui gui = new ServerGui(helper, submitter);
        helper.assertEquals(32, gui.all(PhantomItemSlot.class).size(), "Pattern slots");
        ItemStack pattern = PalladiumLineTests.Line.pattern(new IAEStack<?>[] { ae(DIRT, 1) }, new IAEStack<?>[] { ae(STONE, 1) }, false);
        mark(gui, 31, sized(pattern, 5));
        helper.assertItemEqual(pattern, stack(save(submitter), "inv31"), "One pattern should be marked");
        helper.assertEquals(5, gui.player.inventory.getItemStack().stackSize, "The patterns should stay on the cursor");
        mark(gui, 0, STONE);
        helper.assertFalse(save(submitter).hasKey("inv0"), "Only patterns can be marked");
        mark(gui, 31, null);
        helper.assertFalse(save(submitter).hasKey("inv31"), "A click with nothing should remove the mark");
        mark(gui, 31, pattern);

        gui.player.inventory.setInventorySlotContents(9, card(AEApi.instance().definitions().materials().cardSpeed(), 1));
        gui.player.inventory.setInventorySlotContents(10, card(AEApi.instance().definitions().materials().cardRedstone(), 3));
        for (int slot = 9; slot < 11; slot++) gui.click(gui.playerSlot(slot), 0, 1);
        helper.assertEquals(1, gui.player.inventory.getStackInSlot(9).stackSize, "Speed cards have no use here");
        helper.assertEquals(2, gui.player.inventory.getStackInSlot(10).stackSize, "One redstone card is enough");

        gui.send(gui.handler("power"), 1, 0);
        helper.assertFalse(save(submitter).getBoolean("on"), "A left click should switch it off");
        gui.send(gui.handler("power"), 1, 0);
        helper.assertTrue(save(submitter).getBoolean("on"), "Another left click should switch it on");
        gui.send(gui.handler("power"), 1, 1);
        helper.assertFalse(save(submitter).getBoolean("on"), "A right click should switch it off");
        helper.assertEquals(1, save(submitter).getInteger("index"), "A right click should skip a pattern");

        number(gui, "redstone", 0, 3);
        for (String setting : new String[] { "abort", "many", "skip" }) toggle(gui, setting, true);
        ServerGui loaded = new ServerGui(helper, reload(submitter));
        loaded.container.detectAndSendChanges();
        helper.assertItemEqual(card(AEApi.instance().definitions().materials().cardRedstone(), 1), loaded.slot(0).getStack(), "The card");
        helper.assertItemEqual(pattern, loaded.slot(32).getStack(), "The last pattern");
        helper.assertEquals(1, loaded.value("index", 0).getValue(), "The current pattern");
        helper.assertEquals(3, loaded.value("redstone", 0).getValue(), "The redstone mode");
        for (String setting : new String[] { "abort", "many", "skip" })
            helper.assertEquals(true, loaded.value(setting, 0).getValue(), "The setting " + setting);
        helper.succeed();
    }

    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void orbSwitcherKeepsLargeAmounts(GameTestHelper helper) {
        TileEntity switcher = place(helper, MyMod.orbswitcher, 0);
        ServerGui gui = new ServerGui(helper, switcher);
        number(gui, "amount", 0, 1000);
        toggle(gui, "nbt", true);
        toggle(gui, "meta", true);
        ServerGui loaded = new ServerGui(helper, reload(switcher));
        loaded.container.detectAndSendChanges();
        helper.assertEquals(1000, loaded.value("amount", 0).getValue(), "The amount");
        helper.assertEquals(true, loaded.value("nbt", 0).getValue(), "The NBT setting");
        helper.assertEquals(true, loaded.value("meta", 0).getValue(), "The damage setting");

        NBTTagCompound old = save(switcher);
        old.setByte("amount", (byte) 5);
        ServerGui converted = new ServerGui(helper, TileEntity.createAndLoadEntity(old));
        converted.container.detectAndSendChanges();
        helper.assertEquals(5, converted.value("amount", 0).getValue(), "The amount of an older save");
        helper.succeed();
    }

    /** The network on the other side of the proxy sees what is marked, as soon as it is. */
    @GameTest(template = "sifter", timeoutTicks = 300)
    public static void storageProxyShowsWhatIsMarked(GameTestHelper helper) {
        helper.setSlot("drive", 0, itemCell(helper));
        TileStorageProxy proxy = (TileStorageProxy) place(helper, MyMod.storageproxy, 0);
        TileStorageProxy second = (TileStorageProxy) place(helper, NEXT_TO_DRIVE, MyMod.storageproxy, 2);
        ItemStack bus = AEApi.instance()
            .definitions()
            .parts()
            .storageBus()
            .maybeStack(1)
            .get();
        otherNetwork(helper, bus);
        cable(helper, at(2, 1, 1), ForgeDirection.WEST, bus);
        ServerGui gui = new ServerGui(helper, proxy);
        String stone = STONE.getUnlocalizedName(), dirt = DIRT.getUnlocalizedName(), log = LOG.getUnlocalizedName();
        helper.startSequence()
            .thenWaitUntil("wait for the ME network", 100, () -> helper.assertTrue(proxy.getProxy().isActive(), "The proxy should be on the network"))
            .thenIdle(60)
            .thenExecute("change the marks", () -> {
                assertSeen(helper, false, "Nothing is marked yet");
                mark(gui, 35, STONE);
                assertSeen(helper, false, "Stone is marked", stone);
                number(gui, "mode", 0, 2);
                assertSeen(helper, false, "Everything passes", stone, dirt, log);
                text(gui, "filter", "logWood");
                number(gui, "mode", 0, 3);
                assertSeen(helper, false, "Logs pass", log);
                number(gui, "mode", 0, 0);
                assertSeen(helper, false, "Nothing passes");
                number(gui, "mode", 0, 1);
                mark(new ServerGui(helper, second), 0, DIRT);
                assertSeen(helper, false, "Each of the two proxies has a mark", stone, dirt);
                mark(gui, 35, null);
                assertSeen(helper, false, "The first mark is gone", dirt);
                mark(gui, 34, LOG);

                ServerGui loaded = new ServerGui(helper, reload(proxy));
                loaded.container.detectAndSendChanges();
                helper.assertItemEqual(LOG, loaded.slot(34).getStack(), "The mark");
                helper.assertEquals("logWood", loaded.value("filter", 0).getValue(), "The ore dictionary filter");
            })
            .thenIdle(60)
            .thenExecute("the marks are still there", () -> assertSeen(helper, false, "The proxy was loaded", dirt, log))
            .thenSucceed();
    }

    @GameTest(template = "sifter", timeoutTicks = 300)
    public static void fluidProxyShowsWhatIsMarked(GameTestHelper helper) {
        helper.setSlot("drive", 0, fluidCell(helper, FluidRegistry.LAVA));
        helper.setSlot("drive", 1, fluidCell(helper, FluidRegistry.WATER));
        TileStorageProxy proxy = (TileStorageProxy) place(helper, MyMod.storageproxy, 1);
        otherNetwork(helper, new ItemStack(ItemAndBlockHolder.FLUID_STORAGE_BUS));
        ServerGui gui = new ServerGui(helper, proxy);
        helper.assertEquals(36, gui.all(FluidSlot.class).size(), "Marks for fluids");
        helper.startSequence()
            .thenWaitUntil("wait for the ME network", 100, () -> helper.assertTrue(proxy.getProxy().isActive(), "The proxy should be on the network"))
            .thenIdle(60)
            .thenExecute("change the marks", () -> {
                assertSeen(helper, true, "Nothing is marked yet");
                markFluid(gui, 35, new ItemStack(Items.lava_bucket));
                assertSeen(helper, true, "Lava is marked", "lava");
                markFluid(gui, 0, new ItemStack(Items.water_bucket));
                assertSeen(helper, true, "Both are marked", "lava", "water");
                markFluid(gui, 35, null);
                assertSeen(helper, true, "The first mark is gone", "water");
            })
            .thenSucceed();
    }

    /** The cable part has the block's GUI and keeps its settings, too. */
    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void partsKeepWhatTheirGuiSets(GameTestHelper helper) {
        ServerGui proxy = new ServerGui(helper, part(helper, new ItemStack(MyMod.partproxy)), SIDE);
        mark(proxy, 35, STONE);
        number(proxy, "mode", 0, 4);
        text(proxy, "filter", "logWood");
        ServerGui sameProxy = new ServerGui(helper, reloadPart(helper), SIDE);
        sameProxy.container.detectAndSendChanges();
        helper.assertItemEqual(STONE, sameProxy.slot(35).getStack(), "The mark of the storage proxy");
        helper.assertEquals(4, sameProxy.value("mode", 0).getValue(), "The mode of the storage proxy");
        helper.assertEquals("logWood", sameProxy.value("filter", 0).getValue(), "The filter of the storage proxy");

        ServerGui tunnel = new ServerGui(helper, part(helper, new ItemStack(MyMod.part_tunnel)), SIDE);
        number(tunnel, "source", 0, 2);
        ServerGui sameTunnel = new ServerGui(helper, reloadPart(helper), SIDE);
        sameTunnel.container.detectAndSendChanges();
        helper.assertEquals(2, sameTunnel.value("source", 0).getValue(), "The source of the request tunnel");

        TileEntity block = place(helper, MyMod.request_tunnel, 0);
        number(new ServerGui(helper, block), "source", 0, 1);
        ServerGui sameBlock = new ServerGui(helper, reload(block));
        sameBlock.container.detectAndSendChanges();
        helper.assertEquals(1, sameBlock.value("source", 0).getValue(), "The source of the request tunnel's block");
        helper.succeed();
    }

    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void exportBusesTakeSpeedCards(GameTestHelper helper) {
        for (int kind = 0; kind < 2; kind++) {
            ServerGui gui = new ServerGui(helper, part(helper, new ItemStack(MyMod.stockingexport, 1, kind)), SIDE);
            gui.player.inventory.setInventorySlotContents(9, card(AEApi.instance().definitions().materials().cardCapacity(), 1));
            gui.player.inventory.setInventorySlotContents(10, card(AEApi.instance().definitions().materials().cardSpeed(), 20));
            for (int slot = 9; slot < 11; slot++) gui.click(gui.playerSlot(slot), 0, 1);
            helper.assertEquals(1, gui.player.inventory.getStackInSlot(9).stackSize, "Capacity cards have no use here");
            helper.assertEquals(4, gui.player.inventory.getStackInSlot(10).stackSize, "The bus should take 16 cards");
            ServerGui loaded = new ServerGui(helper, reloadPart(helper), SIDE);
            helper.assertItemEqual(card(AEApi.instance().definitions().materials().cardSpeed(), 16), loaded.slot(0).getStack(), "The cards");
        }
        helper.succeed();
    }

    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void hubHoldsItemsAndFluids(GameTestHelper helper) {
        TileIOHub hub = (TileIOHub) place(helper, MyMod.iohub, 0);
        ServerGui gui = new ServerGui(helper, hub);
        gui.player.inventory.setItemStack(sized(STONE, 64));
        gui.click(gui.slot(31), 0, 0);
        helper.assertItemEqual(sized(STONE, 64), hub.getStackInSlot(31), "The last slot");
        List<FluidSlot> tanks = gui.all(FluidSlot.class);
        helper.assertEquals(8, tanks.size(), "Tanks");
        gui.player.inventory.setItemStack(new ItemStack(Items.lava_bucket));
        gui.send(tanks.get(7).getSyncHandler(), FluidSlotSyncHandler.SYNC_CLICK, 0);
        helper.assertItemEqual(new ItemStack(Items.bucket), gui.player.inventory.getItemStack(), "The bucket should be emptied");
        FluidStack lava = hub.getTankInfo(ForgeDirection.UP)[7].fluid;
        helper.assertTrue(lava != null && lava.getFluid() == FluidRegistry.LAVA && lava.amount == 1000, "The last tank should hold the lava");

        gui.container.detectAndSendChanges();
        helper.assertEquals("", gui.value("name", 0).getValue(), "It has no name of its own yet");
        hub.setCustomName("Depot");
        gui.container.detectAndSendChanges();
        helper.assertEquals("Depot", gui.value("name", 0).getValue(), "The title should be its name");
        ServerGui loaded = new ServerGui(helper, reload(hub));
        loaded.container.detectAndSendChanges();
        helper.assertEquals("Depot", loaded.value("name", 0).getValue(), "The name should be saved");
        helper.succeed();
    }

    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void syncerKeepsStrengthsInRange(GameTestHelper helper) {
        TileEntity syncer = place(helper, MyMod.reactorsyncer, 0);
        ServerGui gui = new ServerGui(helper, syncer);
        number(gui, "tick", 0, 7);
        number(gui, "tick", 10, -5);
        number(gui, "tick", 19, 99);
        toggle(gui, "skip", true);
        ServerGui loaded = new ServerGui(helper, reload(syncer));
        loaded.container.detectAndSendChanges();
        int[] expected = { 7, 0, 15 }, ticks = { 0, 10, 19 };
        for (int i = 0; i < ticks.length; i++)
            helper.assertEquals(expected[i], loaded.value("tick", ticks[i]).getValue(), "The strength in tick " + ticks[i]);
        helper.assertEquals(true, loaded.value("skip", 0).getValue(), "The cycle setting");
        helper.succeed();
    }

    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void cardReaderTakesOnlyCards(GameTestHelper helper) {
        ItemStack card = null;
        for (Object item : Item.itemRegistry) if (item instanceof IPanelDataSource) card = new ItemStack((Item) item);
        TileEntity reader = place(helper, MyMod.reader, 0);
        ServerGui gui = new ServerGui(helper, reader);
        gui.player.inventory.setInventorySlotContents(9, STONE.copy());
        gui.player.inventory.setInventorySlotContents(10, card.copy());
        for (int slot = 9; slot < 11; slot++) gui.click(gui.playerSlot(slot), 0, 1);
        helper.assertItemEqual(STONE, gui.player.inventory.getStackInSlot(9), "Stone is no card");
        helper.assertNull(gui.player.inventory.getStackInSlot(10), "The card should go into the reader");
        helper.assertItemEqual(card, new ServerGui(helper, reload(reader)).slot(0).getStack(), "The card");
        gui.player.inventory.setItemStack(STONE.copy());
        gui.click(gui.slot(26), 0, 0);
        helper.assertNull(gui.slot(26).getStack(), "Stone cannot be put in by hand, either");
        helper.succeed();
    }

    /** The second slot never runs out; what lies in the first one is the player's. */
    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void toolkitMakesCircuits(GameTestHelper helper) {
        ItemStack mold = ItemList.Shape_Mold_Plate.get(1);
        ServerGui gui = new ServerGui(helper, new ItemStack(MyMod.toolkit));
        gui.tick(1);
        helper.assertItemEqual(ItemProgrammingCircuit.wrap(null, 64), gui.slot(1).getStack(), "Circuits that ask for no circuit");
        gui.player.inventory.setItemStack(mold.copy());
        gui.click(gui.slot(0), 0, 0);
        gui.tick(1);
        ItemStack circuits = ItemProgrammingCircuit.wrap(mold, 64);
        helper.assertItemEqual(circuits, gui.slot(1).getStack(), "Circuits that ask for the mold");
        for (int stacks = 1; stacks <= 2; stacks++) {
            gui.click(gui.slot(1), 0, 1);
            gui.tick(1);
            helper.assertEquals(64 * stacks, count(gui, circuits), "Every shift click should give one stack");
            helper.assertItemEqual(circuits, gui.slot(1).getStack(), "The slot should be filled again");
        }
        gui.player.inventory.setItemStack(STONE.copy());
        gui.click(gui.slot(1), 0, 0);
        helper.assertItemEqual(STONE, gui.player.inventory.getItemStack(), "Nothing can be put into the second slot");
        gui.close();
        helper.assertEquals(1, count(gui, mold), "Closing should give the mold back");
        helper.assertEquals(128, count(gui, circuits), "Closing should give nothing else");
        helper.succeed();
    }

    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void toolkitDropsWhatDoesNotFit(GameTestHelper helper) {
        ServerGui gui = new ServerGui(helper, new ItemStack(MyMod.toolkit));
        TestPos abs = helper.absolute(BLOCK);
        gui.player.setPosition(abs.x() + 0.5, abs.y() + 1, abs.z() + 0.5);
        gui.player.inventory.setItemStack(new ItemStack(Items.diamond, 3));
        gui.click(gui.slot(0), 0, 0);
        for (int slot = 0; slot < 36; slot++)
            if (gui.player.inventory.getStackInSlot(slot) == null) gui.player.inventory.setInventorySlotContents(slot, sized(DIRT, 64));
        gui.close();
        int dropped = 0;
        for (Object o : helper.getWorld().getEntitiesWithinAABB(
            EntityItem.class,
            AxisAlignedBB.getBoundingBox(abs.x() - 2, abs.y() - 2, abs.z() - 2, abs.x() + 3, abs.y() + 5, abs.z() + 3))) {
            ItemStack stack = ((EntityItem) o).getEntityItem();
            if (stack.getItem() == Items.diamond) dropped += stack.stackSize;
        }
        helper.assertEquals(3, dropped, "The diamonds should lie on the ground");
        helper.succeed();
    }

    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void emitterPatternKeepsItsOutput(GameTestHelper helper) {
        ItemStack held = new ItemStack(MyMod.emitterpattern);
        ServerGui gui = new ServerGui(helper, held);
        mark(gui, 0, null);
        helper.assertFalse(held.hasTagCompound(), "A pattern that nothing is marked in should stack with new ones");
        ItemStack named = sized(STONE, 7);
        named.setStackDisplayName("named");
        mark(gui, 0, named);
        helper.assertItemEqual(sized(named, 1), gui.slot(0).getStack(), "The mark is one item with its tag");
        helper.assertEquals(ae(named, 1), output(helper, held), "The output");
        helper.assertEquals(1L, output(helper, held).getStackSize(), "One is asked for until another number is set");
        gui.send(gui.value("amount", 0), ValueSyncHandler.SYNC_VALUE, packet -> packet.writeLong(5_000_000_000L));
        helper.assertEquals(5_000_000_000L, output(helper, held).getStackSize(), "The amount");

        mark(gui, 0, GTUtility.getFluidDisplayStack(new FluidStack(FluidRegistry.LAVA, 144), true));
        IAEStack<?> lava = output(helper, held);
        helper.assertTrue(
            lava instanceof IAEFluidStack fluid && fluid.getFluid() == FluidRegistry.LAVA && lava.getStackSize() == 5_000_000_000L,
            "A fluid's display item should stand for the fluid, found " + lava);
        helper.assertTrue(gui.container.canInteractWith(gui.player), "The GUI should stay open");
        mark(gui, 0, null);
        helper.assertNull(gui.slot(0).getStack(), "A click with nothing should remove the mark");
        mark(gui, 0, STONE);

        ItemStack other = DIRT.copy();
        gui.player.inventory.setInventorySlotContents(gui.player.inventory.currentItem, other);
        helper.assertFalse(gui.container.canInteractWith(gui.player), "The GUI should close without its pattern");
        mark(gui, 0, LOG);
        gui.send(gui.value("amount", 0), ValueSyncHandler.SYNC_VALUE, packet -> packet.writeLong(3));
        helper.assertFalse(other.hasTagCompound(), "Another item should not be written to");
        helper.assertEquals(ae(STONE, 1), output(helper, held), "The pattern should be left alone");
        helper.assertEquals(5_000_000_000L, output(helper, held).getStackSize(), "The amount in the pattern");
        helper.succeed();
    }

    private static IAEStack<?> output(GameTestHelper helper, ItemStack pattern) {
        ICraftingPatternDetails details = ((ItemEmitterPattern) pattern.getItem()).getPatternForItem(pattern, helper.getWorld());
        helper.assertNotNull(details, "The pattern should have an output");
        return details.getCondensedAEOutputs()[0];
    }

    /** Clicks a phantom slot with something on the cursor, which stays there. */
    private static void mark(ServerGui gui, int slot, ItemStack cursor) {
        gui.player.inventory.setItemStack(cursor == null ? null : cursor.copy());
        gui.send(
            gui.all(PhantomItemSlot.class)
                .get(slot)
                .getSyncHandler(),
            PhantomItemSlotSH.SYNC_CLICK,
            0);
        gui.container.detectAndSendChanges();
    }

    private static void markFluid(ServerGui gui, int slot, ItemStack cursor) {
        gui.player.inventory.setItemStack(cursor);
        gui.send(
            gui.all(FluidSlot.class)
                .get(slot)
                .getSyncHandler(),
            FluidSlotSyncHandler.SYNC_CLICK,
            0);
        gui.container.detectAndSendChanges();
    }

    private static void number(ServerGui gui, String name, int id, int value) {
        gui.send(gui.value(name, id), ValueSyncHandler.SYNC_VALUE, packet -> packet.writeVarIntToBuffer(value));
    }

    private static void toggle(ServerGui gui, String name, boolean on) {
        gui.send(gui.handler(name), ValueSyncHandler.SYNC_VALUE, packet -> packet.writeBoolean(on));
    }

    private static void text(ServerGui gui, String name, String value) {
        gui.send(gui.handler(name), ValueSyncHandler.SYNC_VALUE, packet -> ByteBufUtils.writeUTF8String(packet, value));
    }

    private static TileEntity place(GameTestHelper helper, Block block, int meta) {
        return place(helper, BLOCK, block, meta);
    }

    private static TileEntity place(GameTestHelper helper, TestPos pos, Block block, int meta) {
        TestPos abs = helper.absolute(pos);
        helper.getWorld()
            .setBlockToAir(abs.x(), abs.y(), abs.z());
        helper.getWorld()
            .setBlock(abs.x(), abs.y(), abs.z(), block, meta, 3);
        return helper.getWorld()
            .getTileEntity(abs.x(), abs.y(), abs.z());
    }

    /** A cable with a part on its upper side. */
    private static TileEntity part(GameTestHelper helper, ItemStack part) {
        return cable(helper, BLOCK, SIDE, part);
    }

    private static TileEntity cable(GameTestHelper helper, TestPos pos, ForgeDirection side, ItemStack part) {
        TileEntity cable = place(
            helper,
            pos,
            AEApi.instance()
                .definitions()
                .blocks()
                .multiPart()
                .maybeBlock()
                .get(),
            0);
        ItemStack glass = AEApi.instance()
            .definitions()
            .parts()
            .cableGlass()
            .stack(AEColor.Transparent, 1);
        ((IPartHost) cable).addPart(glass, ForgeDirection.UNKNOWN, null);
        helper.assertEquals(side, ((IPartHost) cable).addPart(part, side, null), "The part should be placed");
        return cable;
    }

    private static NBTTagCompound save(TileEntity tile) {
        NBTTagCompound saved = new NBTTagCompound();
        tile.writeToNBT(saved);
        return saved;
    }

    private static ItemStack stack(NBTTagCompound saved, String key) {
        return ItemStack.loadItemStackFromNBT(saved.getCompoundTag(key));
    }

    private static TileEntity reload(TileEntity tile) {
        TileEntity loaded = TileEntity.createAndLoadEntity(save(tile));
        loaded.setWorldObj(tile.getWorldObj());
        return loaded;
    }

    private static TileEntity reloadPart(GameTestHelper helper) {
        TestPos abs = helper.absolute(BLOCK);
        return reload(
            helper.getWorld()
                .getTileEntity(abs.x(), abs.y(), abs.z()));
    }

    private static ItemStack sized(ItemStack stack, int size) {
        return ChancePatternTests.sized(stack, size);
    }

    private static ItemStack card(IItemDefinition card, int amount) {
        return card.maybeStack(amount)
            .get();
    }

    private static int count(ServerGui gui, ItemStack item) {
        int count = 0;
        for (ItemStack stack : gui.player.inventory.mainInventory)
            if (stack != null && stack.isItemEqual(item) && ItemStack.areItemStackTagsEqual(stack, item)) count += stack.stackSize;
        return count;
    }

    /** A network of its own that sees the block's through a storage bus. */
    private static void otherNetwork(GameTestHelper helper, ItemStack bus) {
        cable(helper, OTHER_CABLE, ForgeDirection.WEST, bus);
        place(helper, OTHER_CONTROLLER, Block.getBlockFromName("appliedenergistics2:tile.BlockCreativeEnergyController"), 1);
    }

    /** What terminals of the other network show. */
    private static void assertSeen(GameTestHelper helper, boolean fluids, String what, String... expected) {
        TestPos abs = helper.absolute(OTHER_CONTROLLER);
        IStorageGrid storage = ((IGridHost) helper.getWorld()
            .getTileEntity(abs.x(), abs.y(), abs.z())).getGridNode(ForgeDirection.UNKNOWN)
                .getGrid()
                .getCache(IStorageGrid.class);
        Set<String> seen = new TreeSet<>();
        if (fluids) for (IAEFluidStack fluid : storage.getFluidInventory()
            .getStorageList())
            seen.add(
                fluid.getFluid()
                    .getName());
        else for (IAEItemStack item : storage.getItemInventory()
            .getStorageList())
            seen.add(
                item.getItemStack()
                    .getUnlocalizedName());
        helper.assertEquals(new TreeSet<>(Arrays.asList(expected)), seen, what + ", the other network sees");
    }

    @SuppressWarnings("unchecked")
    private static ItemStack itemCell(GameTestHelper helper) {
        ItemStack cell = AEApi.instance()
            .definitions()
            .items()
            .cell64k()
            .maybeStack(1)
            .get();
        IMEInventoryHandler<IAEItemStack> inventory = AEApi.instance()
            .registries()
            .cell()
            .getHandler(cell)
            .getCellInventory(cell, null, ITEM_STACK_TYPE);
        for (ItemStack item : new ItemStack[] { STONE, DIRT, LOG })
            helper.assertNull(inventory.injectItems(ae(item, 64), Actionable.MODULATE, SOURCE), "The cell should take the items");
        return cell;
    }

    @SuppressWarnings("unchecked")
    private static ItemStack fluidCell(GameTestHelper helper, Fluid fluid) {
        ItemStack cell = new ItemStack(ItemAndBlockHolder.CELL64K);
        IMEInventoryHandler<IAEFluidStack> inventory = AEApi.instance()
            .registries()
            .cell()
            .getHandler(cell)
            .getCellInventory(cell, null, FLUID_STACK_TYPE);
        helper.assertNull(
            inventory.injectItems(AEFluidStack.create(new FluidStack(fluid, 1000)), Actionable.MODULATE, SOURCE),
            "The cell should take the fluid");
        return cell;
    }
}
