package reobf.proghatches.gt.metatileentity;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.DynamicDrawable;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.drawable.GuiTextures;
import com.cleanroommc.modularui.drawable.ItemDrawable;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.RichTooltip;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.utils.fluid.FluidInteractions;
import com.cleanroommc.modularui.utils.item.ItemStackHandler;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.FluidSlotSyncHandler;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.LongSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.ParentWidget;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.PageButton;
import com.cleanroommc.modularui.widgets.PagedWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.layout.Column;
import com.cleanroommc.modularui.widgets.slot.FluidSlot;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;
import com.gtnewhorizons.modularui.common.fluid.FluidStackTank;

import gregtech.api.enums.ItemList;
import gregtech.api.enums.Materials;
import gregtech.api.enums.OrePrefixes;
import gregtech.api.modularui2.GTGuiTextures;
import gregtech.api.modularui2.GTGuis;
import gregtech.api.modularui2.common.CommonWidgets;
import gregtech.api.util.GTOreDictUnificator;
import gregtech.api.util.GTUtility;
import gregtech.common.gui.modularui.util.StockingSlot;

/**
 * The GUI of the stocking dual input hatch: a page of items, a page of fluids and a page of settings. On the first two
 * the left grid holds the marks and the right one what the network has of them.
 */
final class StockingDualInputHatchMEGui {

    private static final int SLOTS = 16;
    private static final int TAB_WIDTH = 32, TAB_HEIGHT = 28;
    /** Ticks between two looks at the network while the GUI is open. */
    private static final int REFRESH = 10;

    private final StockingDualInputHatchME hatch;
    private final BooleanSyncValue autoPull;

    StockingDualInputHatchMEGui(StockingDualInputHatchME hatch) {
        this.hatch = hatch;
        autoPull = new BooleanSyncValue(() -> hatch.autoPullItemList, hatch::setAutoPullItemList)
            .allowC2S(hatch.allowAuto);
    }

    ModularPanel build(PosGuiData data, PanelSyncManager syncManager, UISettings settings) {
        ModularPanel panel = GTGuis.mteTemplatePanelBuilder(hatch, data, syncManager, settings)
            .doesAddGregTechLogo(false)
            .doesAddGhostCircuitSlot(false)
            .build();
        syncManager.syncValue("auto_pull", autoPull);
        // the slots sync int amounts, the network can hold more
        for (int slot = 0; slot < SLOTS; slot++) {
            final int i = slot;
            syncManager.syncValue("items", i, new LongSyncValue(() -> hatch.i_client[i], v -> hatch.i_client[i] = v));
            syncManager.syncValue("fluids", i, new LongSyncValue(() -> hatch.f_client[i], v -> hatch.f_client[i] = v));
        }
        if (!syncManager.isClient()) {
            hatch.updateAllInformationSlots();
            int[] ticks = new int[1];
            syncManager.onServerTick(() -> { if (++ticks[0] % REFRESH == 0) hatch.updateAllInformationSlots(); });
        }

        int width = hatch.getGUIWidth(), height = 4 * 18 + 12;
        PagedWidget.Controller tabs = new PagedWidget.Controller();
        panel.child(
            new PagedWidget<>().controller(tabs)
                .addPage(itemPage())
                .addPage(fluidPage())
                .addPage(settingsPage(width, height))
                .pos(0, 0)
                .size(width, height));
        // the tabs stick out of the panel, NEI would put items over them
        panel.child(
            new Widget<>().pos(width - 3, 0)
                .size(TAB_WIDTH, 3 * TAB_HEIGHT)
                .excludeAreaInRecipeViewer());
        panel.child(
            new Column().coverChildren()
                .pos(width - 3, 0)
                .child(tab(tabs, 0, ItemList.Hatch_Input_Bus_ME_Advanced.get(1), "proghatch.stockingdual.tab.items"))
                .child(tab(tabs, 1, ItemList.Hatch_Input_ME_Advanced.get(1), "proghatch.stockingdual.tab.fluids"))
                .child(
                    tab(
                        tabs,
                        2,
                        GTOreDictUnificator.get(OrePrefixes.gearGt, Materials.Iron, 1),
                        "proghatch.stockingdual.tab.settings")));
        // after the pages, which would cover it
        panel.child(
            CommonWidgets.createCircuitSlot(syncManager, hatch)
                .pos(hatch.getCircuitSlotX() - 1, hatch.getCircuitSlotY() - 1));
        return panel;
    }

