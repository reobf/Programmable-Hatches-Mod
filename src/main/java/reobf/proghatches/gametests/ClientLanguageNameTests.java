package reobf.proghatches.gametests;

import static com.gtnewhorizons.horizonqa.api.TestPos.at;
import static reobf.proghatches.gametests.ChancePatternTests.ae;

import java.io.ByteArrayInputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.util.StringTranslate;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.TestPos;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;
import com.mojang.authlib.GameProfile;

import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import appeng.util.item.AEFluidStack;
import appeng.util.item.AEItemStack;
import gregtech.api.GregTechAPI;
import gregtech.api.enums.ItemList;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.util.GTUtility;
import mcp.mobius.waila.api.IWailaConfigHandler;
import mcp.mobius.waila.api.IWailaDataAccessor;
import reobf.proghatches.gt.metatileentity.BufferedDualInputHatch;
import reobf.proghatches.gt.metatileentity.CyclicPatternDualInputHatch;
import reobf.proghatches.gt.metatileentity.PatternDualInputHatch;
import reobf.proghatches.gt.metatileentity.util.StackNameTokens;
import reobf.proghatches.item.ItemProgrammingCircuit;
import reobf.proghatches.main.Config;
import reobf.proghatches.main.MyMod;
import reobf.proghatches.main.registration.Registration;

/**
 * Some text with item and fluid names is written on the server, which only knows English names on a dedicated server;
 * players see the names in their own language. Another language is stood in for by changing the translation before the
 * client's side of the code runs.
 */
@GameTestHolder(value = MyMod.MODID, templatePrefix = "chance")
public class ClientLanguageNameTests {

    @GameTest(template = "palladium", timeoutTicks = 800)
    public static void reportNamesFollowTheClientLanguage(GameTestHelper helper) {
        CyclicGrowthTests.Line line = new CyclicGrowthTests.Line(helper, Blocks.stained_glass_pane, 0, 0);
        helper.startSequence()
            .thenWaitUntil("wait for the ME network and the CPU", 120, line::assertReady)
            .thenExecute("install the growth and the conversion pattern", () -> {
                line.setting(ae(line.a, 1));
                line.cyclic.getPatterns()
                    .setInventorySlotContents(
                        0,
                        PalladiumLineTests.Line.pattern(
                            new IAEStack<?>[] { ae(line.a, 1), ae(line.b, 1) },
                            new IAEStack<?>[] { ae(line.a, 2) },
                            false));
                line.cyclic.getPatterns()
                    .setInventorySlotContents(
                        4,
                        PalladiumLineTests.Line.pattern(
                            new IAEStack<?>[] { ae(line.a, 1), ae(line.d, 1) },
                            new IAEStack<?>[] { ae(line.c, 1) },
                            false));
            })
            .thenWaitUntil(
                "wait for the balancing",
                600,
                () -> helper.assertTrue(line.offered(), "The cycle should offer C" + line.why()))
            .thenExecute("read the report in another language", () -> {
                String report = call(line.cyclic, "report", 0), row = call(line.cyclic, "rowLine", 0, 0);
                for (ItemStack s : new ItemStack[] { line.a, line.b, line.c, line.d }) {
                    helper.assertFalse(
                        report.contains(s.getDisplayName()),
                        "The server should not write the name " + s.getDisplayName() + " into the report");
                }
                helper.assertFalse(row.contains(line.a.getDisplayName()), "The server should not write names into the row");
                String english = decode(report);
                for (ItemStack s : new ItemStack[] { line.a, line.b, line.c, line.d }) {
                    helper.assertTrue(english.contains(s.getDisplayName()), "The report should name " + s.getDisplayName() + ": " + english);
                }

                in(line.a.getUnlocalizedName() + ".name", "白色玻璃板", () -> {
                    helper.assertTrue(decode(report).contains(" 白色玻璃板"), "The report should use the client's name: " + decode(report));
                    helper.assertTrue(decode(row).startsWith("白色玻璃板"), "The row should use the client's name: " + decode(row));
                });
            })
            .thenSucceed();
    }

