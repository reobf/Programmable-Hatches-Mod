package reobf.proghatches.item;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingEvent.LivingUpdateEvent;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.factory.GuiData;
import com.cleanroommc.modularui.factory.ItemGuiFactory;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.item.ItemStackHandler;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;

import baubles.api.BaubleType;
import baubles.api.BaublesApi;
import baubles.api.IBauble;
import baubles.common.network.PacketHandler;
import baubles.common.network.PacketSyncBauble;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import reobf.proghatches.lang.LangManager;
import reobf.proghatches.main.MyMod;
import reobf.proghatches.util.IPHGuiHolder;
import reobf.proghatches.util.PHGuis;
import tconstruct.armor.player.TPlayerStats;

public class ItemProgrammingToolkit extends Item implements IPHGuiHolder<GuiData>, IBauble,IDefaultRunnable
// ,IAccessory

// ,IBaubleExpanded
{

    IIcon[] icons = new IIcon[16];

    @Override
    public boolean getHasSubtypes() {
        // TODO Auto-generated method stub
        return true;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerIcons(IIconRegister register) {
        icons[0] = register.registerIcon("proghatches:toolkit0");
        icons[1] = register.registerIcon("proghatches:toolkit1");
        icons[2] = register.registerIcon("proghatches:toolkit2");
        // super.registerIcons(register);
    }

    @SideOnly(Side.CLIENT)
    public IIcon getIconFromDamage(int p_77617_1_) {
        // Issue #335. The damage is not guaranteed to be a real mode: PH's own GT recipes list the
        // toolkit as a catalyst with OreDictionary.WILDCARD_VALUE (32767, "any mode"), and anything that
        // turns such a recipe-side stack into a concrete item - the Recipe Filter CRIB used to - ends up
        // rendering it. Only modes 0..2 have an icon (the rest of the 16 slots are null), so fall back to
        // icon 0 for an out-of-range value AND for an unregistered slot. Same guard GT uses in
        // ItemIntegratedCircuit#getIconFromDamage.
        IIcon icon = p_77617_1_ >= 0 && p_77617_1_ < this.icons.length ? this.icons[p_77617_1_] : null;
        return icon != null ? icon : this.icons[0];
    }

    {
        this.maxStackSize = 1;
    }

    @SideOnly(Side.CLIENT)
    public static boolean holding() {
    	MyMod.LOG.info("holding?:"+lastholdingtick+" "+MyMod.ticker);
        return Math.abs(lastholdingtick -  MyMod.ticker) <= 10;
    }

    @SideOnly(Side.CLIENT)
    public static boolean addEmptyProgCiruit() {
    	MyMod.LOG.info("Add empty?:"+mode);
        return mode == 2;
    }

    public static long lastholdingtick;
    public static int mode;

    /** The last mode that the server switched to by a click in a GUI or by the hotkey, and when. */
    public static int switchedMode;
    public static long switchedTick;

    /** The client learned a new mode. It counts at once: {@link #holding()} would stay true for 10 ticks. */
    @SideOnly(Side.CLIENT)
    public static void switched(int newMode) {
        mode = switchedMode = newMode;
        switchedTick = MyMod.ticker;
        lastholdingtick = newMode > 0 ? MyMod.ticker : MyMod.ticker - 11;
    }

    /** Slots of a player that a toolkit works in: from 0 on the inventory, from here on the bauble slots. */
    public static final int FIRST_BAUBLE = 100;
    public static final int NO_SLOT = -1;

    /** The toolkit in that slot, or null. The number may come from a client, so it can be anything. */
    public static ItemStack toolkitIn(EntityPlayer player, int slot) {
        ItemStack stack = null;
        if (slot >= FIRST_BAUBLE) {
            IInventory baubles = BaublesApi.getBaubles(player);
            if (slot - FIRST_BAUBLE < baubles.getSizeInventory()) stack = baubles.getStackInSlot(slot - FIRST_BAUBLE);
        } else if (slot >= 0 && slot < player.inventory.mainInventory.length) {
            stack = player.inventory.mainInventory[slot];
        }
        return stack != null && stack.getItem() instanceof ItemProgrammingToolkit ? stack : null;
    }

    /** The slot of this very toolkit; for null that of any toolkit, a worn one before a carried one. */
    public static int slotOf(EntityPlayer player, ItemStack toolkit) {
        int baubles = BaublesApi.getBaubles(player).getSizeInventory();
        for (int i = 0; i < baubles + player.inventory.mainInventory.length; i++) {
            int slot = i < baubles ? FIRST_BAUBLE + i : i - baubles;
            ItemStack found = toolkitIn(player, slot);
            if (found != null && (toolkit == null || found == toolkit)) return slot;
        }
        return NO_SLOT;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void run(ItemStack stack, World worldIn, Entity entityIn, int p_77663_4_, boolean p_77663_5_) {
    	if (stack.getItemDamage() > 0) 
    		if (entityIn == Minecraft.getMinecraft().thePlayer)
            {
    	lastholdingtick = MyMod.ticker;
        mode = stack.getItemDamage();
        }
    }
    
    @Override
    public void onUpdate(ItemStack stack, World worldIn, Entity entityIn, int p_77663_4_, boolean p_77663_5_) {
    	IDefaultRunnable thiz=this;
    	
    	thiz.run(stack, worldIn, entityIn, p_77663_4_, p_77663_5_);

        if (entityIn instanceof EntityPlayer) {
            if (entityIn.ticksExisted % 80 == 12) {
                EntityPlayer p = (EntityPlayer) entityIn;
                p.triggerAchievement(MyMod.achievement);
               if(p instanceof EntityPlayerMP) {
            	   		int i=0;
            	   		for(i=0;i<BaublesApi.getBaubles(p).getSizeInventory();i++) {
            	   		if(BaublesApi.getBaubles(p).getStackInSlot(i)==stack) { 
            	   			
            	   			PacketHandler.INSTANCE.sendTo(new PacketSyncBauble(p, i), (EntityPlayerMP) p);
            	   			break;
            	   		};
            	   		}
            	   		
            	   		
               
                }
            }
        }

    }

    @SuppressWarnings("unchecked")
    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack p_77624_1_, EntityPlayer p_77624_2_, List p_77624_3_, boolean p_77624_4_) {

        super.addInformation(p_77624_1_, p_77624_2_, p_77624_3_, p_77624_4_);

        switch (p_77624_1_.getItemDamage()) {

            case 0: {
                p_77624_3_.add(LangManager.translateToLocal("item.prog_toolkit.name.tooltip.mode.0"));
            }
                break;
            case 1: {
                p_77624_3_.add(LangManager.translateToLocal("item.prog_toolkit.name.tooltip.mode.1"));
            }
                break;
            case 2: {
                p_77624_3_.add(LangManager.translateToLocal("item.prog_toolkit.name.tooltip.mode.2"));
            }

        }

        int i = 0;
        while (true) {
            String k = "item.prog_toolkit.name.tooltip";
            if (LangManager.translateToLocal(k)
                .equals(
                    Integer.valueOf(i)
                        .toString())) {
                break;
            }
            String key = k + "." + i;
            String trans = LangManager.translateToLocal(key);

            p_77624_3_.add(trans);
            i++;

        }

        ;

    }

    public static int maxModes = 3;

    @Override
    public ItemStack onItemRightClick(ItemStack itemStackIn, World worldIn, EntityPlayer player) {
        if (player.isSneaking()) {

            itemStackIn.setItemDamage((itemStackIn.getItemDamage() + 1) % maxModes);

        } else if (player instanceof EntityPlayerMP) {

            ItemGuiFactory.INSTANCE.open((EntityPlayerMP) player);
        }

        return super.onItemRightClick(itemStackIn, worldIn, player);
    }

    /** Turns the item in the first slot into programming circuits, which the second slot gives without end. */
    @Override
    public ModularPanel buildUI(GuiData data, PanelSyncManager syncManager, UISettings settings) {
        ItemStackHandler input = new ItemStackHandler(), output = new ItemStackHandler();
        syncManager.onServerTick(() -> output.setStackInSlot(0, circuits(input.getStackInSlot(0))))
            .addCloseListener(player -> {
                ItemStack left = input.getStackInSlot(0);
                if (!player.worldObj.isRemote && left != null && !player.inventory.addItemStackToInventory(left))
                    player.dropPlayerItemWithRandomChoice(left, false);
            });
        ModularPanel panel = PHGuis.panel("prog_toolkit", IKey.lang("item.prog_toolkit.name"), 47);
        panel.child(
            new ItemSlot().slot(new ModularSlot(input, 0).singletonSlotGroup())
                .pos(7, 18));
        panel.child(
            UITexture.fullImage("modularui2", "gui/icons/arrow_right")
                .asWidget()
                .pos(25, 18)
                .size(18, 18));
        panel.child(
            new ItemSlot().slot(new ModularSlot(output, 0).accessibility(false, true))
                .pos(43, 18));
        panel.child(
            IKey.lang("item.prog_toolkit.name.tooltip.emptyinput")
                .asWidget()
                .pos(7, 38)
                .size(PHGuis.WIDTH, 27));
        return panel;
    }

    private static ItemStack circuits(ItemStack item) {
        if (item != null && item.getItem() == MyMod.progcircuit) item = ItemProgrammingCircuit.getCircuit(item)
            .orElse(null);
        return ItemProgrammingCircuit.wrap(item == null ? null : item.copy(), 64);
    }

    @Override
    public BaubleType getBaubleType(ItemStack itemstack) {

        return BaubleType.UNIVERSAL;
    }

    @Override
    public void onEquipped(ItemStack itemstack, EntityLivingBase player) {
        // TODO Auto-generated method stub

    }

    @Override
    public void onUnequipped(ItemStack itemstack, EntityLivingBase player) {
        // TODO Auto-generated method stub

    }

    @Override
    public boolean canEquip(ItemStack itemstack, EntityLivingBase player) {
        // TODO Auto-generated method stub
        return true;
    }

    @Override
    public boolean canUnequip(ItemStack itemstack, EntityLivingBase player) {
        // TODO Auto-generated method stub
        return true;
    }

    @Override
    public void onWornTick(ItemStack itemstack, EntityLivingBase player) {
        Object i = (Object) this;

        ((Item) i).onUpdate(itemstack, null, player, 0, false);
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public void event(LivingUpdateEvent e) {
        if (e.entityLiving != Minecraft.getMinecraft().thePlayer) {
            return;
        }

        IInventory inventory = TPlayerStats.get((EntityPlayer) e.entityLiving).armor;

        for (int i = 0; i < inventory.getSizeInventory(); i++) {

            ItemStack is = inventory.getStackInSlot(i);
            if (is != null && is.getItem() instanceof ItemProgrammingToolkit) {
                ((Item) is.getItem()).onUpdate(is, null, e.entityLiving, 0, false);
            }
        }

    }

    // {MinecraftForge.EVENT_BUS.register(this);}

    // @Override
    public boolean canEquipAccessory(ItemStack item, int slot) {

        return true;
    }

    /*
     * @Override
     * public String[] getBaubleTypes(ItemStack itemstack) {
     * // TODO Auto-generated method stub
     * return new String[]{
     * "universal"
     * };
     * }
     */
    @Override
    public boolean doesContainerItemLeaveCraftingGrid(ItemStack p_77630_1_) {
        // TODO Auto-generated method stub
        return false;
    }

    @Override
    public boolean hasContainerItem(ItemStack stack) {

        return true;
    }

    @Override
    public ItemStack getContainerItem(ItemStack itemStack) {

        return itemStack;
    }
}
