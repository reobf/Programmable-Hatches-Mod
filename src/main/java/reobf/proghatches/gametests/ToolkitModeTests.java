package reobf.proghatches.gametests;

import java.util.Map;
import java.util.UUID;

import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StringTranslate;
import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;
import com.mojang.authlib.GameProfile;

import baubles.api.BaublesApi;
import reobf.proghatches.item.ItemProgrammingToolkit;
import reobf.proghatches.main.MyMod;
import reobf.proghatches.net.ModeSwitchedMessage;
import reobf.proghatches.net.SwitchModeMessage;

/** The server's half of switching a programming toolkit by a click in a GUI or by the hotkey. */
@GameTestHolder(value = MyMod.MODID, templatePrefix = "chance")
public class ToolkitModeTests {

    private static final int BAUBLE = ItemProgrammingToolkit.FIRST_BAUBLE;

    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void aClickSwitchesThatToolkitOnly(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack first = toolkit(1), last = toolkit(1), worn = toolkit(1);
        player.inventory.mainInventory[0] = first;
        player.inventory.mainInventory[35] = last;
        BaublesApi.getBaubles(player).setInventorySlotContents(2, worn);
        helper.assertEquals(35, ItemProgrammingToolkit.slotOf(player, last), "The slot of the clicked toolkit");
        helper.assertEquals(BAUBLE + 2, ItemProgrammingToolkit.slotOf(player, worn), "The slot of the worn toolkit");
        helper.assertEquals(
            ItemProgrammingToolkit.NO_SLOT,
            ItemProgrammingToolkit.slotOf(player, toolkit(1)),
            "One that is not the player's");

        for (int mode : new int[] { 2, 0, 1, 2 }) switched(helper, player, 35, 35, mode);
        switched(helper, player, BAUBLE + 2, BAUBLE + 2, 2);
        helper.assertEquals(1, first.getItemDamage(), "The first toolkit was never clicked");
        helper.assertEquals(2, last.getItemDamage(), "The last toolkit");
        helper.assertEquals(2, worn.getItemDamage(), "The worn toolkit");
        helper.succeed();
    }

    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void theHotkeyTakesAWornToolkitFirst(GameTestHelper helper) {
        FakePlayer player = player(helper);
        IInventory baubles = BaublesApi.getBaubles(player);
        player.inventory.mainInventory[7] = toolkit(0);
        player.inventory.mainInventory[20] = toolkit(2);
        baubles.setInventorySlotContents(1, toolkit(1));
        switched(helper, player, ItemProgrammingToolkit.NO_SLOT, BAUBLE + 1, 2);
        baubles.setInventorySlotContents(1, null);
        switched(helper, player, ItemProgrammingToolkit.NO_SLOT, 7, 1);
        helper.assertEquals(2, player.inventory.mainInventory[20].getItemDamage(), "The second toolkit carried");
        helper.succeed();
    }

    /** The slot comes from the client. */
    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void slotsWithoutAToolkitSwitchNothing(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.assertNull(
            SwitchModeMessage.switchMode(player, ItemProgrammingToolkit.NO_SLOT),
            "The hotkey without a toolkit");
        ItemStack stone = new ItemStack(Blocks.stone), kit = toolkit(1);
        player.inventory.mainInventory[5] = stone;
        player.inventory.mainInventory[6] = kit;
        int end = BAUBLE + BaublesApi.getBaubles(player).getSizeInventory();
        for (int slot : new int[] { Integer.MIN_VALUE, -2, 4, 5, 36, 99, BAUBLE, end, Integer.MAX_VALUE })
            helper.assertNull(SwitchModeMessage.switchMode(player, slot), "Slot " + slot);
        helper.assertEquals(0, stone.getItemDamage(), "Stone has no modes");
        helper.assertEquals(1, kit.getItemDamage(), "The toolkit was not asked for");
        helper.succeed();
    }

    /** The first line of the tooltip's texts says how many follow. */
    @GameTest(template = "sifter", timeoutTicks = 100)
    public static void theTooltipIsCompleteInEveryLanguage(GameTestHelper helper) {
        for (String lang : new String[] { "zh_CN", "en_US", "ru_RU" }) {
            Map<String, String> texts = StringTranslate
                .parseLangFile(MyMod.class.getResourceAsStream("/assets/proghatches/lang/" + lang + ".lang"));
            String key = "item.prog_toolkit.name.tooltip";
            int lines = 0;
            while (texts.containsKey(key + "." + lines)) lines++;
            helper.assertEquals(lines + "", texts.get(key), "Lines of the tooltip in " + lang);
        }
        helper.succeed();
    }

    private static void switched(GameTestHelper helper, FakePlayer player, int asked, int slot, int mode) {
        ModeSwitchedMessage answer = SwitchModeMessage.switchMode(player, asked);
        helper.assertNotNull(answer, "Slot " + asked + " has a toolkit");
        helper.assertEquals(slot, answer.slot, "The slot in the answer");
        helper.assertEquals(mode, answer.mode, "The mode in the answer");
        helper.assertEquals(
            mode,
            ItemProgrammingToolkit.toolkitIn(player, slot)
                .getItemDamage(),
            "The mode of the toolkit");
    }

    private static ItemStack toolkit(int mode) {
        return new ItemStack(MyMod.toolkit, 1, mode);
    }

    /** Baubles keeps its slots by the player's name. */
    private static FakePlayer player(GameTestHelper helper) {
        UUID id = UUID.randomUUID();
        return new FakePlayer(helper.getWorld(), new GameProfile(id, id.toString()));
    }
}
