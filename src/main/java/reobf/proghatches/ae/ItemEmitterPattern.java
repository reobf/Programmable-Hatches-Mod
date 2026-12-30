package reobf.proghatches.ae;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.IItemRenderer.ItemRenderType;
import net.minecraftforge.client.IItemRenderer.ItemRendererHelper;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.GuiData;
import com.cleanroommc.modularui.factory.ItemGuiFactory;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.utils.item.ItemStackHandler;
import com.cleanroommc.modularui.value.sync.LongSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.PhantomItemSlotSH;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.PhantomItemSlot;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.glodblock.github.common.item.ItemFluidDrop;
import com.glodblock.github.common.item.ItemFluidPacket;

import appeng.api.implementations.ICraftingPatternItem;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.items.misc.ItemEncodedPattern;
import appeng.util.Platform;
import appeng.util.item.AEItemStack;
import gregtech.api.util.GTUtility;
import reobf.proghatches.util.IPHGuiHolder;
import reobf.proghatches.util.PHGuis;


public class ItemEmitterPattern extends ItemEncodedPattern implements ICraftingPatternItem, IPHGuiHolder<GuiData> {

    public ItemEmitterPattern() {
        super();
        if (Platform.isClient()) {
            MinecraftForgeClient.registerItemRenderer(this, new ItemEmitterPatternRenderer());
        }
    }

    public static class ItemEmitterPatternRenderer implements IItemRenderer {

        private final RenderItem ri = new RenderItem();
        private boolean recursive = false;

        @Override
        public boolean handleRenderType(final ItemStack item, final ItemRenderType type) {
            final boolean isShiftHeld = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT)
                || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);

            if (!this.recursive && type == IItemRenderer.ItemRenderType.INVENTORY && isShiftHeld) {
                final ItemEmitterPattern iep = (ItemEmitterPattern) item.getItem();

                if (iep.getOutput(item) != null) {
                    return true;
                }
            }

            return false;
        }

        @Override
        public boolean shouldUseRenderHelper(final ItemRenderType type, final ItemStack item,
            final ItemRendererHelper helper) {
            return false;
        }

        @Override
        public void renderItem(final ItemRenderType type, final ItemStack item, final Object... data) {
            this.recursive = true;

            final ItemEmitterPattern iep = (ItemEmitterPattern) item.getItem();
            final ItemStack is = iep.getOutput(item);
            final Minecraft mc = Minecraft.getMinecraft();

            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LIGHTING_BIT);
            RenderHelper.enableGUIStandardItemLighting();
            this.ri.renderItemAndEffectIntoGUI(mc.fontRenderer, mc.getTextureManager(), is, 0, 0);
            RenderHelper.disableStandardItemLighting();
            GL11.glPopAttrib();

            this.recursive = false;
        }
    }

    @Override
    public ItemStack onItemRightClick(ItemStack itemStackIn, World worldIn, EntityPlayer player) {
        if (itemStackIn.stackSize > 1) {
            return itemStackIn;
        }

        if (player instanceof EntityPlayerMP) ItemGuiFactory.INSTANCE.open((EntityPlayerMP) player);
        return itemStackIn;
    }

    public ItemStack getOutput(ItemStack item) {

        ICraftingPatternDetails k = getPatternForItem(item, null);

        if (k != null) return k.getOutput(null, null);
        return null;
    }

    @Override
    public ICraftingPatternDetails getPatternForItem(ItemStack is, World w) {
        NBTTagCompound tag = is.getTagCompound();
        if (tag != null) {

            ItemStack isx = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("out"));
            if (isx != null) return new EmitterPattern(
                is,
                AEItemStack.create(isx)
                    .setStackSize(amount(tag)));
        }

        return null;
    }

    /** At least one, also in a pattern that has nothing but its output marked. */
    private static long amount(NBTTagCompound tag) {
        return Math.max(1, tag.getLong("num"));
    }

    /** Marks what the crafting CPU waits for and how much of it, both are kept in the pattern in the player's hand. */
    @Override
    public ModularPanel buildUI(GuiData data, PanelSyncManager syncManager, UISettings settings) {
        settings.canInteractWith(player -> isPattern(player.getHeldItem()));
        LongSyncValue amount = new LongSyncValue(() -> amount(tag(data, false)), v -> tag(data, true).setLong("num", v));
        syncManager.syncValue("amount", amount);
        ItemStackHandler output = new ItemStackHandler() {

            @Override
            public ItemStack getStackInSlot(int slot) {
                return ItemStack.loadItemStackFromNBT(tag(data, false).getCompoundTag("out"));
            }

            @Override
            public void setStackInSlot(int slot, ItemStack stack) {
                if (stack == null) tag(data, false).removeTag("out");
                else tag(data, true).setTag("out", stack.writeToNBT(new NBTTagCompound()));
            }
        };
        ModularPanel panel = PHGuis.panel("emitter_pattern", IKey.lang("item.proghatches.emitterpattern.name"), 18);
        panel.child(new PhantomItemSlot().syncHandler(new PhantomItemSlotSH(new ModularSlot(output, 0)) {

            @Override
            protected void phantomClick(MouseData mouseData, ItemStack cursorStack) {
                getSlot().putStack(GTUtility.copyAmount(1, asFluidDrop(cursorStack)));
            }

            @Override
            protected void phantomScroll(MouseData mouseData) {}
        })
            .pos(7, 18));
        panel.child(
            PHGuis.number(amount, 1, Long.MAX_VALUE)
                .pos(29, 18)
                .size(100, 18));
        return panel;
    }

    private boolean isPattern(ItemStack stack) {
        return stack != null && stack.getItem() == this;
    }

    /**
     * What the pattern in the hand is set to; nothing is kept when the player holds something else by now.
     *
     * @param write gives a new pattern a tag; without one it stacks with other new ones
     */
    private NBTTagCompound tag(GuiData data, boolean write) {
        ItemStack pattern = data.getMainHandItem();
        if (!isPattern(pattern) || !write && !pattern.hasTagCompound()) return new NBTTagCompound();
        if (!pattern.hasTagCompound()) pattern.setTagCompound(new NBTTagCompound());
        return pattern.getTagCompound();
    }

    /** Patterns ask for a fluid by its drop. */
    private static ItemStack asFluidDrop(ItemStack stack) {
        if (stack == null) return null;
        FluidStack fluid = stack.getItem() instanceof ItemFluidPacket ? ItemFluidPacket.getFluidStack(stack)
            : GTUtility.getFluidFromDisplayStack(stack);
        return fluid == null ? stack : ItemFluidDrop.newStack(GTUtility.copyAmount(1, fluid));
    }

    @Override
    public void addCheckedInformation(ItemStack p_77624_1_, EntityPlayer p_77624_2_, List p_77624_3_,
        boolean p_77624_4_) {
        p_77624_3_.add(StatCollector.translateToLocal("item.emitterpattern.name.tooltip.0"));
        p_77624_3_.add(StatCollector.translateToLocal("item.emitterpattern.name.tooltip.1"));
        p_77624_3_.add(StatCollector.translateToLocal("item.emitterpattern.name.tooltip.2"));
        p_77624_3_.add(StatCollector.translateToLocal("item.emitterpattern.name.tooltip.3"));
    }
}
