package meowmel.quantumhue.tooltips;

import com.cleanroommc.modularui.api.widget.IVanillaSlot;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.screen.ClientScreenHandler;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.ModularScreen;
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext;
import com.cleanroommc.modularui.widget.sizer.Area;
import meowmel.quantumhue.QuantumHue;
import mezz.jei.Internal;
import mezz.jei.api.IBookmarkOverlay;
import mezz.jei.gui.overlay.IngredientListOverlay;
import mezz.jei.gui.overlay.bookmarks.BookmarkOverlay;
import mezz.jei.gui.recipes.RecipesGui;
import mezz.jei.input.IClickedIngredient;
import mezz.jei.runtime.JeiRuntime;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.LoaderState;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Resolves the Layer-A {@link HoverSourceKey} for the currently rendered item tooltip
 * across ModularUI widgets/slots, vanilla {@link GuiContainer} slots, and HEI/JEI targets.
 */
@SideOnly(Side.CLIENT)
public final class HoverSourceResolver {

    private static final boolean MODULAR_UI_LOADED = isModLoadedSafe("modularui");
    private static final boolean JEI_LOADED = isModLoadedSafe("jei");

    private static boolean isModLoadedSafe(String modId) {
        return Loader.instance().getLoaderState() != LoaderState.NOINIT
                && !Loader.instance().getIndexedModList().isEmpty()
                && Loader.isModLoaded(modId);
    }

    private static boolean modularUiProbeFailed = false;
    private static boolean heiProbeFailed = false;

    private HoverSourceResolver() {
    }

    public static HoverSourceKey resolve(GuiScreen screen, ItemStack eventStack, int mouseX, int mouseY) {
        if (screen == null) {
            return HoverSourceKey.generic();
        }

        if (MODULAR_UI_LOADED && !modularUiProbeFailed) {
            try {
                HoverSourceKey muiKey = ModularUiProbe.resolve(screen, eventStack);
                if (muiKey != null) {
                    return muiKey;
                }
            } catch (LinkageError e) {
                modularUiProbeFailed = true;
                QuantumHue.LOGGER.warn("ModularUI hover source probe disabled due to linkage mismatch", e);
            }
        }

        Slot containerSlot = screen instanceof GuiContainer
                ? ((GuiContainer) screen).getSlotUnderMouse()
                : null;
        if (containerSlot != null && matchesSlotItem(containerSlot, eventStack)) {
            return HoverSourceKey.containerSlot(containerSlot.slotNumber, containerSlot.getSlotIndex());
        }

        if (JEI_LOADED && !heiProbeFailed) {
            try {
                HoverSourceKey heiKey = HeiProbe.resolve(screen, eventStack, mouseX, mouseY);
                if (heiKey != null) {
                    return heiKey;
                }
            } catch (LinkageError e) {
                heiProbeFailed = true;
                QuantumHue.LOGGER.warn("HEI/JEI hover source probe disabled due to linkage mismatch", e);
            }
        }

        if (containerSlot != null) {
            return HoverSourceKey.containerSlot(containerSlot.slotNumber, containerSlot.getSlotIndex());
        }

        return HoverSourceKey.generic();
    }

    static boolean matchesSlotItem(Slot slot, ItemStack eventStack) {
        if (slot == null || eventStack == null || eventStack.isEmpty() || !slot.getHasStack()) {
            return false;
        }
        ItemStack slotStack = slot.getStack();
        return !slotStack.isEmpty() && slotStack.getItem() == eventStack.getItem();
    }

    @SideOnly(Side.CLIENT)
    private static final class ModularUiProbe {

