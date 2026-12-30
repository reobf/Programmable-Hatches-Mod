package reobf.proghatches.ae;

import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.utils.item.ItemStackHandler;
import com.cleanroommc.modularui.value.sync.FluidSlotSyncHandler;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.slot.FluidSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.PhantomItemSlot;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.config.FuzzyMode;
import appeng.api.config.Settings;
import appeng.api.implementations.tiles.ITileStorageMonitorable;
import appeng.api.networking.GridFlags;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.security.IActionHost;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.IMEMonitorHandlerReceiver;
import appeng.api.storage.IStorageMonitorable;
import appeng.api.storage.StorageChannel;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import appeng.api.storage.data.IAEStackType;
import appeng.api.storage.data.IItemList;
import appeng.api.util.AECableType;
import appeng.api.util.DimensionalCoord;
import appeng.api.util.IConfigManager;
import appeng.me.GridAccessException;
import appeng.me.helpers.AENetworkProxy;
import appeng.me.helpers.IGridProxyable;
import appeng.me.storage.MEMonitorPassThrough;
import appeng.me.storage.NullInventory;
import appeng.util.item.AEFluidStackType;
import appeng.util.item.AEItemStackType;
import appeng.util.prioitylist.OreFilteredList;
import gregtech.api.modularui2.GTGuiTextures;
import reobf.proghatches.gt.metatileentity.util.ClearableMarkSlotSH;
import reobf.proghatches.gt.metatileentity.util.MappingFluidTank;
import reobf.proghatches.main.MyMod;
import reobf.proghatches.util.IPHGuiHolder;
import reobf.proghatches.util.PHGuis;

public class TileStorageProxy extends TileEntity
    implements IGridProxyable, IActionHost, IStorageMonitorable, ITileStorageMonitorable, IPHGuiHolder<PosGuiData>