    private static PageButton tab(PagedWidget.Controller tabs, int page, ItemStack icon, String name) {
        return new PageButton(page, tabs).tab(GuiTextures.TAB_RIGHT, 0)
            .overlay(
                new ItemDrawable(icon).asIcon()
                    .size(18, 18))
            .tooltip(t -> t.addLine(IKey.lang(name)));
    }

    private ParentWidget<?> itemPage() {
        ParentWidget<?> page = new ParentWidget<>().coverChildren();
        ItemStackHandler marks = new ItemStackHandler(hatch.i_mark), stock = new ItemStackHandler(hatch.i_display);
        for (int slot = 0; slot < SLOTS; slot++) {
            final int i = slot;
            page.child(new StockingSlot(autoPull).slot(new ModularSlot(marks, i) {

                @Override
                public int getItemStackLimit(@NotNull ItemStack stack) {
                    return 1;
                }
            }.filter(stack -> !isMarked(stack)))
                .pos(7 + i % 4 * 18, 9 + i / 4 * 18));
            page.child(new ItemSlot() {

                @Override
                protected void drawSlotAmountText(int amount, String format) {
                    GuiDraw.drawStandardSlotAmountText(hatch.i_client[i], format, getArea());
                }

                @Override
                public void buildTooltip(ItemStack stack, RichTooltip tooltip) {
                    super.buildTooltip(stack, tooltip);
                    if (stack != null) addAmount(tooltip, "item", hatch.i_client[i]);
                }
            }.slot(new ModularSlot(stock, i).accessibility(false, false))
                .pos(97 + i % 4 * 18, 9 + i / 4 * 18)
                .background(GTGuiTextures.SLOT_ITEM_DARK));
        }
        return page;
    }

    private ParentWidget<?> fluidPage() {
        ParentWidget<?> page = new ParentWidget<>().coverChildren();
        for (int slot = 0; slot < SLOTS; slot++) {
            final int i = slot;
            page.child(new FluidSlot() {

                @Override
                protected void addToolTip(RichTooltip tooltip) {
                    FluidStack fluid = getFluidStack();
                    if (fluid == null) tooltip.addLine(IKey.lang("modularui2.fluid.empty"));
                    else tooltip.addFromFluid(fluid);
                    if (autoPull.getBoolValue()) tooltip.addLine(IKey.lang("GT5U.machines.stocking_bus.cannot_set_slot"));
                    else if (fluid != null) tooltip.addLine(IKey.lang("modularui2.fluid.phantom.clear"));
                }
            }.syncHandler(new FluidSlotSyncHandler(tank(() -> hatch.f_mark, i, 1)) {

                @Override
                public void tryScrollPhantom(MouseData mouse) {}

                @Override
                protected void tryClickPhantom(MouseData mouse, ItemStack cursor) {
                    if (mouse.mouseButton != 0 || autoPull.getBoolValue()) return;
                    FluidStack fluid = FluidInteractions.getFluidForItem(cursor);
                    if (fluid == null || !isMarked(fluid)) hatch.f_mark[i] = GTUtility.copyAmount(1, fluid);
                }
            }.phantom(true)
                .controlsAmount(false))
                .pos(7 + i % 4 * 18, 9 + i / 4 * 18)
                .backgroundOverlay(
                    new DynamicDrawable(
                        () -> autoPull.getBoolValue() ? GTGuiTextures.SLOT_FLUID_DARK : GTGuiTextures.SLOT_FLUID_STANDARD),
                    GTGuiTextures.OVERLAY_SLOT_ARROW_ME));
            page.child(new FluidSlot() {

                @Override
                public double getBaseUnitAmount(double amount) {
                    return super.getBaseUnitAmount(hatch.f_client[i]);
                }

                @Override
                protected void addToolTip(RichTooltip tooltip) {
                    FluidStack fluid = getFluidStack();
                    if (fluid == null) {
                        tooltip.addLine(IKey.lang("modularui2.fluid.empty"));
                        return;
                    }
                    tooltip.addFromFluid(fluid);
                    addAmount(tooltip, "fluid", hatch.f_client[i]);
                    addAdditionalFluidInfo(tooltip, fluid);
                }
            }.syncHandler(
                new FluidSlotSyncHandler(tank(() -> hatch.f_display, i, Integer.MAX_VALUE)).canDrainSlot(false)
                    .canFillSlot(false))
                .pos(97 + i % 4 * 18, 9 + i / 4 * 18)
                .background(GTGuiTextures.SLOT_FLUID_DARK));
        }
        return page;
    }

