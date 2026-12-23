package reobf.proghatches.gametests;

import static reobf.proghatches.gametests.ChancePatternTests.ae;

import java.io.ByteArrayInputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import net.minecraft.util.StringTranslate;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import appeng.api.storage.data.IAEStack;
import gregtech.api.util.GTUtility;
import reobf.proghatches.gt.metatileentity.CyclicPatternDualInputHatch;
import reobf.proghatches.gt.metatileentity.util.StackNameTokens;
import reobf.proghatches.item.ItemProgrammingCircuit;
import reobf.proghatches.main.MyMod;

/**
 * The cyclic hatch writes its report on the server, which only knows English names on a dedicated server; players see
 * the names in their own language. Another language is stood in for by changing the translation before decoding.
 */
@GameTestHolder(value = MyMod.MODID, templatePrefix = "chance")
public class CyclicReportLanguageTests {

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
