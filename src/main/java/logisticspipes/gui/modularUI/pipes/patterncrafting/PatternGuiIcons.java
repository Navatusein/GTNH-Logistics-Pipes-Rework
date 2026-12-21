package logisticspipes.gui.modularUI.pipes.patterncrafting;

import net.minecraft.util.ResourceLocation;

import com.cleanroommc.modularui.drawable.UITexture;

/**
 * The icons of the pattern crafting GUIs: the buttons beside the window (16x16), the small editor buttons (8x8) and the
 * faint blank pattern of an empty pattern slot.
 */
final class PatternGuiIcons {

    static final UITexture MODE_OFF = icon("mode_off");
    static final UITexture MODE_BLOCKING = icon("mode_blocking");
    static final UITexture MODE_SMART = icon("mode_smart");
    static final UITexture CANCEL = icon("cancel");
    static final UITexture RETURN = icon("return");
    static final UITexture CLEAR = icon("clear");
    static final UITexture ORE_DICT_ON = icon("oredict_on");
    static final UITexture ORE_DICT_OFF = icon("oredict_off");
    static final UITexture PATTERN_SLOT = icon("pattern_slot");

    private PatternGuiIcons() {}

    private static UITexture icon(String name) {
        return UITexture
                .fullImage(new ResourceLocation("logisticspipes", "textures/gui/patterncrafting/" + name + ".png"));
    }
}