    private ParentWidget<?> settingsPage(int width, int height) {
        ParentWidget<?> page = new ParentWidget<>().size(width, height);
        field(page, 3, 3, "GT5U.machines.stocking_bus.refresh_time", null, Integer.MAX_VALUE, () -> hatch.interval,
            v -> hatch.interval = v);
        field(page, 3, 43, "proghatch.stockingdual.intmax", "proghatch.stockingdual.intmax.tooltips", 100,
            () -> hatch.intmaxs, v -> hatch.intmaxs = v);
        page.child(
            new ToggleButton()
                .value(
                    new BooleanSyncValue(() -> hatch.program, v -> {
                        hatch.program = v;
                        hatch.markDirty();
                    }).allowC2S())
                .overlay(GTGuiTextures.OVERLAY_SLOT_INT_CIRCUIT)
                .tooltip(t -> t.addLine(IKey.lang("hatch.dualinput.stocking.autopull.program")))
                .size(16, 16)
                .pos(80, 41));
        if (!hatch.allowAuto) return page;

        page.child(new ToggleButton() {

            @Override
            public @NotNull Result onMousePressed(int mouseButton) {
                // turning auto-pull off clears the marks, so it takes the left button like in GT's hatches
                return mouseButton == 0 ? super.onMousePressed(mouseButton) : Result.ACCEPT;
            }
        }.value(autoPull)
            .overlay(true, GTGuiTextures.OVERLAY_BUTTON_AUTOPULL_ME)
            .overlay(false, GTGuiTextures.OVERLAY_BUTTON_AUTOPULL_ME_DISABLED)
            .tooltip(t -> t.addLine(IKey.lang("proghatch.stockingdual.autopull")))
            .size(16, 16)
            .pos(80, 3));
        field(page, 100, 3, "proghatch.stockingdual.min.item", "proghatch.stockingdual.min.item.tooltip",
            Integer.MAX_VALUE, () -> (int) hatch.minAutoPullStackSize, v -> hatch.minAutoPullStackSize = v);
        field(page, 100, 43, "proghatch.stockingdual.min.fluid", "proghatch.stockingdual.min.fluid.tooltip",
            Integer.MAX_VALUE, () -> (int) hatch.minAutoPullStackSizeF, v -> hatch.minAutoPullStackSizeF = v);
        return page;
    }

    private void field(ParentWidget<?> page, int x, int y, String name, String tooltip, int max, IntSupplier getter,
        IntConsumer setter) {
        TextFieldWidget field = new TextFieldWidget().value(new IntSyncValue(getter, v -> {
            setter.accept(Math.max(1, Math.min(max, v)));
            hatch.markDirty();
        }).allowC2S())
            .formatAsInteger(true)
            .numbersInt(1, max)
            .setTextAlignment(Alignment.Center)
            .setTextColor(Color.WHITE.main)
            .size(70, 18)
            .pos(x, y)
            .background(GTGuiTextures.BACKGROUND_TEXT_FIELD);
        if (tooltip != null) field.tooltip(t -> t.addLine(IKey.lang(tooltip)));
        page.child(field);
        page.child(
            IKey.lang(name)
                .asWidget()
                .pos(x, y + 19)
                .size(74, 20));
    }

    private boolean isMarked(ItemStack stack) {
        for (ItemStack mark : hatch.i_mark) if (GTUtility.areStacksEqual(mark, stack)) return true;
        return false;
    }

    private boolean isMarked(FluidStack fluid) {
        for (FluidStack mark : hatch.f_mark) if (GTUtility.areFluidsEqual(mark, fluid)) return true;
        return false;
    }

    private static FluidStackTank tank(Supplier<FluidStack[]> fluids, int i, int capacity) {
        return new FluidStackTank(() -> fluids.get()[i], fluid -> fluids.get()[i] = fluid, capacity);
    }

    private static void addAmount(RichTooltip tooltip, String kind, long amount) {
        tooltip.addLine(IKey.lang("proghatch.stockingdual.amount." + kind, String.format("%,d", amount)));
        if (amount > Integer.MAX_VALUE)
            tooltip.addLine(IKey.str(String.format("%,.2f × int.max", (double) amount / Integer.MAX_VALUE)));
    }
}
