package reobf.proghatches.ae;

import java.lang.reflect.Field;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.cleanroommc.modularui.api.UpOrDown;
import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.DynamicDrawable;
import com.cleanroommc.modularui.drawable.ItemDrawable;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.item.ItemStackHandler;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.InteractionSyncHandler;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.PhantomItemSlot;

import com.google.common.collect.ImmutableSet;

import appeng.api.config.Actionable;
import appeng.api.implementations.ICraftingPatternItem;
import appeng.api.networking.GridFlags;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.security.MachineSource;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.util.AECableType;
import appeng.api.util.DimensionalCoord;
import appeng.core.Api;
import appeng.crafting.CraftingLink;
import appeng.crafting.CraftingLinkNexus;
import appeng.me.GridAccessException;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.me.helpers.AENetworkProxy;
import appeng.me.helpers.IGridProxyable;
import gregtech.api.modularui2.GTGuiTextures;
import mcp.mobius.waila.api.IWailaConfigHandler;
import mcp.mobius.waila.api.IWailaDataAccessor;
import mcp.mobius.waila.api.IWailaDataProvider;
import reobf.proghatches.gt.metatileentity.util.ClearableMarkSlotSH;
import reobf.proghatches.main.MyMod;
import reobf.proghatches.util.IPHGuiHolder;
import reobf.proghatches.util.PHGuis;
import reobf.proghatches.util.ProghatchesUtil;

