package reobf.proghatches.gt.metatileentity;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.ItemDrawable;
import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.InteractionSyncHandler;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;

import gregtech.api.metatileentity.implementations.MTEHatch;
import gregtech.api.modularui2.GTGuiTextures;
import gregtech.api.modularui2.GTGuis;

/** The GUI of the ME super chest and the ME super tank: the same settings around two kinds of storage. */
final class SuperStorageMEGui {

    /** The group of the slots that take part in shift clicks. */
    static final String SLOTS = "storage";

    private final MTEHatch machine;
    private final PanelSyncManager syncManager;
    private final ModularPanel panel;

    SuperStorageMEGui(MTEHatch machine, PosGuiData data, PanelSyncManager syncManager, UISettings settings) {
        this.machine = machine;
        this.syncManager = syncManager;
        panel = GTGuis.mteTemplatePanelBuilder(machine, data, syncManager, settings)
            .doesAddGregTechLogo(false)
            .build();
        // sorting would treat the storage like any other stack
        syncManager.registerSlotGroup(new SlotGroup(SLOTS, 1).setAllowSorting(false));
    }

    /**
     * The first row: the storage, two of the slots that feed it and the button that empties it.
     *
     * @param firstInput the first of the slots that feed the storage
     * @param info       the lang key of the number of lines about those slots, the lines are {@code info.0}, ...
     */
    SuperStorageMEGui storage(Widget<?> storage, int firstInput, String info, Runnable refund, String refundTooltip) {
        panel.child(storage.pos(7, 7));
        panel.child(
            UITexture.fullImage("modularui2", "gui/icons/arrow_left")
                .asWidget()
                .pos(25, 7)
                .size(18, 18));
        for (int i = 0; i < 2; i++) panel.child(
            new ItemSlot().slot(new ModularSlot(machine.inventoryHandler, firstInput + i).slotGroup(SLOTS))
                .pos(43 + i * 18, 7));
        panel.child(
            GTGuiTextures.PICTURE_INFO.asWidget()
                .tooltip(t -> {
                    int lines = Integer.parseInt(StatCollector.translateToLocal(info));
                    for (int i = 0; i < lines; i++) t.addLine(IKey.lang(info + "." + i));
                })
                .pos(81, 8)
                .size(16, 16));
        InteractionSyncHandler button = new InteractionSyncHandler()
            .setOnMousePressed(mouse -> { if (!syncManager.isClient()) refund.run(); });
        syncManager.syncValue("refund", button);
        panel.child(
            new ButtonWidget<>().name("refund")
                .syncHandler(button)
                .background(GTGuiTextures.BUTTON_STANDARD, GTGuiTextures.OVERLAY_BUTTON_EXPORT)
                .tooltip(t -> t.addLine(IKey.lang(refundTooltip)))
                .pos(153, 8)
                .size(16, 16));
        return this;
    }

    SuperStorageMEGui numbers(IntSyncValue capacity, String capacityTooltip, IntSyncValue priority) {
        number("capacity", 27, capacity, 0, "proghatch.superstorage.capacity", capacityTooltip);
        number("priority", 45, priority, Integer.MIN_VALUE, "programmable_hatches.gt.piority", "proghatch.superstorage.priority.tooltip");
        return this;
    }

    private void number(String id, int y, IntSyncValue value, int min, String name, String tooltip) {
        syncManager.syncValue(id, value.allowC2S());
        panel.child(
            IKey.lang(name)
                .asWidget()
                .pos(7, y)
                .size(86, 16));
        panel.child(
            new TextFieldWidget().value(value)
                .formatAsInteger(true)
                .numbersInt(min, Integer.MAX_VALUE)
                .setTextAlignment(Alignment.Center)
                .setTextColor(Color.WHITE.main)
                .background(GTGuiTextures.BACKGROUND_TEXT_FIELD)
                .tooltip(t -> t.addLine(IKey.lang(tooltip)))
                .pos(95, y)
                .size(74, 16));
    }

    /** The last row: how the network treats the storage on the left, what is voided on the right. */
    ModularPanel switches(BooleanSyncValue sticky, BooleanSyncValue autoUnlock, Widget<?> filter,
        BooleanSyncValue voidOverflow, BooleanSyncValue voidFull) {
        toggle(
            "sticky",
            7,
            sticky,
            new ItemDrawable(new ItemStack(Items.slime_ball)).asIcon()
                .size(16, 16),
            "programmable_hatches.gt.sticky");
        toggle(
            "auto_unlock",
            25,
            autoUnlock,
            GTGuiTextures.OVERLAY_BUTTON_RECIPE_UNLOCKED,
            "programmable_hatches.gt.sticky.autounlock");
        panel.child(filter.pos(43, 63));
        toggle(
            "void_overflow",
            133,
            voidOverflow,
            GTGuiTextures.OVERLAY_BUTTON_TANK_VOID_EXCESS,
            "proghatch.superstorage.void_overflow",
            "proghatch.superstorage.void_overflow.1");
        toggle(
            "void_full",
            151,
            voidFull,
            GTGuiTextures.OVERLAY_BUTTON_TANK_VOID_ALL,
            "proghatch.superstorage.void_full",
            "proghatch.superstorage.void_full.1");
        return panel;
    }

    private void toggle(String id, int x, BooleanSyncValue value, IDrawable icon, String... tooltip) {
        syncManager.syncValue(id, value.allowC2S());
        panel.child(
            new ToggleButton().value(value)
                .overlay(icon)
                .tooltip(t -> { for (String line : tooltip) t.addLine(IKey.lang(line)); })
                .pos(x, 63)
                .size(18, 18));
    }
}
