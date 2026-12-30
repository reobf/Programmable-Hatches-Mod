package reobf.proghatches.block;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.RichTooltip;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.value.BoolValue;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.ToggleButton;

import gregtech.api.modularui2.GTGuiTextures;
import ic2.core.block.reactor.tileentity.TileEntityNuclearReactorElectric;
import ic2.core.block.reactor.tileentity.TileEntityReactorAccessHatch;
import ic2.core.block.reactor.tileentity.TileEntityReactorChamberElectric;
import reobf.proghatches.main.MyMod;
import reobf.proghatches.util.IPHGuiHolder;
import reobf.proghatches.util.PHGuis;

public class TileReactorSyncer extends TileEntity implements IPHGuiHolder<PosGuiData> {

    private boolean isDead;

    @Override
    public void validate() {

        if (this.worldObj.isRemote == false) MyMod.callbacks.put(this, this::pretick);
        super.validate();
    }

    boolean skipCycleZero;

    public void pretick() {
        if ((!isDead) && (!isInvalid())) {
            if (this.worldObj.getTileEntity(xCoord, yCoord, zCoord) == this) {
                TileEntityNuclearReactorElectric reactor = findTarget();

                if (reactor != null) tick = reactor.updateTicker % 20;
                else tick = -1;

                int new_power = tick != -1 ? values[tick] : 0;
                if (cycles == 0 && skipCycleZero) {
                    new_power = 0;
                }
                if (tick == 0) cycles++;
                if (power != new_power) {

                    worldObj.scheduleBlockUpdate(xCoord, yCoord, zCoord, getBlockType(), 0);
                    // schedule it, update it in World#tick, just in case something magic happens...
                }

                power = new_power;

            }
        }
    }

    public int power() {
        if (power < 0) {
            return 0;
        }
        return power;
    }

    public int tick;
    public int power = -1;// ic2 reactor reset its tick value everytime world loads, so it's no point saving the value

    public TileEntityNuclearReactorElectric findTarget() {

        ForgeDirection dir = ForgeDirection.values()[this.worldObj.getBlockMetadata(xCoord, yCoord, zCoord)];
        TileEntity te = this.worldObj.getTileEntity(xCoord + dir.offsetX, yCoord + dir.offsetY, zCoord + dir.offsetZ);

        if (te instanceof TileEntityNuclearReactorElectric) return (TileEntityNuclearReactorElectric) te;
        if (te instanceof TileEntityReactorChamberElectric) {
            return ((TileEntityReactorChamberElectric) te).getReactor();
        }
        if (te instanceof TileEntityReactorAccessHatch) {
            Object possible = ((TileEntityReactorAccessHatch) te).getReactor();
            return possible instanceof TileEntityNuclearReactorElectric ? (TileEntityNuclearReactorElectric) possible
                : null;
        }
        return null;
    }

    int cycles;

    @Override
    public void invalidate() {
        cycles = 0;
        super.invalidate();
    }

    @Override
    public void onChunkUnload() {
        cycles = 0;
        super.onChunkUnload();
        isDead = true;
    }

    @Override
    public void updateEntity() {
        super.updateEntity();
        isDead = false;
    }

    private static final int MAX = 15;

    @Override
    public ModularPanel buildUI(PosGuiData data, PanelSyncManager syncManager, UISettings settings) {
        syncManager.addCloseListener(player -> markDirty());
        ModularPanel panel = PHGuis.panel("reactor_syncer", IKey.lang("tile.proghatch.reactor_syncer.name"), 102);
        for (int n = 0; n < values.length; n++) {
            final int i = n, x = 8 + i % 10 * 16, y = 18 + i / 10 * 41;
            IntSyncValue strength = new IntSyncValue(() -> values[i], v -> values[i] = Math.max(0, Math.min(MAX, v)));
            syncManager.syncValue("tick", i, strength);
            // the reactor updates in the first tick
            Widget<?> number = i == 0 ? UITexture.fullImage("gregtech", "gui/picture/radiation_warning")
                .asWidget()
                .pos(x + 4, y)
                .size(9, 9)
                : IKey.str(String.valueOf(i))
                    .asWidget()
                    .alignment(Alignment.Center)
                    .pos(x, y)
                    .size(16, 9);
            panel.child(number.tooltip(t -> addTick(t, i)));
            panel.child(
                PHGuis.number(strength, 0, MAX)
                    .tooltip(t -> addTick(t, i))
                    .pos(x, y + 9)
                    .size(16, 14));
            panel.child(
                new ToggleButton()
                    .value(new BoolValue.Dynamic(() -> strength.getIntValue() > 0, on -> strength.setIntValue(on ? MAX : 0)))
                    .overlay(false, GTGuiTextures.OVERLAY_BUTTON_REDSTONE_OFF)
                    .overlay(true, GTGuiTextures.OVERLAY_BUTTON_REDSTONE_ON)
                    .tooltip(false, t -> t.addLine(IKey.lang("tile.reactor_syncer.info.max")))
                    .tooltip(true, t -> t.addLine(IKey.lang("tile.reactor_syncer.info.min")))
                    .pos(x, y + 23)
                    .size(16, 16));
        }

        BooleanSyncValue skip = new BooleanSyncValue(() -> skipCycleZero, v -> skipCycleZero = v);
        syncManager.syncValue("skip", skip);
        IKey state = IKey.lang(() -> "tile.reactor_syncer.skip." + skip.getBoolValue());
        panel.child(
            new ToggleButton().value(skip.allowC2S())
                .overlay(false, GTGuiTextures.OVERLAY_BUTTON_IMPORT)
                .overlay(true, GTGuiTextures.OVERLAY_BUTTON_EXPORT)
                .tooltip(t -> {
                    t.addLine(state);
                    for (int i = 0; i < 3; i++) t.addLine(IKey.lang("tile.reactor_syncer.skip." + i));
                })
                .pos(7, 102)
                .size(18, 18));
        PHGuis.label(panel, 29, 102, state);
        return panel;
    }

    private static void addTick(RichTooltip tooltip, int tick) {
        tooltip.addLine(IKey.lang("tile.reactor_syncer.info.rs", tick));
        if (tick == 0) tooltip.addLine(IKey.lang("tile.reactor_syncer.info.update"));
    }

    int[] values = new int[20];

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        for (int i = 0; i < 20; i++) {
            compound.setInteger("##" + i, values[i]);
        }
        compound.setBoolean("skipCycleZero", skipCycleZero);
        super.writeToNBT(compound);
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        for (int i = 0; i < 20; i++) {
            values[i] = compound.getInteger("##" + i);
        }
        skipCycleZero = compound.getBoolean("skipCycleZero");
        super.readFromNBT(compound);
    }
}
