package reobf.proghatches.gt.metatileentity.util;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * Item and fluid names in text the server writes for a GUI or for Waila. A dedicated server only knows English names, so it writes a
 * token that says which item or fluid is meant, and the client puts the name in its own language there.
 */
public final class StackNameTokens {

    /** Encloses a token. Not 1 or 2: string concatenation uses those itself, and the Java 8 build then loses text. */
    private static final char MARK = '\u0004';
    private static final char SEPARATOR = '\u0005';
    /** Longest NBT a token carries; a synced string has a size limit, and names rarely depend on large NBT. */
    private static final int MAX_NBT_CHARS = 512;

    private StackNameTokens() {}

    /** The token for the item's name, or the name as the server knows it if its NBT is too large to send. */
    public static String of(ItemStack stack) {
        String nbt = write(stack.getTagCompound());
        if (nbt == null) return stack.getDisplayName();
        return MARK + "i" + Item.getIdFromItem(stack.getItem()) + SEPARATOR + stack.getItemDamage() + SEPARATOR + nbt + MARK;
    }

    /** The token for the fluid's name, or the name as the server knows it if its NBT is too large to send. */
    public static String of(FluidStack stack) {
        String nbt = write(stack.tag);
        if (nbt == null) return stack.getLocalizedName();
        return MARK + "f" + FluidRegistry.getFluidName(stack) + SEPARATOR + nbt + MARK;
    }

    /** Replaces every token in the text with the name in the language of this side. */
    public static String resolve(String text) {
        int start = text.indexOf(MARK);
        if (start < 0) return text;
        StringBuilder sb = new StringBuilder();
        int from = 0;
        while (start >= 0) {
            int end = text.indexOf(MARK, start + 1);
            // A string over the sync limit arrives cut off, maybe in the middle of a token.
            if (end < 0) return sb.append(text, from, start)
                .append('?')
                .toString();
            sb.append(text, from, start)
                .append(name(text.substring(start + 1, end)));
            from = end + 1;
            start = text.indexOf(MARK, from);
        }
        return sb.append(text, from, text.length())
            .toString();
    }

    private static String name(String token) {
        try {
            String[] parts = token.substring(1)
                .split(String.valueOf(SEPARATOR), -1);
            if (token.charAt(0) == 'i') {
                Item item = Item.getItemById(Integer.parseInt(parts[0]));
                if (item == null) return "?";
                ItemStack stack = new ItemStack(item, 1, Integer.parseInt(parts[1]));
                stack.setTagCompound(read(parts[2]));
                return stack.getDisplayName();
            }
            Fluid fluid = FluidRegistry.getFluid(parts[0]);
            return fluid == null ? parts[0] : new FluidStack(fluid, 1, read(parts[1])).getLocalizedName();
        } catch (IOException | RuntimeException e) {
            return "?";
        }
    }

    /** Empty without NBT, null if it is too large. */
    private static String write(NBTTagCompound tag) {
        if (tag == null || tag.hasNoTags()) return "";
        try {
            String s = Base64.getEncoder()
                .encodeToString(CompressedStreamTools.compress(tag));
            return s.length() > MAX_NBT_CHARS ? null : s;
        } catch (IOException e) {
            return null;
        }
    }

    private static NBTTagCompound read(String s) throws IOException {
        return s.isEmpty() ? null
            : CompressedStreamTools.readCompressed(
                new ByteArrayInputStream(
                    Base64.getDecoder()
                        .decode(s)));
    }
}
