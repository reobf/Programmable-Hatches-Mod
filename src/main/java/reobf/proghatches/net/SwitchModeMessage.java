package reobf.proghatches.net;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import baubles.common.network.PacketHandler;
import baubles.common.network.PacketSyncBauble;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;
import reobf.proghatches.item.ItemProgrammingToolkit;
import reobf.proghatches.main.MyMod;

/**
 * Asks for the next mode of a programming toolkit that the player carries. Only the server changes it, the client
 * learns the new mode from {@link ModeSwitchedMessage}.
 */
public class SwitchModeMessage implements IMessage {

    private int slot;

    /** The hotkey: whichever toolkit {@link ItemProgrammingToolkit#slotOf} finds first. */
    public SwitchModeMessage() {
        this(ItemProgrammingToolkit.NO_SLOT);
    }

    public SwitchModeMessage(int slot) {
        this.slot = slot;
    }

    /** The answer to the client, or null if there is no toolkit. */
    public static ModeSwitchedMessage switchMode(EntityPlayer player, int slot) {
        if (slot == ItemProgrammingToolkit.NO_SLOT) slot = ItemProgrammingToolkit.slotOf(player, null);
        ItemStack toolkit = ItemProgrammingToolkit.toolkitIn(player, slot);
        if (toolkit == null) return null;
        toolkit.setItemDamage((toolkit.getItemDamage() + 1) % ItemProgrammingToolkit.maxModes);
        return new ModeSwitchedMessage(slot, toolkit.getItemDamage());
    }

    public static class Handler implements IMessageHandler<SwitchModeMessage, SwitchModeMessage> {

        @Override
        public SwitchModeMessage onMessage(SwitchModeMessage message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            ModeSwitchedMessage answer = switchMode(player, message.slot);
            if (answer == null) return null;
            // no GUI but the baubles page tells the client what lies in a bauble slot
            int bauble = answer.slot - ItemProgrammingToolkit.FIRST_BAUBLE;
            if (bauble >= 0) PacketHandler.INSTANCE.sendTo(new PacketSyncBauble(player, bauble), player);
            MyMod.net.sendTo(answer, player);
            return null;
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        slot = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(slot);
    }
}
