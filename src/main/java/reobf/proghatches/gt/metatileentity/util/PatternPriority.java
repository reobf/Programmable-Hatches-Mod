package reobf.proghatches.gt.metatileentity.util;

import net.minecraft.nbt.NBTTagCompound;

import com.cleanroommc.modularui.api.IPanelHandler;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;

import appeng.api.networking.crafting.ICraftingPatternDetails;
import gregtech.api.modularui2.GTGuiTextures;

/**
 * The crafting priority of a machine that offers patterns to AE, by the rule of an ME interface
 * (DualityInterface.addToCraftingList): of several patterns for one product the smaller number is used first, and
 * within one number the later slot.
 */
public final class PatternPriority {

    /** The steps between two numbers, one for each pattern slot of an interface. */
    public static final int SLOTS = 36;
    /** AE subtracts the values of two patterns, so they have to stay far away from the int range. */
    public static final int LIMIT = 9_999_999;

    private static final String KEY = "patternPriority";

    private final Runnable onChange;
    private int value;

    /** @param onChange runs on both sides after the number was changed; the patterns have to be offered again then */
    public PatternPriority(Runnable onChange) {
        this.onChange = onChange;
    }

    public int get() {
        return value;
    }

    public void set(int priority) {
        int clamped = clamp(priority);
        if (clamped == value) return;
        value = clamped;
        onChange.run();
    }

    /** Call it before a pattern is offered. @param slot 0 to 35 */
    public void apply(ICraftingPatternDetails pattern, int slot) {
        pattern.setPriority(slot - SLOTS * value);
    }

    public void save(NBTTagCompound tag) {
        tag.setInteger(KEY, value);
    }

    /** A tag without a number loads as 0, the number of a new machine. */
    public void load(NBTTagCompound tag) {
        value = clamp(tag.getInteger(KEY));
    }

    /** Takes over copied settings; settings copied before there was a priority leave it alone. */
    public void paste(NBTTagCompound tag) {
        if (tag.hasKey(KEY)) load(tag);
    }

    private static int clamp(int priority) {
        return Math.max(-LIMIT, Math.min(LIMIT, priority));
    }

    /**
     * A button that opens {@code window}, or on a right click the window to set the priority in.
     *
     * @param tooltip what the button itself is for; the right click and the current number are added below
     */
    public ButtonWidget<?> button(PanelSyncManager syncManager, IPanelHandler window, IKey tooltip) {
        syncManager.syncValue(KEY, new IntSyncValue(() -> value, v -> value = v));
        IPanelHandler priorityWindow = syncManager
            .syncedPanel("pattern_priority_panel", true, (manager, handler) -> createWindow());
        return new ButtonWidget<>().onMousePressed(mouseButton -> {
            IPanelHandler clicked = mouseButton == 1 ? priorityWindow : window;
            clicked.openPanel();
            return clicked.isPanelOpen();
        })
            .tooltip(
                t -> t.addLine(tooltip)
                    .addLine(IKey.lang("proghatches.pattern_priority.open", () -> new Object[] { value })));
    }

    private ModularPanel createWindow() {
        ModularPanel panel = new ModularPanel("pattern_priority_window");
        panel.size(88, 40);
        panel.child(
            IKey.lang("programmable_hatches.gt.piority")
                .asWidget()
                .pos(4, 5));
        panel.child(
            new TextFieldWidget().value(new IntSyncValue(this::get, this::set).allowC2S())
                .formatAsInteger(true)
                .numbersInt(-LIMIT, LIMIT)
                .setTextColor(Color.WHITE.main)
                .tooltip(
                    t -> t.addLine(IKey.lang("proghatches.pattern_priority.tooltip.0"))
                        .addLine(IKey.lang("proghatches.pattern_priority.tooltip.1")))
                .name("pattern_priority")
                .size(80, 18)
                .pos(4, 18)
                .background(GTGuiTextures.BACKGROUND_TEXT_FIELD));
        return panel;
    }
}
