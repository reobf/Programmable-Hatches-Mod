package reobf.proghatches.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import org.lwjgl.input.Keyboard;

import codechicken.nei.guihook.GuiContainerManager;
import codechicken.nei.guihook.IContainerInputHandler;
import codechicken.nei.guihook.IContainerSlotClickHandler;
import codechicken.nei.guihook.IContainerTooltipHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import reobf.proghatches.item.ItemProgrammingToolkit;
import reobf.proghatches.keybinding.KeyBindings;
import reobf.proghatches.lang.LangManager;
import reobf.proghatches.main.MyMod;
import reobf.proghatches.net.SwitchModeMessage;

/**
 * Switches the mode of the programming toolkit while a GUI is open: with a right click on it and with its hotkey.
 * NEI passes on the clicks and keys of every container GUI, those of ModularUI 1 and 2 included. It does not catch
 * what is thrown here.
 */
@SideOnly(Side.CLIENT)
public class ToolkitGuiInput implements IContainerSlotClickHandler, IContainerInputHandler, IContainerTooltipHandler {

    public static void register() {
        ToolkitGuiInput input = new ToolkitGuiInput();
        GuiContainerManager.addSlotClickHandler(input);
        GuiContainerManager.addInputHandler(input);
        GuiContainerManager.addTooltipHandler(input);
    }

    /** Toolkits do not stack, so all that a right click loses is a second way to pick one up. */
    @Override
    public boolean handleSlotClick(GuiContainer gui, int slotIndex, int button, Slot slot, int type, boolean consumed) {
        if (consumed || button != 1 || type != 0 || slot == null) return consumed;
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player.inventory.getItemStack() != null) return false;
        ItemStack stack = slot.getStack();
        if (stack == null || !(stack.getItem() instanceof ItemProgrammingToolkit)) return false;
        int carried = ItemProgrammingToolkit.slotOf(player, stack);
        // one in a chest has no effect, it is picked up as ever
        if (carried == ItemProgrammingToolkit.NO_SLOT) return false;
        MyMod.net.sendToServer(new SwitchModeMessage(carried));
        return true;
    }

    /** Without a toolkit the key is left to whatever else it does in a GUI. */
    private static boolean isHotkey(int keyCode) {
        return keyCode != Keyboard.KEY_NONE && keyCode == KeyBindings.key.getKeyCode()
            && ItemProgrammingToolkit.slotOf(Minecraft.getMinecraft().thePlayer, null)
                != ItemProgrammingToolkit.NO_SLOT;
    }

    /** Text fields come first, and so do NEI's hotkeys for what is under the mouse. */
    @Override
    public boolean lastKeyTyped(GuiContainer gui, char keyChar, int keyCode) {
        if (!isHotkey(keyCode)) return false;
        // GUIs with a text field repeat a key that is held down
        if (!Keyboard.isRepeatEvent()) MyMod.net.sendToServer(new SwitchModeMessage());
        return true;
    }

    /** The hotkey can be a mouse button as well, but the GUIs need the left and the right one. */
    @Override
    public boolean mouseClicked(GuiContainer gui, int mousex, int mousey, int button) {
        if (button < 2 || !isHotkey(button - 100)) return false;
        MyMod.net.sendToServer(new SwitchModeMessage());
        return true;
    }

    /** A GUI darkens the chat behind it, so the new mode shows at the mouse for two seconds as well. */
    @Override
    public List<String> handleItemTooltip(GuiContainer gui, ItemStack stack, int mousex, int mousey,
        List<String> lines) {
        // a toolkit says its mode itself
        if (stack != null && stack.getItem() instanceof ItemProgrammingToolkit) return lines;
        if (MyMod.ticker - ItemProgrammingToolkit.switchedTick < 80) lines.add(
            LangManager
                .translateToLocal("proghatch.keybinding.kit.switch.mode." + ItemProgrammingToolkit.switchedMode));
        return lines;
    }

    @Override
    public void beforeSlotClick(GuiContainer gui, int slotIndex, int button, Slot slot, int type) {}

    @Override
    public void afterSlotClick(GuiContainer gui, int slotIndex, int button, Slot slot, int type) {}

    @Override
    public boolean keyTyped(GuiContainer gui, char keyChar, int keyCode) {
        return false;
    }

    @Override
    public void onKeyTyped(GuiContainer gui, char keyChar, int keyCode) {}

    @Override
    public void onMouseClicked(GuiContainer gui, int mousex, int mousey, int button) {}

    @Override
    public void onMouseUp(GuiContainer gui, int mousex, int mousey, int button) {}

    @Override
    public boolean mouseScrolled(GuiContainer gui, int mousex, int mousey, int scrolled) {
        return false;
    }

    @Override
    public void onMouseScrolled(GuiContainer gui, int mousex, int mousey, int scrolled) {}

    @Override
    public void onMouseDragged(GuiContainer gui, int mousex, int mousey, int button, long heldTime) {}
}
