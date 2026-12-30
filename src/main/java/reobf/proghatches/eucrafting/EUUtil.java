package reobf.proghatches.eucrafting;

import java.util.Optional;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import appeng.api.AEApi;
import appeng.api.implementations.tiles.ISegmentedInventory;
import reobf.proghatches.ae.INodeAdditionCallback;
import reobf.proghatches.ae.NodeAdditionCallback;
import reobf.proghatches.eucrafting.IEUManager.EUManager;
import reobf.proghatches.main.MyMod;

public class EUUtil {

    public static void register() {
        AEApi.instance()
            .registries()
            .gridCache()
            .registerGridCache(IEUManager.class, EUManager.class);
        AEApi.instance()
            .registries()
            .gridCache()
            .registerGridCache(INodeAdditionCallback.class, NodeAdditionCallback.class);

        // AEApi.instance().registries().gridCache().registerGridCache(IChunkTrackingGridCahce.class,
        // ChunkTrackingGridCahce.class);

    }

    public static boolean check(ISegmentedInventory inv) {

        IInventory sub = inv.getInventoryByName("upgrades");

        for (int i = 0; i < sub.getSizeInventory(); i++) {
            if (Optional.ofNullable(sub.getStackInSlot(i))
                .map(ItemStack::getItem)
                .filter(s -> s == MyMod.euupgrade)
                .isPresent()) {
                return true;
            }

        }

        return false;
    }
}
