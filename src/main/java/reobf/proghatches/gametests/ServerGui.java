package reobf.proghatches.gametests;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import net.minecraft.inventory.Slot;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.common.util.FakePlayer;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.api.RecipeViewerSettings;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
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

import gregtech.api.metatileentity.MetaTileEntity;
import io.netty.buffer.Unpooled;

/** A machine's MUI2 GUI as the server builds it, with the packets of a client that is not there. */
final class ServerGui {

    final FakePlayer player;
    final ModularContainer container;
    private final ModularSyncManager sync = new ModularSyncManager(false);
    private final PanelSyncManager main = new PanelSyncManager(sync, true);
    private final ModularPanel panel;

    @SuppressWarnings("unchecked")
    ServerGui(GameTestHelper helper, MetaTileEntity machine) {
        player = new FakePlayer(helper.getWorld(), new GameProfile(UUID.randomUUID(), "GuiTest"));
        var tile = machine.getBaseMetaTileEntity();
        PosGuiData data = new PosGuiData(player, tile.getXCoord(), tile.getYCoord(), tile.getZCoord());
        UISettings settings = new UISettings(RecipeViewerSettings.DUMMY);
        panel = ((IGuiHolder<PosGuiData>) machine).buildUI(data, main, settings);
        WidgetTree.collectSyncValues(main, panel);
        container = settings.hasCustomContainer() ? settings.createContainer() : new ModularContainer();
        container.construct(player, sync, settings, panel.getName(), data);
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