        private static HoverSourceKey resolve(GuiScreen screen, ItemStack eventStack) {
            ModularScreen modularScreen = ModularScreen.getCurrent();
            if (modularScreen == null) {
                modularScreen = ClientScreenHandler.getMuiScreen();
            }
            if (modularScreen == null) {
                return null;
            }
            GuiScreen muiHost = ClientScreenHandler.getMCScreen();
            if (muiHost != null && muiHost != screen) {
                return null;
            }
            ModularGuiContext context = modularScreen.getContext();
            if (context == null) {
                return null;
            }
            IWidget hovered = context.getTopHovered();
            if (hovered == null || hovered instanceof ModularPanel) {
                return null;
            }
            String widgetName = hovered.getName();
            if (widgetName == null || widgetName.isEmpty()) {
                widgetName = hovered.getClass().getSimpleName();
            }
            int widgetId = System.identityHashCode(hovered);
            if (hovered instanceof IVanillaSlot) {
                Slot vanillaSlot = ((IVanillaSlot) hovered).getVanillaSlot();
                if (vanillaSlot != null && matchesSlotItem(vanillaSlot, eventStack)) {
                    return HoverSourceKey.modularUiSlot(vanillaSlot.slotNumber, widgetId, widgetName);
                }
            }
            Area area = hovered.getArea();
            if (area != null) {
                return HoverSourceKey.modularUiWidget(
                        widgetId, widgetName, area.x, area.y, area.width, area.height);
            }
            return HoverSourceKey.modularUiWidget(widgetId, widgetName, 0, 0, 0, 0);
        }
    }

    @SideOnly(Side.CLIENT)
    private static final class HeiProbe {

        private static HoverSourceKey resolve(GuiScreen screen, ItemStack eventStack, int mouseX, int mouseY) {
            JeiRuntime runtime = Internal.getRuntime();
            if (runtime == null) {
                return null;
            }

            RecipesGui recipesGui = runtime.getRecipesGui();
            if (recipesGui != null && (screen instanceof RecipesGui || recipesGui.isOpen())) {
                IClickedIngredient<?> clicked = recipesGui.getIngredientUnderMouse(mouseX, mouseY);
                if (matchesClickedIngredient(clicked, eventStack)) {
                    return HoverSourceKey.heiTarget("recipe", clicked.getArea());
                }
            }

            IngredientListOverlay listOverlay = runtime.getIngredientListOverlay();
            if (listOverlay != null && listOverlay.isListDisplayed()) {
                IClickedIngredient<?> clicked = listOverlay.getIngredientUnderMouse(mouseX, mouseY);
                if (matchesClickedIngredient(clicked, eventStack)) {
                    return HoverSourceKey.heiTarget("list", clicked.getArea());
                }
            }

            IBookmarkOverlay bookmarkOverlay = runtime.getBookmarkOverlay();
            if (bookmarkOverlay instanceof BookmarkOverlay) {
                BookmarkOverlay concreteBookmark = (BookmarkOverlay) bookmarkOverlay;
                if (concreteBookmark.isListDisplayed()) {
                    IClickedIngredient<?> clicked = concreteBookmark.getIngredientUnderMouse(mouseX, mouseY);
                    if (matchesClickedIngredient(clicked, eventStack)) {
                        return HoverSourceKey.heiTarget("bookmark", clicked.getArea());
                    }
                }
            } else if (bookmarkOverlay != null) {
                Object ingredient = bookmarkOverlay.getIngredientUnderMouse();
                if (matchesIngredientValue(ingredient, eventStack)) {
                    return HoverSourceKey.heiTarget("bookmark", null);
                }
            }
            return null;
        }

        private static boolean matchesClickedIngredient(IClickedIngredient<?> clicked, ItemStack eventStack) {
            if (clicked == null) {
                return false;
            }
            if (matchesIngredientValue(clicked.getValue(), eventStack)) {
                return true;
            }
            ItemStack cheat = clicked.getCheatItemStack();
            return cheat != null && !cheat.isEmpty() && eventStack != null && !eventStack.isEmpty()
                    && cheat.getItem() == eventStack.getItem();
        }

        private static boolean matchesIngredientValue(Object value, ItemStack eventStack) {
            if (value == null) {
                return false;
            }
            if (value instanceof ItemStack) {
                ItemStack candidate = (ItemStack) value;
                return !candidate.isEmpty() && eventStack != null && !eventStack.isEmpty()
                        && candidate.getItem() == eventStack.getItem();
            }
            return true;
        }
    }
}
