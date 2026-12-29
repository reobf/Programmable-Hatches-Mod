package reobf.proghatches.gt.metatileentity;

import java.util.function.IntFunction;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.Widget;

import gregtech.api.metatileentity.implementations.MTEHatch;
import gregtech.api.modularui2.GTGuis;

/** The GUI of the void bus and the void hatch, which GT's own replace: that, and what they were set to void. */
final class VoidOutputGui {

    private VoidOutputGui() {}

    static ModularPanel build(MTEHatch machine, PosGuiData data, PanelSyncManager syncManager, UISettings settings,
        int marks, IntFunction<Widget<?>> mark) {
        ModularPanel panel = GTGuis.mteTemplatePanelBuilder(machine, data, syncManager, settings)
            .doesAddGregTechLogo(false)
            .build();
        panel.child(
            IKey.lang("proghatch.void.deprecated")
                .asWidget()
                .pos(7, 5)
                .size(162, 38));
        for (int i = 0; i < marks; i++) panel.child(
            mark.apply(i)
                .pos(16 + i % 8 * 18, 45 + i / 8 * 18));
        return panel;
    }
}
