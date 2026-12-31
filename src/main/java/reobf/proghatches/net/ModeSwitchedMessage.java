package reobf.proghatches.net;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import reobf.proghatches.item.ItemProgrammingToolkit;

/** The new mode of a programming toolkit, see {@link SwitchModeMessage}. */
public class ModeSwitchedMessage implements IMessage {

    /** A chat line with this id replaces the one before. */
    private static final int CHAT_LINE = "proghatch.keybinding.kit.switch".hashCode();

    public int slot, mode;

    public ModeSwitchedMessage() {}

    public ModeSwitchedMessage(int slot, int mode) {
        this.slot = slot;
        this.mode = mode;
    }

    public interface I {

        public default ModeSwitchedMessage onMessage(ModeSwitchedMessage message, MessageContext ctx) {
            return null;
        }
    }

    public static class Handler implements I, IMessageHandler<ModeSwitchedMessage, ModeSwitchedMessage> {

        @SideOnly(Side.CLIENT)
        @Override
        public ModeSwitchedMessage onMessage(ModeSwitchedMessage message, MessageContext ctx) {
            Minecraft mc = Minecraft.getMinecraft();
            // while NEI shows a recipe the client drops the updates of the inventory, so it changes its own copy
            ItemStack toolkit = ItemProgrammingToolkit.toolkitIn(mc.thePlayer, message.slot);
            if (toolkit != null) toolkit.setItemDamage(message.mode);
            ItemProgrammingToolkit.switched(message.mode);
            mc.ingameGUI.getChatGUI()
                .printChatMessageWithOptionalDeletion(
                    new ChatComponentTranslation("proghatch.keybinding.kit.switch.mode." + message.mode),
                    CHAT_LINE);
            return null;
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        slot = buf.readInt();
        mode = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(slot);
        buf.writeInt(mode);
    }
}