    @GameTest(template = "sifter", timeoutTicks = 20)
    public static void bufferWailaNamesFollowTheClientLanguage(GameTestHelper helper) {
        helper.startSequence()
            .thenExecute("read the Waila text of a filled buffer in another language", () -> {
                IGregTechTileEntity te = ChancePatternTests.place(
                    helper,
                    ChancePatternTests.HATCH,
                    Config.metaTileEntityOffset + Registration.BufferedDualInputHatchOffset,
                    ForgeDirection.WEST);
                BufferedDualInputHatch hatch = helper.assertInstanceOf(
                    BufferedDualInputHatch.class,
                    te.getMetaTileEntity(),
                    "The buffered hatch should be placed");
                ItemStack wool = new ItemStack(Blocks.wool, 1, 14);
                Object buffer = hatch.inv0.get(0);
                ((IAEItemStack[]) LongInputBufferTests.field(buffer, "mStoredItemInternalSingle"))[0] = AEItemStack.create(wool)
                    .setStackSize(5);
                ((IAEFluidStack[]) LongInputBufferTests.field(buffer, "mStoredFluidInternalSingle"))[0] = AEFluidStack
                    .create(new FluidStack(FluidRegistry.WATER, 250));

                NBTTagCompound data = sent(helper, te);
                List<String> english = waila(hatch, te, data);
                helper.assertTrue(english.contains(" #0:" + wool.getDisplayName() + "x5"), "The item should be listed: " + english);
                helper.assertTrue(english.contains(" #0:Waterx250"), "The fluid should be listed: " + english);
                in(wool.getUnlocalizedName() + ".name", "红色羊毛", () -> in("tile.water.name", "水", () -> {
                    List<String> tip = waila(hatch, te, data);
                    helper.assertTrue(tip.contains(" #0:红色羊毛x5"), "The item should have the client's name: " + tip);
                    helper.assertTrue(tip.contains(" #0:水x250"), "The fluid should have the client's name: " + tip);
                }));
            })
            .thenSucceed();
    }

    /** A slave names its master: after the machine the master feeds, after the master itself, or as the player named it. */
    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void slaveWailaNamesFollowTheClientLanguage(GameTestHelper helper) {
        int[] slaves = { Registration.SlaveOffset, Registration.MappingSlaveOffset, Registration.PatternMappingSlaveOffset,
            Registration.SlaveBusOffset, Registration.SlaveHatchOffset };
        helper.startSequence()
            .thenExecute("read the Waila text of every slave in another language", () -> {
                ChancePatternTests.buildSifter(helper, true, false);
                PatternDualInputHatch inSifter = helper.assertInstanceOf(
                    PatternDualInputHatch.class,
                    helper.gtnh()
                        .metaTileEntity(ChancePatternTests.HATCH),
                    "The pattern hatch should be placed");
                TestPos alone = at(3, 3, 3), pos = at(4, 3, 3);
                IGregTechTileEntity buffered = ChancePatternTests
                    .place(helper, alone, Config.metaTileEntityOffset + Registration.BufferedDualInputHatchOffset, ForgeDirection.WEST);
                ItemStack sifter = ItemList.LargeSifter.get(1), hatch = buffered.getMetaTileEntity()
                    .getStackForm(1);

                for (int offset : slaves) {
                    IGregTechTileEntity te = ChancePatternTests
                        .place(helper, pos, Config.metaTileEntityOffset + offset, ForgeDirection.WEST);
                    String what = te.getMetaTileEntity()
                        .getClass()
                        .getSimpleName();
                    named(helper, te, inSifter.getBaseMetaTileEntity(), sifter, what + " of a hatch in a sifter");
                    named(helper, te, buffered, hatch, what + " of a hatch without a machine");

                    inSifter.setCustomName("我的 Hatch");
                    link(te, inSifter.getBaseMetaTileEntity());
                    List<String> tip = waila((MetaTileEntity) te.getMetaTileEntity(), te, sent(helper, te));
                    helper.assertTrue(tip.contains(gold("我的 Hatch")), what + " should keep a custom name: " + tip);
                    inSifter.setCustomName(null);
                }
            })
            .thenSucceed();
    }

    private static void named(GameTestHelper helper, IGregTechTileEntity slave, IGregTechTileEntity master,
        ItemStack name, String what) {
        link(slave, master);
        NBTTagCompound data = sent(helper, slave);
        MetaTileEntity mte = (MetaTileEntity) slave.getMetaTileEntity();
        List<String> english = waila(mte, slave, data);
        helper.assertTrue(english.contains(gold(name.getDisplayName())), what + " should show " + name.getDisplayName() + ": " + english);
        in(GregTechAPI.METATILEENTITIES[name.getItemDamage()].getLocalNameKey(), "主仓名", () -> {
            List<String> tip = waila(mte, slave, data);
            helper.assertTrue(tip.contains(gold("主仓名")), what + " should show the client's name: " + tip);
        });
    }

    private static String gold(String name) {
        return EnumChatFormatting.GOLD + name + EnumChatFormatting.RESET;
    }