public class TileCyclicPatternSubmitter extends TileEntity
    implements IGridProxyable, ICraftingRequester, IPHGuiHolder<PosGuiData> {

    public static final int ALL = 0;
    public static final int DIM = 1;
    public static final int OWNER = 2;
    int SLOT_SIZE = 32;
    ItemStack[] inv = new ItemStack[SLOT_SIZE];
    /**
     *
     */
    public static IWailaDataProvider provider = new IWailaDataProvider() {

        @Override
        public ItemStack getWailaStack(IWailaDataAccessor accessor, IWailaConfigHandler config) {

            return null;
        }

        @Override
        public List<String> getWailaHead(ItemStack itemStack, List<String> currenttip, IWailaDataAccessor accessor,
            IWailaConfigHandler config) {

            return currenttip;
        }

        @Override
        public List<String> getWailaBody(ItemStack itemStack, List<String> currenttip, IWailaDataAccessor accessor,
            IWailaConfigHandler config) {

            return currenttip;
        }

        @Override
        public List<String> getWailaTail(ItemStack itemStack, List<String> currenttip, IWailaDataAccessor accessor,
            IWailaConfigHandler config) {

            return currenttip;
        }

        @Override
        public NBTTagCompound getNBTData(EntityPlayerMP player, TileEntity t, NBTTagCompound tag, World world, int x,
            int y, int z) {
            /*
             * TileCyclicPatternSubmitter te=(TileCyclicPatternSubmitter) t;
             * tag.setBoolean("", te.task==null);
             */

            return tag;
        }
    };

    @Override
    public IGridNode getGridNode(ForgeDirection dir) {

        return createProxy().getNode();
    }

    @Override
    public AECableType getCableConnectionType(ForgeDirection dir) {

        return AECableType.SMART;
    }

    @Override
    public void securityBreak() {

    }

    @Override
    public AENetworkProxy getProxy() {

        return createProxy();
    }

    AENetworkProxy proxy;

    protected AENetworkProxy createProxy() {
        if (proxy != null) return proxy;

        proxy = new AENetworkProxy(this, "proxy", new ItemStack(MyMod.alert), true);

        proxy.setFlags(GridFlags.REQUIRE_CHANNEL);
        proxy.setValidSides(EnumSet.range(ForgeDirection.DOWN, ForgeDirection.EAST));
        return proxy;
    }

    @Override
    public DimensionalCoord getLocation() {

        return new DimensionalCoord(this);
    }

    @Override
    public void gridChanged() {

    }

    UUID owner;

    public void mark(EntityPlayer placer) {
        createProxy().setOwner((EntityPlayer) placer);
        owner = placer.getUniqueID();
    }

    boolean danglingLink;

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        // mode=compound.getInteger("m");
        owner = ProghatchesUtil.deser(compound, "OWNER_UUID");
        if (owner.getLeastSignificantBits() == 0 && owner.getMostSignificantBits() == 0) owner = null;
        createProxy().readFromNBT(compound);

        NBTTagCompound tag = compound.getCompoundTag("link");

        if (tag.hasNoTags() == false) {
            tag.setBoolean("req", true);
            last = new CraftingLink(tag, this);
            danglingLink = true;
        }
        for (int i = 0; i < inv.length; ++i) if (compound.hasKey("inv" + i))
            inv[i] = ItemStack.loadItemStackFromNBT((NBTTagCompound) compound.getTag("inv" + i));
        else inv[i] = null;
        asManyAsPossible = compound.getBoolean("asManyAsPossible");
        submitfail = compound.getBoolean("submitfail");
        index = compound.getInteger("index");
        abortingMode = compound.getBoolean("abortingMode");
        on = compound.getBoolean("on");
        lastredstone = compound.getBoolean("lastredstone");
        forceForward = compound.getBoolean("forceForward");
        skipIfFail = compound.getBoolean("skipIfFail");
        rsmode = compound.getInteger("rsmode");
        upgrade[0] = ItemStack.loadItemStackFromNBT(compound.getCompoundTag("upgrade"));

        super.readFromNBT(compound);
    }

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        // compound.setInteger("m", mode);
        if (owner != null) ProghatchesUtil.ser(compound, owner, "OWNER_UUID");
        createProxy().writeToNBT(compound);

        if (last != null) {
            NBTTagCompound tag = new NBTTagCompound();
            last.writeToNBT(tag);
            compound.setTag("link", tag);
        }
        for (int i = 0; i < inv.length; ++i)
            if (inv[i] != null) compound.setTag("inv" + i, inv[i].writeToNBT(new NBTTagCompound()));
        compound.setInteger("index", index);
        compound.setBoolean("abortingMode", abortingMode);
        compound.setBoolean("on", on);
        compound.setBoolean("asManyAsPossible", asManyAsPossible);
        compound.setBoolean("submitfail", submitfail);
        compound.setBoolean("lastredstone", lastredstone);
        compound.setBoolean("forceForward", forceForward);
        compound.setBoolean("skipIfFail", skipIfFail);
        compound.setInteger("rsmode", rsmode);
        if (upgrade[0] != null) compound.setTag("upgrade", upgrade[0].writeToNBT(new NBTTagCompound()));

        super.writeToNBT(compound);
    }

    MachineSource source = new MachineSource(this);

    ICraftingLink last;
    boolean abortingMode;
    boolean submitfail;

    int state;

    public int state() {
        if (submitfail) return 1;
        if (last != null && (!last.isCanceled()) && (!last.isDone())) return 2;
        return 0;
    }

    boolean asManyAsPossible;
    boolean skipIfFail;
    private boolean forceForward;
    int cd;
    int cdmax;

    @Override
    public void updateEntity() {
        ticksSinceLoaded++;
        cd++;
        if (upgrade[0] == null) rsmode = 0;
        boolean red = this.worldObj.isBlockIndirectlyGettingPowered(this.xCoord, this.yCoord, this.zCoord);
        boolean should = shouldProceed(red, lastredstone);
        lastredstone = red;
        if (!should) {
            return;
        }

        super.updateEntity();
        if (!getProxy().isReady()) getProxy().onReady();

        if (!getWorldObj().isRemote && ticksSinceLoaded % 20 == 12) {

            int old = this.worldObj.getBlockMetadata(this.xCoord, this.yCoord, this.zCoord);
            this.worldObj.setBlockMetadataWithNotify(
                this.xCoord,
                this.yCoord,
                this.zCoord,
                ((this.getProxy()
                    .isActive()
                    && this.getProxy()
                        .isPowered()) ? 0b1000 : 0)
                    | (old & 0b111),
                6);

        }

        if (!getWorldObj().isRemote && (ticksSinceLoaded % 20 == 2)
            && on
            && (this.getProxy()
                .isActive()
                && this.getProxy()
                    .isPowered()))
            end: try {
                CraftingCPUCluster cpu = null;

                if (last != null) {
                    if (last.isDone() || last.isCanceled()) {
                        last = null;
                        index = (index + 1);
                        index = index % SLOT_SIZE;
                        updateComparator();
                    } else {
                        cpu = getCpu(last);
                    }
                }
                if (last == null) {
                    int i = 0;
                    if (forceForward) {
                        i++;
                        index++;
                        forceForward = false;
                    }
                    while (inv[index] == null && i < SLOT_SIZE) {
                        i++;
                        index = (index + 1) % SLOT_SIZE;
                    }

                    ICraftingPatternDetails pat = null;
                    if (inv[index] != null && inv[index].getItem() instanceof ICraftingPatternItem) {
                        pat = ((ICraftingPatternItem) inv[index].getItem()).getPatternForItem(inv[index], worldObj);
                    }

                    if (pat == null) break end;
                    PatternCraftingJob job = new PatternCraftingJob(pat, getProxy().getStorage());

                    int howmany;
                    if ((howmany = job.canBeDone(getProxy(), source)) > 0) {
                        if (asManyAsPossible) {
                            job.times = howmany;
                        }
                        last = getProxy().getCrafting()
                            .submitJob(job, this, null, false, source);

                    }
                    submitfail = last == null;
                    if (skipIfFail) forceForward = submitfail;
                } else {

                    if (abortingMode) {
                        if (last.isDone() == false) {
                            if (cpu != null) {
                                try {
                                    Map c = (Map) task.get(cpu);
                                    if (c.isEmpty()) {
                                        cpu.cancel();
                                        // last.cancel();

                                    }
                                } catch (Exception e) {
                                    e.printStackTrace();
                                }

                            }
                        }
                    }
                }

            } catch (GridAccessException e) {

                e.printStackTrace();
            } ;

    }

    private void updateComparator() {
        this.getWorldObj()
            .notifyBlocksOfNeighborChange(this.xCoord, this.yCoord, this.zCoord, this.getBlockType());

    }

    Field task;
    {

        try {
            task = CraftingCPUCluster.class.getDeclaredField("tasks");
            task.setAccessible(true);
        } catch (Exception e) {

            e.printStackTrace();
        }

    }
    static Field nexus;
    static Field cpuside;
    static Field cpu;
    static {
        try {
            nexus = CraftingLink.class.getDeclaredField("tie");
            nexus.setAccessible(true);
            cpuside = CraftingLinkNexus.class.getDeclaredField("cpu");
            cpuside.setAccessible(true);
            cpu = CraftingLink.class.getDeclaredField("cpu");
            cpu.setAccessible(true);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    static boolean broken;

    public CraftingCPUCluster getCpu(ICraftingLink cid) {
        try {
            end: if (broken == false) try {
                CraftingLinkNexus nex = (CraftingLinkNexus) nexus.get(cid);
                if (nex == null) break end;
                ICraftingLink other = (ICraftingLink) cpuside.get(nex);
                if (other == null) break end;
                ICraftingCPU ret = (ICraftingCPU) cpu.get(other);
                if (ret instanceof CraftingCPUCluster) {
                    return (CraftingCPUCluster) ret;
                }
            } catch (Exception e) {
                broken = true;
                e.printStackTrace();
            }

            CraftingCPUCluster found = null;
            if (found == null) {
                found = (CraftingCPUCluster) getProxy().getCrafting()
                    .getCpus()
                    .stream()
                    .filter(s -> {
                        if (s instanceof CraftingCPUCluster) {
                            CraftingCPUCluster c = (CraftingCPUCluster) s;
                            boolean b = c.isBusy();
                            if (b) {

                                if (Objects.equals(
                                    c.getLastCraftingLink()
                                        .getCraftingID(),
                                    (cid).getCraftingID())) {
                                    // last=c.getLastCraftingLink();

                                    return true;
                                }

                            }

                        }
                        return false;
                    })
                    .findFirst()
                    .orElse(null);
            }

            return found;
        } catch (GridAccessException e) {

            e.printStackTrace();
        }
        return null;

    }

    public CraftingCPUCluster getCpu(String cid) {
        try {
            return (CraftingCPUCluster) getProxy().getCrafting()
                .getCpus()
                .stream()
                .filter(s -> {
                    if (s instanceof CraftingCPUCluster) {
                        CraftingCPUCluster c = (CraftingCPUCluster) s;
                        if (c.isBusy()) {
                            if (c.getLastCraftingLink()
                                .getCraftingID()
                                .equals(cid)) {
                                return true;

                            }
                        }

                    }
                    return false;
                })
                .findFirst()
                .orElse(null);
        } catch (GridAccessException e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
        }
        return null;

    }

    public void onChunkUnload() {

        this.getProxy()
            .onChunkUnload();
        super.onChunkUnload();
    }

    public void invalidate() {

        this.getProxy()
            .invalidate();
        super.invalidate();
    }

    @Override
    public void validate() {
        this.getProxy()
            .validate();
        super.validate();
    }

    int ticksSinceLoaded;

    @Override
    public IGridNode getActionableNode() {

        return getProxy().getNode();
    }

    @Override
    public ImmutableSet<ICraftingLink> getRequestedJobs() {

        return last == null ? ImmutableSet.of() : ImmutableSet.of(last);
    }

    @Override
    public IAEItemStack injectCraftedItems(ICraftingLink link, IAEItemStack items, Actionable mode) {

        return items;
    }

    /** New-signature overload actually called by CraftingLink; default would silently void products (see #319). */
    @Override
    public appeng.api.storage.data.IAEStack<?> injectCraftedItems(ICraftingLink link,
        appeng.api.storage.data.IAEStack<?> items, Actionable mode) {

        return items;
    }

    @Override
    public void jobStateChange(ICraftingLink link) {
        /*
         * if(last==link){
         * last=null;
         * }
         */

    }

    int index = 0;

    int rsmode;
    ItemStack upgrade[] = new ItemStack[1];

    @Override
    public ModularPanel buildUI(PosGuiData data, PanelSyncManager syncManager, UISettings settings) {
        IntSyncValue state = new IntSyncValue(this::state), selected = new IntSyncValue(() -> index);
        IntSyncValue redstone = new IntSyncValue(() -> rsmode, v -> rsmode = v);
        BooleanSyncValue running = new BooleanSyncValue(() -> on);
        BooleanSyncValue abort = new BooleanSyncValue(() -> abortingMode, v -> abortingMode = v);
        BooleanSyncValue many = new BooleanSyncValue(() -> asManyAsPossible, v -> asManyAsPossible = v);
        BooleanSyncValue skip = new BooleanSyncValue(() -> skipIfFail, v -> skipIfFail = v);
        InteractionSyncHandler power = new InteractionSyncHandler().setOnMousePressed(mouse -> {
            if (syncManager.isClient()) return;
            if (mouse.mouseButton == 0) on = !on;
            if (mouse.mouseButton == 1) {
                on = false;
                last = null;
                index = (index + 1) % SLOT_SIZE;
                updateComparator();
            }
        });
        syncManager.syncValue("state", state)
            .syncValue("index", selected)
            .syncValue("redstone", redstone)
            .syncValue("on", running)
            .syncValue("power", power)
            .syncValue("abort", abort)
            .syncValue("many", many)
            .syncValue("skip", skip)
            .addCloseListener(player -> markDirty());

        ModularPanel panel = PHGuis.panel("cyclic_pattern_submitter", IKey.lang("tile.proghatch.submitter.name"), 94);
        PHGuis.label(panel, 7, 18, IKey.lang(() -> "proghatches.submitter.state." + state.getIntValue()));
        panel.child(
            new ItemSlot().slot(new ModularSlot(new ItemStackHandler(upgrade) {

                @Override
                public int getSlotLimit(int slot) {
                    return 1;
                }
            }, 0).filter(
                stack -> Api.INSTANCE.definitions()
                    .materials()
                    .cardRedstone()
                    .isSameAs(stack))
                .singletonSlotGroup())
                .tooltip(t -> t.addLine(IKey.lang("proghatches.amountmaintainer.rscard")))
                .pos(105, 18));
        panel.child(
            PHGuis.choice(
                redstone,
                mode -> "proghatches.amountmaintainer.rscard.mode." + mode,
                new ItemDrawable(new ItemStack(Items.redstone)),
                new ItemDrawable(new ItemStack(Items.gunpowder)),
                GTGuiTextures.OVERLAY_BUTTON_REDSTONE_ON,
                GTGuiTextures.OVERLAY_BUTTON_REDSTONE_OFF)
                .setEnabledIf(w -> upgrade[0] != null)
                .pos(125, 18));
        panel.child(
            new ButtonWidget<>().syncHandler(power)
                .overlay(
                    new DynamicDrawable(
                        () -> running.getBoolValue() ? GTGuiTextures.OVERLAY_BUTTON_POWER_SWITCH_ON
                            : GTGuiTextures.OVERLAY_BUTTON_POWER_SWITCH_OFF))
                .tooltip(
                    t -> t.addLine(IKey.lang("proghatches.submitter.power.0"))
                        .addLine(IKey.lang("proghatches.submitter.power.1")))
                .pos(151, 18)
                .size(18, 18));

        ItemStackHandler patterns = new ItemStackHandler(inv) {

            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }
        };
        for (int slot = 0; slot < inv.length; slot++) {
            final int i = slot;
            panel.child(new PhantomItemSlot() {

                @Override
                public boolean onMouseScroll(UpOrDown direction, int amount) {
                    return false;
                }
            }.syncHandler(
                new ClearableMarkSlotSH(
                    new ModularSlot(patterns, i).filter(stack -> stack.getItem() instanceof ICraftingPatternItem)))
                .backgroundOverlay(GTGuiTextures.OVERLAY_SLOT_PATTERN_ME)
                .overlay(
                    new DynamicDrawable(
                        () -> selected.getIntValue() == i ? GTGuiTextures.SLOT_OUTLINE_GREEN : IDrawable.EMPTY))
                .pos(7 + i % 8 * 18, 40 + i / 8 * 18));
        }

        panel.child(
            PHGuis.check(abort, "proghatches.submitter.mode.0", "proghatches.submitter.mode.1")
                .pos(151, 40));
        panel.child(
            PHGuis.check(many, "proghatches.submitter.number.mode.0", "proghatches.submitter.number.mode.1")
                .pos(151, 58));
        panel.child(
            PHGuis.check(skip, "proghatches.submitter.skip.mode.0", "proghatches.submitter.skip.mode.1")
                .pos(151, 76));
        return panel;
    }

    boolean on = true;

    boolean lastredstone;

    public boolean shouldProceed(boolean red, boolean lastredstone) {
        switch (rsmode) {
            case 0:
                return true;
            case 1:
                return false;
            case 2:
                return red;
            case 3:
                return !red;
            case 4:
                return red && (!lastredstone);
            case 5:
                return (!red) && lastredstone;

        }

        return true;
    }

}
