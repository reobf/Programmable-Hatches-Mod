package reobf.proghatches.util;

import java.util.function.IntFunction;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.value.IStringValue;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.LongSyncValue;
import com.cleanroommc.modularui.widgets.CycleButtonWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;

import gregtech.api.modularui2.GTGuiTextures;

/** What the GUIs of PH's blocks, parts and items have in common. */
public final class PHGuis {

    /** Where the content of a panel starts. */
    public static final int LEFT = 7, TOP = 18, WIDTH = 162;

    private PHGuis() {}

    /** A panel with its title, which has the room up to the border, above and the inventory below content of a height. */
    public static ModularPanel panel(String name, IKey title, int height) {
        return ModularPanel.defaultPanel(name, WIDTH + 2 * LEFT, TOP + height + 87)
            .bindPlayerInventory()
            .child(
                title.asWidget()
                    .pos(LEFT, 6)
                    .size(WIDTH + 5, 9));
    }

    /** The name or the state of a setting beside its widget. */
    public static void label(ModularPanel panel, int x, int y, IKey text) {
        panel.child(
            text.asWidget()
                .pos(x, y)
                .size(LEFT + WIDTH - x, 18));
    }

    /** A cross or a checkmark, with the lang keys of their tooltips. */
    public static ToggleButton check(BooleanSyncValue value, String off, String on) {
        return new ToggleButton().value(value.allowC2S())
            .overlay(false, GTGuiTextures.OVERLAY_BUTTON_CROSS)
            .overlay(true, GTGuiTextures.OVERLAY_BUTTON_CHECKMARK)
            .tooltip(false, t -> t.addLine(IKey.lang(off)))
            .tooltip(true, t -> t.addLine(IKey.lang(on)))
            .size(18, 18);
    }

    /** A button that steps through as many values as it has icons, with the lang keys of their tooltips. */
    public static CycleButtonWidget choice(IntSyncValue value, IntFunction<String> tooltip, IDrawable... icons) {
        CycleButtonWidget button = new CycleButtonWidget().value(value.allowC2S())
            .stateCount(icons.length)
            .size(18, 18);
        for (int i = 0; i < icons.length; i++) {
            String key = tooltip.apply(i);
            button.stateOverlay(i, icons[i])
                .tooltip(i, t -> t.addLine(IKey.lang(key)));
        }
        return button;
    }

    public static TextFieldWidget number(IntSyncValue value, int min, int max) {
        return number(value.allowC2S(), (long) min, max);
    }

    public static TextFieldWidget number(LongSyncValue value, long min, long max) {
        return number((IStringValue<?>) value.allowC2S(), min, max);
    }

    private static TextFieldWidget number(IStringValue<?> value, long min, long max) {
        return new TextFieldWidget().value(value)
            .formatAsInteger(true)
            .numbersLong(min, max)
            .setTextAlignment(Alignment.Center)
            .setTextColor(Color.WHITE.main)
            .background(GTGuiTextures.BACKGROUND_TEXT_FIELD);
    }
}
