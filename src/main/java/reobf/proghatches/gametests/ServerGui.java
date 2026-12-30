package reobf.proghatches.gametests;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ForgeDirection;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.api.RecipeViewerSettings;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.GuiData;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.factory.SidedPosGuiData;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import com.cleanroommc.modularui.value.sync.ValueSyncHandler;
import com.cleanroommc.modularui.widget.WidgetTree;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.mojang.authlib.GameProfile;

import appeng.api.parts.IPartHost;
import cpw.mods.fml.relauncher.Side;
import gregtech.api.metatileentity.MetaTileEntity;
import io.netty.buffer.Unpooled;

/** A MUI2 GUI as the server builds it, with the packets of a client that is not there. */
final class ServerGui {

    final FakePlayer player;
    final ModularContainer container;
    private final ModularSyncManager sync = new ModularSyncManager(false);
    private final PanelSyncManager main = new PanelSyncManager(sync, true);
    private final ModularPanel panel;

    ServerGui(GameTestHelper helper, MetaTileEntity machine) {
        this(machine, at(helper, (TileEntity) machine.getBaseMetaTileEntity()));
    }

    ServerGui(GameTestHelper helper, TileEntity block) {
        this(block, at(helper, block));
    }

    /** The GUI of a part on the side of a cable. */
    ServerGui(GameTestHelper helper, TileEntity cable, ForgeDirection side) {
        this(
            ((IPartHost) cable).getPart(side),
            new SidedPosGuiData(player(helper), cable.xCoord, cable.yCoord, cable.zCoord, side));
    }

    /** The GUI of an item in the player's hand, which is the first slot of the hotbar. */
    ServerGui(GameTestHelper helper, ItemStack item) {
        this(item.getItem(), holding(helper, item));
    }

    @SuppressWarnings("unchecked")
    private ServerGui(Object holder, GuiData data) {
        player = (FakePlayer) data.getPlayer();
        UISettings settings = new UISettings(RecipeViewerSettings.DUMMY);
        panel = ((IGuiHolder<GuiData>) holder).buildUI(data, main, settings);
        WidgetTree.collectSyncValues(main, panel);
        container = settings.hasCustomContainer() ? settings.createContainer() : new ModularContainer();
        container.construct(player, sync, settings, panel.getName(), data);
    }

    private static FakePlayer player(GameTestHelper helper) {
        return new FakePlayer(helper.getWorld(), new GameProfile(UUID.randomUUID(), "GuiTest"));
    }

    private static GuiData at(GameTestHelper helper, TileEntity tile) {
        return new PosGuiData(player(helper), tile.xCoord, tile.yCoord, tile.zCoord);
    }

    private static GuiData holding(GameTestHelper helper, ItemStack item) {
        FakePlayer player = player(helper);
        player.inventory.setInventorySlotContents(player.inventory.currentItem, item);
        return new GuiData(player);
    }

    /** Presses a named button; windows opened by it open on the server, as after the client's packet. */
    void press(String name, int mouseButton) {
        ButtonWidget<?> button = WidgetTree.findFirstWithName(panel, name, ButtonWidget.class);
        button.playClickSound(false);
        button.onMousePressed(mouseButton);
    }

    /** Lets the GUI do what it does every tick while a player has it open. */
    void tick(int times) {
        for (int i = 0; i < times; i++) sync.onUpdate();
    }

    /** Closes the GUI for good. */
    void close() {
        sync.onOpen();
        sync.onClose();
        sync.dispose();
    }

    boolean isOpen(String window) {
        return main.findPanelHandlerNullable(window)
            .isPanelOpen();
    }

    /** The main window's widgets of a type, in the order in which they were added. */
    <T extends IWidget> List<T> all(Class<T> type) {
        List<T> found = new ArrayList<>();
        WidgetTree.foreachChildBFS(panel, widget -> {
            if (type.isInstance(widget)) found.add(type.cast(widget));
            return true;
        });
        return found;
    }

    /** The slot of a machine's inventory, in the order in which the GUI adds them. */
    Slot slot(int n) {
        return all(ItemSlot.class).get(n)
            .getSlot();
    }

    /** The slot of the player's inventory, the first nine are the hotbar. */
    Slot playerSlot(int index) {
        for (Slot slot : container.inventorySlots) if (slot instanceof ModularSlot modular && ModularSlot.isPlayerSlot(modular)
            && slot.getSlotIndex() == index) return slot;
        throw new AssertionError("no slot " + index);
    }

    /** Clicks a slot like the player does, {@code mode} being vanilla's number of the kind of click. */
    void click(Slot slot, int button, int mode) {
        container.slotClick(slot.slotNumber, button, mode, player);
        container.detectAndSendChanges();
    }

    SyncHandler<?> handler(String name) {
        return main.findSyncHandlerNullable(name, 0);
    }

    ValueSyncHandler<?, ?> value(String name, int id) {
        return (ValueSyncHandler<?, ?>) main.findSyncHandlerNullable(name, id);
    }

    /** What a widget sends when it is clicked, {@code id} being the number of that packet. */
    void send(SyncHandler<?> handler, int id, int mouseButton) {
        send(handler, id, new MouseData(Side.SERVER, mouseButton, false, false, false)::writeToPacket);
    }

    void send(SyncHandler<?> handler, int id, Consumer<PacketBuffer> packet) {
        send(panel.getName(), handler.getKey(), id, packet);
    }

    void send(String window, String key, int id, Consumer<PacketBuffer> content) {
        PacketBuffer packet = new PacketBuffer(Unpooled.buffer());
        content.accept(packet);
        try {
            sync.receiveWidgetUpdate(window, key, false, id, packet);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }
}