// ,IConfigurableObject
{

    boolean fluid;
    public AENetworkProxy gridProxy;

    @Override
    public IGridNode getGridNode(ForgeDirection dir) {

        return getProxy().getNode();
    }

    @Override
    public AECableType getCableConnectionType(ForgeDirection dir) {

        return AECableType.SMART;
    }

    @Override
    public void securityBreak() {

    }

    @Override
    public IMEMonitor<IAEItemStack> getItemInventory() {

        return items;
    }

    @Override
    public IMEMonitor<IAEFluidStack> getFluidInventory() {

        return fluids;
    }

    private final MEMonitorPassThrough<IAEItemStack> items = new MEMonitorPassThrough<IAEItemStack>(
        new NullInventory<IAEItemStack>(),
       AEItemStackType.ITEM_STACK_TYPE) {

    };
    private final MEMonitorPassThrough<IAEFluidStack> fluids = new MEMonitorPassThrough<IAEFluidStack>(
        new NullInventory<IAEFluidStack>(),
        AEFluidStackType.FLUID_STACK_TYPE) {

    };
    private boolean init;

    @Override
    public IGridNode getActionableNode() {

        return getProxy().getNode();
    }

    @Override
    public AENetworkProxy getProxy() {
        if (gridProxy == null) {
            gridProxy = new AENetworkProxy(this, "proxy", new ItemStack(MyMod.iohub, 1), true);
            gridProxy.setFlags(GridFlags.REQUIRE_CHANNEL);
            gridProxy.setValidSides(EnumSet.range(ForgeDirection.DOWN, ForgeDirection.EAST));

        }

        return this.gridProxy;
    }

    @Override
    public DimensionalCoord getLocation() {

        return new DimensionalCoord(this);
    }

    ItemStack[] is = new ItemStack[36];

    int fuzzmode = 1;
    // 0 disabled
    // 1 strict
    // 4 ignore nbt
    // 3 oredict
    // 2 passthrough
    String dict = "";
    FluidStack[] fs = new FluidStack[36];
    public boolean noAdvConfig;
    public boolean isProxyExternal;

    /**
     * What the marks and the mode let pass at this moment. The other network is told what a change of them brings and
     * takes, which {@link #gridChanged()} finds by comparing the old filter with the new one.
     */
    private Predicate<IAEItemStack> itemFilter() {
        if (fluid || fuzzmode == 0) return s -> false;
        if (fuzzmode == 2) return s -> s != null;
        if (fuzzmode == OREDICT) {
            Predicate<IAEItemStack> ores = OreFilteredList.makeFilter(dict);
            return s -> s != null && ores != null && ores.test(s);
        }
        boolean strict = fuzzmode == 1;
        ItemStack[] marks = is.clone();
        return s -> {
            if (s == null) return false;
            for (ItemStack mark : marks) if (mark != null && (strict ? s.isSameType(mark)
                : s.getItem() == mark.getItem() && s.getItemDamage() == mark.getItemDamage())) return true;
            return false;
        };
    }

    private Predicate<IAEFluidStack> fluidFilter() {
        if (!fluid) return s -> false;
        FluidStack[] marks = fs.clone();
        return s -> {
            if (s == null) return false;
            for (FluidStack mark : marks) if (mark != null && s.getFluid() == mark.getFluid()) return true;
            return false;
        };
    }

    @Override
    public void gridChanged() {
        Predicate<IAEItemStack> shownItems = itemFilter();
        Predicate<IAEFluidStack> shownFluids = fluidFilter();
        try {

            IMEMonitor<IAEItemStack> items = this.gridProxy.getStorage()
                .getItemInventory();
            IMEMonitor<IAEItemStack> wrappeditem = new IMEMonitor<IAEItemStack>() {

                @Override
                public AccessRestriction getAccess() {

                    return items.getAccess();
                }

                @Override
                public boolean isPrioritized(IAEItemStack input) {

                    return items.isPrioritized(input);
                }

                @Override
                public boolean canAccept(IAEItemStack input) {

                    return items.canAccept(input);
                }

                @Override
                public int getPriority() {

                    return items.getPriority();
                }

                @Override
                public int getSlot() {

                    return items.getSlot();
                }

                @Override
                public boolean validForPass(int i) {

                    return items.validForPass(i);
                }

                @Override
                public IAEItemStack injectItems(IAEItemStack input, Actionable type, BaseActionSource src) {

                    return items.injectItems(input, type, src);
                }

                @Override
                public IAEItemStack extractItems(IAEItemStack request, Actionable mode, BaseActionSource src) {
                    if (!shownItems.test(request)) return null;
                    return items.extractItems(request, mode, src);
                }

                @Override
                public StorageChannel getChannel() {

                    return items.getChannel();
                }

                @Override
                public void addListener(IMEMonitorHandlerReceiver l, Object verificationToken) {
                    items.addListener(l, verificationToken);

                }

                @Override
                public void removeListener(IMEMonitorHandlerReceiver l) {
                    items.removeListener(l);

                }

                /** A network that another one asks returns a list of its own and leaves the given one empty. */
                @SuppressWarnings({ "deprecation", "rawtypes", "unchecked" })
                @Override
                public IItemList<IAEItemStack> getAvailableItems(IItemList out) {
                    for (IAEItemStack stack : items.getAvailableItems(AEItemStackType.ITEM_STACK_TYPE.createPrimitiveList()))
                        if (shownItems.test(stack)) out.add(stack);
                    return out;
                }

                @SuppressWarnings("unchecked")
				@Override
                public IItemList<IAEItemStack> getStorageList() {
                    @SuppressWarnings("rawtypes")
					IItemList ls = items.getStorageList();
                    return new IItemList() {

                        @Override
                        public void add(IAEStack option) {
                            ls.add(option);

                        }

                        @Override
                        public IAEItemStack findPrecise(IAEStack i) {
                            IAEItemStack ret = (IAEItemStack) ls.findPrecise(i);
                            if (!shownItems.test(ret)) return null;
                            return ret;
                        }

                        @Override
                        public Collection<IAEItemStack> findFuzzy(IAEStack input, FuzzyMode fuzzy) {

                            Collection<IAEItemStack> ret = ls.findFuzzy(input, fuzzy);
                            ret.removeIf(shownItems.negate());
                            return ret;
                        }

                        @Override
                        public boolean isEmpty() {

                            return ls.isEmpty();
                        }

                        @Override
                        public void addStorage(IAEStack option) {
                            ls.addStorage(option);

                        }

                        @Override
                        public void addCrafting(IAEStack option) {
                            ls.addCrafting(option);

                        }

                        @Override
                        public void addRequestable(IAEStack option) {
                            ls.addRequestable(option);

                        }

                        @Override
                        public IAEItemStack getFirstItem() {
                            Iterator<IAEItemStack> itr = iterator();
                            IAEItemStack ret;
                            for (; itr.hasNext();) {
                                ret = itr.next();
                                if (shownItems.test(ret)) return ret;
                            }
                            return null;
                        }

                        @Override
                        public int size() {

                            return ls.size();
                        }

                        @Override
                        public Iterator<IAEItemStack> iterator() {
                            Iterator<IAEItemStack> itr = ls.iterator();

                            return new Iterator<IAEItemStack>() {

                                IAEItemStack peek;
                                boolean peekvalid;
                                boolean done;

                                @Override
                                public IAEItemStack next() {
                                    if (done) throw new NoSuchElementException();
                                    if (peekvalid) {
                                        peekvalid = false;
                                        return peek;
                                    }
                                    if (find() == false) throw new NoSuchElementException();
                                    return peek;
                                }

                                @Override
                                public boolean hasNext() {
                                    if (done) return false;
                                    if (peekvalid) {
                                        return true;
                                    }
                                    if (find() == false) return false;
                                    peekvalid = true;
                                    return true;
                                }

                                public boolean find() {
                                    while (itr.hasNext()) {
                                        peek = itr.next();
                                        if (shownItems.test(peek)) {
                                            return true;
                                        }
                                    }
                                    done = true;
                                    return false;
                                }

                            };
                        }

                        @Override
                        public void resetStatus() {
                            ls.resetStatus();

                        }

						@Override
						public AEItemStackType getStackType() {
						
							return AEItemStackType.ITEM_STACK_TYPE;
						}
                    };
                }

            };

            this.items.setInternal(wrappeditem);

            IMEMonitor<IAEFluidStack> fluids = this.gridProxy.getStorage()
                .getFluidInventory();
            IMEMonitor<IAEFluidStack> wrappedfluid = new IMEMonitor<IAEFluidStack>() {

                @Override
                public AccessRestriction getAccess() {

                    return fluids.getAccess();
                }

                @Override
                public boolean isPrioritized(IAEFluidStack input) {

                    return fluids.isPrioritized(input);
                }

                @Override
                public boolean canAccept(IAEFluidStack input) {

                    return fluids.canAccept(input);
                }

                @Override
                public int getPriority() {

                    return fluids.getPriority();
                }

                @Override
                public int getSlot() {

                    return fluids.getSlot();
                }

                @Override
                public boolean validForPass(int i) {

                    return fluids.validForPass(i);
                }

                @Override
                public IAEFluidStack injectItems(IAEFluidStack input, Actionable type, BaseActionSource src) {

                    return fluids.injectItems(input, type, src);
                }

                @Override
                public IAEFluidStack extractItems(IAEFluidStack request, Actionable mode, BaseActionSource src) {
                    if (!shownFluids.test(request)) return null;
                    return fluids.extractItems(request, mode, src);
                }

                @Override
                public StorageChannel getChannel() {

                    return fluids.getChannel();
                }

                @Override
                public void addListener(IMEMonitorHandlerReceiver l, Object verificationToken) {
                    fluids.addListener(l, verificationToken);

                }

                @Override
                public void removeListener(IMEMonitorHandlerReceiver l) {
                    fluids.removeListener(l);

                }

                /** A network that another one asks returns a list of its own and leaves the given one empty. */
                @SuppressWarnings({ "deprecation", "rawtypes", "unchecked" })
                @Override
                public IItemList<IAEFluidStack> getAvailableItems(IItemList out) {
                    for (IAEFluidStack stack : fluids.getAvailableItems(AEFluidStackType.FLUID_STACK_TYPE.createPrimitiveList()))
                        if (shownFluids.test(stack)) out.add(stack);
                    return out;
                }

                @SuppressWarnings("unchecked")
				@Override
                public IItemList<IAEFluidStack> getStorageList() {
                    IItemList ls = fluids.getStorageList();
                    return new IItemList() {

                        @Override
                        public void add(IAEStack option) {
                            ls.add(option);

                        }

                        @Override
                        public IAEFluidStack findPrecise(IAEStack i) {
                            IAEFluidStack ret = (IAEFluidStack) ls.findPrecise((IAEFluidStack) i);
                            if (!shownFluids.test(ret)) return null;
                            return ret;
                        }

                        @Override
                        public Collection<IAEFluidStack> findFuzzy(IAEStack input, FuzzyMode fuzzy) {

                            Collection<IAEFluidStack> ret = ls.findFuzzy(input, fuzzy);
                            ret.removeIf(shownFluids.negate());
                            return ret;
                        }

                        @Override
                        public boolean isEmpty() {

                            return ls.isEmpty();
                        }

                        @Override
                        public void addStorage(IAEStack option) {
                            ls.addStorage(option);

                        }

                        @Override
                        public void addCrafting(IAEStack option) {
                            ls.addCrafting(option);

                        }

                        @Override
                        public void addRequestable(IAEStack option) {
                            ls.addRequestable(option);

                        }

                        @Override
                        public IAEFluidStack getFirstItem() {
                            Iterator<IAEFluidStack> itr = iterator();
                            IAEFluidStack ret;
                            for (; itr.hasNext();) {
                                ret = itr.next();
                                if (shownFluids.test(ret)) return ret;
                            }
                            return null;
                        }

                        @Override
                        public int size() {

                            return ls.size();
                        }

                        @Override
                        public Iterator<IAEFluidStack> iterator() {
                            Iterator<IAEFluidStack> itr = ls.iterator();

                            return new Iterator<IAEFluidStack>() {

                                IAEFluidStack peek;
                                boolean peekvalid;
                                boolean done;

                                @Override
                                public IAEFluidStack next() {
                                    if (done) throw new NoSuchElementException();
                                    if (peekvalid) {
                                        peekvalid = false;
                                        return peek;
                                    }
                                    if (find() == false) throw new NoSuchElementException();
                                    return peek;
                                }

                                @Override
                                public boolean hasNext() {
                                    if (done) return false;
                                    if (peekvalid) {
                                        return true;
                                    }
                                    if (find() == false) return false;
                                    peekvalid = true;
                                    return true;
                                }

                                public boolean find() {
                                    while (itr.hasNext()) {
                                        peek = itr.next();
                                        if (shownFluids.test(peek)) {
                                            return true;
                                        }
                                    }
                                    done = true;
                                    return false;
                                }

                            };
                        }

                        @Override
                        public void resetStatus() {
                            ls.resetStatus();

                        }

						@Override
						public AEFluidStackType getStackType() {
							
							return AEFluidStackType.FLUID_STACK_TYPE;
						}
                    };
                }

            };

            this.fluids.setInternal(wrappedfluid);

        } catch (final GridAccessException gae) {
            this.items.setInternal(new NullInventory<>());
            this.fluids.setInternal(new NullInventory<>());
        }

    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        if (!isProxyExternal) getProxy().readFromNBT(compound);
        dict = compound.getString("dict");
        fuzzmode = compound.getInteger("fuzzmode");
        fluid = compound.getBoolean("fluid");
        noAdvConfig = compound.getBoolean("noAdvConfig");
        isProxyExternal = compound.getBoolean("isProxyExternal");
        NBTTagList nbttaglist = compound.getTagList("Items", 10);
        Arrays.fill(this.is, null);

        for (int i = 0; i < nbttaglist.tagCount(); ++i) {
            NBTTagCompound nbttagcompound1 = nbttaglist.getCompoundTagAt(i);
            int j = nbttagcompound1.getByte("Slot") & 255;

            if (j >= 0 && j < this.is.length) {
                this.is[j] = ItemStack.loadItemStackFromNBT(nbttagcompound1);
            }
        }

        NBTTagList nbttaglist0 = compound.getTagList("Fluids", 10);
        Arrays.fill(this.fs, null);

        for (int i = 0; i < nbttaglist0.tagCount(); ++i) {
            NBTTagCompound nbttagcompound1 = nbttaglist0.getCompoundTagAt(i);
            int j = nbttagcompound1.getByte("Slot") & 255;

            if (j >= 0 && j < this.fs.length) {
                this.fs[j] = FluidStack.loadFluidStackFromNBT(nbttagcompound1);
            }
        }

        super.readFromNBT(compound);
    }

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        if (!isProxyExternal) getProxy().writeToNBT(compound);
        compound.setString("dict", dict);
        compound.setInteger("fuzzmode", fuzzmode);
        compound.setBoolean("fluid", fluid);
        compound.setBoolean("noAdvConfig", noAdvConfig);
        compound.setBoolean("isProxyExternal", isProxyExternal);
        NBTTagList nbttaglist = new NBTTagList();

        for (int i = 0; i < this.is.length; ++i) {
            if (this.is[i] != null) {
                NBTTagCompound nbttagcompound1 = new NBTTagCompound();
                nbttagcompound1.setByte("Slot", (byte) i);
                this.is[i].writeToNBT(nbttagcompound1);
                nbttaglist.appendTag(nbttagcompound1);
            }
        }

        compound.setTag("Items", nbttaglist);
        nbttaglist = new NBTTagList();

        for (int i = 0; i < this.fs.length; ++i) {
            if (this.fs[i] != null) {
                NBTTagCompound nbttagcompound1 = new NBTTagCompound();
                nbttagcompound1.setByte("Slot", (byte) i);
                this.fs[i].writeToNBT(nbttagcompound1);
                nbttaglist.appendTag(nbttagcompound1);
            }
        }

        compound.setTag("Fluids", nbttaglist);
        super.writeToNBT(compound);
    }

    public void updateEntity() {

        super.updateEntity();

        if (init == false) {
            getProxy().onReady();
            init = true;

        }

    }

    public void onChunkUnload() {

        super.onChunkUnload();

        this.getProxy()
            .onChunkUnload();
    }

    @Override
    public void validate() {
        super.validate();
        this.getProxy()
            .validate();
    }

    public void invalidate() {
        super.invalidate();

        this.getProxy()
            .invalidate();
    }

    @Override
    public IStorageMonitorable getMonitorable(ForgeDirection side, BaseActionSource src) {

        return this;
    }

    /** The lang keys of the modes, by their number. */
    private static final String[] MODES = { "proghatch.proxy.disable", "proghatch.proxy.Strict", "proghatch.proxy.passthrough",
        "proghatch.proxy.oredict", "proghatch.proxy.ignoreNBT" };
    private static final int OREDICT = 3;

    @Override
    public ModularPanel buildUI(PosGuiData data, PanelSyncManager syncManager, UISettings settings) {
        syncManager.addCloseListener(player -> markDirty());
        return buildPanel(syncManager);
    }

    /** The GUI of the block and of the cable part. */
    ModularPanel buildPanel(PanelSyncManager syncManager) {
        Runnable changed = () -> { if (!syncManager.isClient()) gridChanged(); };
        boolean modes = !fluid && !noAdvConfig;
        ModularPanel panel = PHGuis.panel(
            "storage_proxy",
            IKey.lang("tile.proghatch.storageproxy." + (fluid ? 1 : noAdvConfig ? 2 : 0) + ".name"),
            modes ? 94 : 72);
        ItemStackHandler items = new ItemStackHandler(is) {

            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }
        };
        for (int slot = 0; slot < 36; slot++) {
            final int i = slot;
            Widget<?> mark = fluid
                ? new FluidSlot().syncHandler(new FluidSlotSyncHandler(new MappingFluidTank(f -> {
                    fs[i] = f;
                    changed.run();
                }, () -> fs[i])).phantom(true)
                    .controlsAmount(false))
                : new PhantomItemSlot().syncHandler(
                    new ClearableMarkSlotSH(
                        new ModularSlot(items, i).changeListener((stack, onlyAmount, client, init) -> { if (!init) changed.run(); })));
            panel.child(mark.pos(7 + i % 9 * 18, 18 + i / 9 * 18));
        }
        if (!modes) return panel;

        IntSyncValue mode = new IntSyncValue(() -> fuzzmode, v -> {
            fuzzmode = v;
            changed.run();
        });
        StringSyncValue filter = new StringSyncValue(() -> dict, v -> {
            dict = v;
            changed.run();
        });
        syncManager.syncValue("mode", mode)
            .syncValue("filter", filter.allowC2S());
        panel.child(
            PHGuis.choice(
                mode,
                i -> MODES[i],
                GTGuiTextures.OVERLAY_BUTTON_CROSS,
                GTGuiTextures.OVERLAY_BUTTON_CHECKMARK,
                GTGuiTextures.OVERLAY_BUTTON_CHECKMARK,
                GTGuiTextures.OVERLAY_BUTTON_CHECKMARK,
                GTGuiTextures.OVERLAY_BUTTON_CHECKMARK)
                .pos(7, 93));
        panel.child(
            IKey.lang(() -> MODES[mode.getIntValue()])
                .asWidget()
                .setEnabledIf(w -> mode.getIntValue() != OREDICT)
                .pos(29, 93)
                .size(140, 18));
        panel.child(
            new TextFieldWidget().value(filter)
                .setTextColor(Color.WHITE.main)
                .background(GTGuiTextures.BACKGROUND_TEXT_FIELD)
                .setEnabledIf(w -> mode.getIntValue() == OREDICT)
                .pos(29, 93)
                .size(140, 18));
        return panel;
    }

    // @Override
    public IConfigManager getConfigManager() {
        return new IConfigManager() {

            @Override
            public Set<Settings> getSettings() {
                // TODO Auto-generated method stub
                return null;
            }

            @Override
            public void registerSetting(Settings settingName, Enum<?> defaultValue) {
                // TODO Auto-generated method stub

            }

            @Override
            public Enum<?> getSetting(Settings settingName) {
                // TODO Auto-generated method stub
                return null;
            }

            @Override
            public Enum<?> putSetting(Settings settingName, Enum<?> newValue) {
                // TODO Auto-generated method stub
                return null;
            }

            @Override
            public void writeToNBT(NBTTagCompound compound) {

                compound.setString("dict", dict);
                compound.setInteger("fuzzmode", fuzzmode);

                NBTTagList nbttaglist = new NBTTagList();

                for (int i = 0; i < is.length; ++i) {
                    if (is[i] != null) {
                        NBTTagCompound nbttagcompound1 = new NBTTagCompound();
                        nbttagcompound1.setByte("Slot", (byte) i);
                        is[i].writeToNBT(nbttagcompound1);
                        nbttaglist.appendTag(nbttagcompound1);
                    }
                }

                compound.setTag("Items", nbttaglist);
                nbttaglist = new NBTTagList();

                for (int i = 0; i < fs.length; ++i) {
                    if (fs[i] != null) {
                        NBTTagCompound nbttagcompound1 = new NBTTagCompound();
                        nbttagcompound1.setByte("Slot", (byte) i);
                        fs[i].writeToNBT(nbttagcompound1);
                        nbttaglist.appendTag(nbttagcompound1);
                    }
                }

                compound.setTag("Fluids", nbttaglist);

            }

            @Override
            public void readFromNBT(NBTTagCompound compound) {
                if (!isProxyExternal) getProxy().readFromNBT(compound);
                dict = compound.getString("dict");
                fuzzmode = compound.getInteger("fuzzmode");
                fluid = compound.getBoolean("fluid");
                noAdvConfig = compound.getBoolean("noAdvConfig");
                isProxyExternal = compound.getBoolean("isProxyExternal");
                NBTTagList nbttaglist = compound.getTagList("Items", 10);
                Arrays.fill(is, null);

                for (int i = 0; i < nbttaglist.tagCount(); ++i) {
                    NBTTagCompound nbttagcompound1 = nbttaglist.getCompoundTagAt(i);
                    int j = nbttagcompound1.getByte("Slot") & 255;

                    if (j >= 0 && j < is.length) {
                        is[j] = ItemStack.loadItemStackFromNBT(nbttagcompound1);
                    }
                }

                NBTTagList nbttaglist0 = compound.getTagList("Fluids", 10);
                Arrays.fill(fs, null);

                for (int i = 0; i < nbttaglist0.tagCount(); ++i) {
                    NBTTagCompound nbttagcompound1 = nbttaglist0.getCompoundTagAt(i);
                    int j = nbttagcompound1.getByte("Slot") & 255;

                    if (j >= 0 && j < fs.length) {
                        fs[j] = FluidStack.loadFluidStackFromNBT(nbttagcompound1);
                    }
                }

            }
        };
    }

}
