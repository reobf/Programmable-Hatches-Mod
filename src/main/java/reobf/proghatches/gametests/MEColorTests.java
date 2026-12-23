package reobf.proghatches.gametests;

import static com.gtnewhorizons.horizonqa.api.TestPos.at;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.TestPos;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;
import com.gtnewhorizons.horizonqa.internal.GameTestSequence;

import appeng.api.networking.IGridNode;
import appeng.api.util.AEColor;
import appeng.me.helpers.IGridProxyable;
import gregtech.api.GregTechAPI;
import gregtech.api.enums.Dyes;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import reobf.proghatches.main.Config;
import reobf.proghatches.main.MyMod;
import reobf.proghatches.main.registration.Registration;

/** Painting an ME machine colors its AE node, so that it only joins cables and machines of its own color. */
@GameTestHolder(value = MyMod.MODID, templatePrefix = "chance")
public class MEColorTests {

    private static final TestPos LEFT = at(3, 3, 3);
    private static final TestPos RIGHT = at(4, 3, 3);
    private static final byte RED = (byte) Dyes.dyeRed.mIndex;
    private static final byte BLUE = (byte) Dyes.dyeBlue.mIndex;

    @GameTest(template = "sifter", timeoutTicks = 1200)
    public static void everyMEMachineTakesItsPaint(GameTestHelper helper) {
        Map<Class<?>, Integer> machines = new LinkedHashMap<>();
        for (int id = 0; id < GregTechAPI.METATILEENTITIES.length; id++) {
            IMetaTileEntity mte = GregTechAPI.METATILEENTITIES[id];
            if (mte instanceof IGridProxyable && mte.getClass()
                .getName()
                .startsWith("reobf.proghatches.")) machines.putIfAbsent(mte.getClass(), id);
        }
        helper.assertTrue(machines.size() > 10, "Expected the PH ME machines, found " + machines.keySet());

        GameTestSequence sequence = helper.startSequence();
        for (Map.Entry<Class<?>, Integer> machine : machines.entrySet()) {
            String name = machine.getKey()
                .getSimpleName();
            IGregTechTileEntity[] te = new IGregTechTileEntity[1];
            sequence = sequence.thenExecute("place a red " + name, () -> {
                te[0] = ChancePatternTests.place(helper, LEFT, machine.getValue(), ForgeDirection.WEST);
                // GT fails to remove a multiblock that nobody owns.
                te[0].setOwnerName("MEColorTest");
                te[0].setOwnerUuid(UUID.nameUUIDFromBytes("MEColorTest".getBytes()));
                te[0].setColorization(RED);
                // Save and load it, so that the paint has to reach the node of a machine painted earlier.
                NBTTagCompound saved = new NBTTagCompound();
                ((TileEntity) te[0]).writeToNBT(saved);
                TestPos abs = helper.absolute(LEFT);
                helper.getWorld()
                    .setBlockToAir(abs.x(), abs.y(), abs.z());
                te[0] = ChancePatternTests.place(helper, LEFT, machine.getValue(), ForgeDirection.WEST);
                ((TileEntity) te[0]).readFromNBT(saved);
            })
                .thenWaitUntil(
                    "wait for the node of " + name,
                    40,
                    () -> helper.assertNotNull(node(te[0]), name + " should have an AE node"))
                .thenExecute("repaint " + name, () -> {
                    helper.assertEquals(AEColor.Red, color(te[0]), name + " loaded with red paint");
                    te[0].setColorization(BLUE);
                    helper.assertEquals(AEColor.Blue, color(te[0]), name + " repainted blue");
                    te[0].setColorization((byte) -1);
                    helper.assertEquals(AEColor.Transparent, color(te[0]), name + " with its paint removed");
                    TestPos abs = helper.absolute(LEFT);
                    helper.getWorld()
                        .setBlockToAir(abs.x(), abs.y(), abs.z());
                });
        }
        sequence.thenSucceed();
    }

    @GameTest(template = "sifter", timeoutTicks = 200)
    public static void paintSeparatesNetworks(GameTestHelper helper) {
        IGregTechTileEntity[] te = new IGregTechTileEntity[2];
        int pattern = Config.metaTileEntityOffset + Registration.PatternOffset;
        helper.startSequence()
            .thenExecute("place two pattern hatches face to face", () -> {
                te[0] = ChancePatternTests.place(helper, LEFT, pattern, ForgeDirection.EAST);
                te[1] = ChancePatternTests.place(helper, RIGHT, pattern, ForgeDirection.WEST);
            })
            .thenWaitUntil("wait for them to connect", 60, () -> assertJoined(helper, te, true, "Unpainted hatches"))
            .thenExecute("paint one red", () -> {
                te[0].setColorization(RED);
                assertJoined(helper, te, true, "A red and an unpainted hatch");
            })
            .thenExecute("paint the other blue", () -> {
                te[1].setColorization(BLUE);
                assertJoined(helper, te, false, "A red and a blue hatch");
            })
            .thenExecute("paint it red too", () -> {
                te[1].setColorization(RED);
                assertJoined(helper, te, true, "Two red hatches");
            })
            .thenSucceed();
    }

    private static void assertJoined(GameTestHelper helper, IGregTechTileEntity[] te, boolean joined, String what) {
        IGridNode a = node(te[0]), b = node(te[1]);
        helper.assertTrue(a != null && b != null, "Both hatches should have an AE node");
        helper.assertEquals(joined, a.getGrid() == b.getGrid(), what + (joined ? " should connect" : " should not connect"));
    }

    private static IGridProxyable proxied(IGregTechTileEntity te) {
        return (IGridProxyable) te.getMetaTileEntity();
    }

    private static IGridNode node(IGregTechTileEntity te) {
        return proxied(te).getProxy()
            .getNode();
    }

    private static AEColor color(IGregTechTileEntity te) {
        return node(te).getGridBlock()
            .getGridColor();
    }
}