    private static void link(IGregTechTileEntity slave, IGregTechTileEntity master) {
        try {
            Method m = slave.getMetaTileEntity()
                .getClass()
                .getDeclaredMethod("trySetMasterFromCoord", int.class, int.class, int.class);
            m.setAccessible(true);
            if (m.invoke(slave.getMetaTileEntity(), master.getXCoord(), (int) master.getYCoord(), master.getZCoord()) == null)
                throw new AssertionError(slave.getMetaTileEntity() + " should link to " + master.getMetaTileEntity());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** What the server sends when a player looks at the machine. */
    private static NBTTagCompound sent(GameTestHelper helper, IGregTechTileEntity te) {
        World world = helper.getWorld();
        FakePlayer player = new FakePlayer((WorldServer) world, new GameProfile(UUID.randomUUID(), "WailaTest"));
        NBTTagCompound data = new NBTTagCompound();
        ((MetaTileEntity) te.getMetaTileEntity())
            .getWailaNBTData(player, (TileEntity) te, data, world, te.getXCoord(), te.getYCoord(), te.getZCoord());
        return data;
    }

    /** The lines the client shows for data the server sent. */
    private static List<String> waila(MetaTileEntity hatch, IGregTechTileEntity te, NBTTagCompound data) {
        List<String> tip = new ArrayList<>();
        ClassLoader loader = IWailaDataAccessor.class.getClassLoader();
        IWailaDataAccessor accessor = (IWailaDataAccessor) Proxy
            .newProxyInstance(loader, new Class<?>[] { IWailaDataAccessor.class }, (proxy, method, args) -> {
                if (method.getName()
                    .equals("getNBTData")) return data;
                if (method.getName()
                    .equals("getTileEntity")) return te;
                if (method.getName()
                    .equals("getSide")) return ForgeDirection.WEST;
                throw new UnsupportedOperationException(method.getName());
            });
        IWailaConfigHandler config = (IWailaConfigHandler) Proxy
            .newProxyInstance(loader, new Class<?>[] { IWailaConfigHandler.class }, (proxy, method, args) -> {
                throw new UnsupportedOperationException(method.getName());
            });
        hatch.getWailaBody(null, tip, accessor, config);
        return tip;
    }

    @GameTest(template = "sifter", timeoutTicks = 20)
    public static void tokensNameTheSameStack(GameTestHelper helper) {
        helper.startSequence()
            .thenExecute("resolve tokens of items and fluids", () -> {
                ItemStack renamed = new ItemStack(Items.stick);
                renamed.setStackDisplayName("改名 + 100%");
                ItemStack circuit = ItemProgrammingCircuit.wrap(GTUtility.getIntegratedCircuit(3));
                ItemStack plain = new ItemStack(Blocks.wool, 1, 14);
                for (ItemStack s : new ItemStack[] { renamed, circuit, plain }) {
                    String token = StackNameTokens.of(s);
                    helper.assertFalse(token.contains(s.getDisplayName()), "A token should not hold the name " + s.getDisplayName());
                    helper.assertEquals("2 " + s.getDisplayName() + " + ", StackNameTokens.resolve("2 " + token + " + "), "Resolved item name");
                }

                FluidStack water = new FluidStack(FluidRegistry.WATER, 1000);
                String token = StackNameTokens.of(water);
                helper.assertEquals(water.getLocalizedName(), StackNameTokens.resolve(token), "Resolved fluid name");
                in("tile.water.name", "水水", () -> {
                    helper.assertEquals("水水", StackNameTokens.resolve(token), "Fluid name in another language");
                });

                ItemStack big = new ItemStack(Items.stick);
                byte[] noise = new byte[4096];
                new java.util.Random(1).nextBytes(noise);
                NBTTagCompound tag = new NBTTagCompound();
                tag.setByteArray("noise", noise);
                big.setTagCompound(tag);
                helper.assertEquals(big.getDisplayName(), StackNameTokens.of(big), "Large NBT should fall back to the server's name");

                String cut = StackNameTokens.of(plain);
                helper.assertEquals("a ?", StackNameTokens.resolve("a " + cut.substring(0, cut.length() - 2)), "A token cut off by the sync limit");
            })
            .thenSucceed();
    }

    /** Runs with one translation replaced, as on a client with another language. */
    private static void in(String key, String name, Runnable check) {
        String before = StatCollector.translateToLocal(key);
        translate(key, name);
        try {
            check.run();
        } finally {
            translate(key, before);
        }
    }

    private static void translate(String key, String name) {
        StringTranslate.inject(new ByteArrayInputStream((key + "=" + name + "\n").getBytes(StandardCharsets.UTF_8)));
    }

    private static String decode(String s) {
        try {
            Method m = CyclicPatternDualInputHatch.class.getDeclaredMethod("decode", String.class);
            m.setAccessible(true);
            return (String) m.invoke(null, s);
        } catch (InvocationTargetException e) {
            throw new AssertionError(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static String call(CyclicPatternDualInputHatch hatch, String name, int... args) {
        try {
            Class<?>[] types = new Class<?>[args.length];
            Object[] values = new Object[args.length];
            for (int i = 0; i < args.length; i++) {
                types[i] = int.class;
                values[i] = args[i];
            }
            Method m = CyclicPatternDualInputHatch.class.getDeclaredMethod(name, types);
            m.setAccessible(true);
            return (String) m.invoke(hatch, values);
        } catch (InvocationTargetException e) {
            throw new AssertionError(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
