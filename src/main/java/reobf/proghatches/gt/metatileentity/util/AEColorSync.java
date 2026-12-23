package reobf.proghatches.gt.metatileentity.util;

import appeng.api.util.AEColor;
import appeng.me.helpers.AENetworkProxy;
import gregtech.api.enums.Dyes;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;

/** Gives the AE node of a GT machine the machine's paint color, as GT's own ME hatches do. */
public final class AEColorSync {

    private AEColorSync() {}

    /** Call it when the paint changes, and before the proxy's onReady so that machines painted earlier start right. */
    public static void sync(IGregTechTileEntity machine, AENetworkProxy proxy) {
        if (machine == null || proxy == null) return;
        // The dye index, -1 when unpainted; the argument of onColorChangeServer is off by one.
        byte color = machine.getColorization();
        proxy.setColor(color < 0 ? AEColor.Transparent : AEColor.values()[Dyes.transformDyeIndex(color)]);
        if (proxy.getNode() != null) proxy.getNode()
            .updateState();
    }
}
