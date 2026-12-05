package reobf.proghatches.main.mixin.mixins.eucrafting;

import net.minecraftforge.common.util.ForgeDirection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import appeng.helpers.DualityInterface;
import appeng.helpers.IInterfaceHost;
import appeng.parts.AEBasePart;
import reobf.proghatches.eucrafting.IActualSideProvider;

@Mixin(value = DualityInterface.class, remap = false)
public class MixinCoverInsertion {

    @ModifyVariable(
        method = { "pushItemsOut", "pushPattern", "isBusy", "getCrafterIcon" },
        at = @At(
            value = "INVOKE",
            shift = Shift.BY,
            by = -3,
            target = "getAdaptor(Ljava/lang/Object;Lnet/minecraftforge/common/util/ForgeDirection;)Lappeng/util/InventoryAdaptor;"),
        require = 0,
        expect = 0,
        remap = false)
    public ForgeDirection a(ForgeDirection old) {
        return correct(old);
    }

    @ModifyArg(
        method = "getPatternTargetKeys",
        at = @At(
            value = "INVOKE",
            target = "Lappeng/util/InventoryAdaptor;getAdaptor(Ljava/lang/Object;Lnet/minecraftforge/common/util/ForgeDirection;)Lappeng/util/InventoryAdaptor;"),
        index = 1,
        require = 0,
        expect = 0,
        remap = false)
    private ForgeDirection correctPatternTargetFace(ForgeDirection face) {
        // The adaptor receives the opposite of the interface side.
        return correct(face.getOpposite()).getOpposite();
    }

    // spotless:off
	@ModifyVariable(require=0,expect=0,at = @At(value="INVOKE"
			,shift=Shift.BY,by=-3,
			target="wrapInventory(Lnet/minecraft/tileentity/TileEntity;Lnet/minecraftforge/common/util/ForgeDirection;)Lappeng/util/InventoryAdaptor;"
			
			),method="*",remap=false)
	public ForgeDirection  b(ForgeDirection  old){
		return correct(old);
	}
	//spotless:on
    @Shadow
    private IInterfaceHost iHost;

    private ForgeDirection correct(ForgeDirection f) {
        if (f != ForgeDirection.UNKNOWN) return f;

        if (this instanceof IActualSideProvider) {
            return ((IActualSideProvider) this).getActualSide()
                .getOpposite();
        }

        if (AEBasePart.class.isInstance(iHost)) {
            AEBasePart host = (AEBasePart) iHost;
            if (host.getHost() instanceof IActualSideProvider) {

                return ((IActualSideProvider) host.getHost()).getActualSide()
                    .getOpposite();

            }

        }
        return f;

    }

}
