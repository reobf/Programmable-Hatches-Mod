package reobf.proghatches.util;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.factory.GuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.ModularScreen;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import gregtech.api.modularui2.GTGuiThemes;
import gregtech.api.modularui2.GTModularScreen;

/** A block, part or item whose GUI looks like those of GT's machines. */
public interface IPHGuiHolder<T extends GuiData> extends IGuiHolder<T> {

    @SideOnly(Side.CLIENT)
    @Override
    default ModularScreen createScreen(T data, ModularPanel mainPanel) {
        return new GTModularScreen(mainPanel, GTGuiThemes.STANDARD);
    }
}
