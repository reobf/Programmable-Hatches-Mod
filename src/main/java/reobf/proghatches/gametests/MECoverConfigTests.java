package reobf.proghatches.gametests;

import static com.gtnewhorizons.horizonqa.api.TestPos.at;

import java.util.UUID;

import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;
import com.mojang.authlib.GameProfile;

import appeng.api.config.Settings;
import appeng.api.util.IConfigManager;
import appeng.api.util.IConfigurableObject;
import appeng.container.AEBaseContainer;
import appeng.core.sync.packets.PacketConfigButton;
import gregtech.api.covers.CoverRegistry;
import gregtech.api.enums.ItemList;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import reobf.proghatches.eucrafting.AECover;
import reobf.proghatches.main.GuiHandler;
import reobf.proghatches.main.MyMod;

/**
 * Config buttons in the GUI of the ME interface covers. AE2 answers a click by applying the setting and then saving the
 * interface host; for a cover, that is the machine it sits on.
 */
@GameTestHolder(value = MyMod.MODID, templatePrefix = "chance")
public class MECoverConfigTests {

    private static final ForgeDirection SIDE = ForgeDirection.UP;
    /** Cover item metas: ME interface, dual ME interface, and their two P2P versions. */
    private static final int[] COVERS = { 32, 33, 34, 35 };

    @GameTest(template = "sifter", timeoutTicks = 200)
    public static void blockingModeClickIsAppliedAndSaved(GameTestHelper helper) {
        IGregTechTileEntity[] machines = new IGregTechTileEntity[COVERS.length];
        helper.startSequence()
            .thenExecute("place a machine with each interface cover", () -> {
                for (int i = 0; i < COVERS.length; i++) {
                    machines[i] = ChancePatternTests
                        .place(helper, at(2 + i, 1, 4), ItemList.Hull_LV, ForgeDirection.NORTH);
                    machines[i].attachCover(
                        CoverRegistry.buildCover(new ItemStack(MyMod.cover, 1, COVERS[i]), SIDE, machines[i]));
                }
            })
            .thenWaitUntil("wait for the covers to find their machines", 60, () -> {
                for (IGregTechTileEntity machine : machines) helper.assertNotNull(
                    ((AECover) machine.getCoverAtSide(SIDE)).coverData.getPos()
                        .getWorld(),
                    "The cover should know its machine");
            })
            .thenExecute("click blocking mode in each cover's GUI", () -> {
                for (int i = 0; i < COVERS.length; i++) clickBlockingMode(helper, machines[i], "Cover " + COVERS[i]);
            })
            .thenSucceed();
    }

    /** Opens the cover's GUI for a player and handles the packet its blocking mode button sends. */
    private static void clickBlockingMode(GameTestHelper helper, IGregTechTileEntity machine, String name) {
        World world = machine.getWorld();
        int x = machine.getXCoord(), y = machine.getYCoord(), z = machine.getZCoord();
        FakePlayer player = new FakePlayer((WorldServer) world, new GameProfile(UUID.randomUUID(), "MECoverTest"));
        Object gui = new GuiHandler().getServerGuiElement(SIDE.ordinal(), player, world, x, y, z);
        helper.assertTrue(gui instanceof AEBaseContainer, name + " should open AE2's interface GUI");
        player.openContainer = (Container) gui;

        IConfigManager config = ((IConfigurableObject) ((AEBaseContainer) gui).getTarget()).getConfigManager();
        Enum<?> before = config.getSetting(Settings.BLOCK);
        Chunk chunk = world.getChunkFromBlockCoords(x, z);
        chunk.isModified = false;
        try {
            new PacketConfigButton(Settings.BLOCK, false).serverPacketData(null, null, player);
        } catch (StackOverflowError e) {
            helper.fail(name + ": clicking blocking mode overflows the stack");
        }
        helper.assertNotEquals(before, config.getSetting(Settings.BLOCK), name + ": the click should change the mode");
        helper.assertTrue(chunk.isModified, name + ": the click should mark the machine's chunk for saving");
    }
}
