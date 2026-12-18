package elinarcurios.waypoint;

import java.nio.charset.StandardCharsets;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import elinarcurios.util.SettingNbt;
import io.netty.buffer.ByteBuf;

/** Persistent inventory appearance. Stack size, contents and owner data never enter a waypoint. */
public final class WaypointItemIcon {

    private static final int MAX_NAME_BYTES = 192;
    private final String registryName;
    private final boolean blockFace, enchanted;
    private final int damage, dyeColor;

    private WaypointItemIcon(String registryName, int damage, int dyeColor, boolean blockFace, boolean enchanted) {
        this.blockFace = blockFace;
        this.enchanted = enchanted;
        this.registryName = registryName;
        this.damage = damage;
        this.dyeColor = dyeColor;
    }

    public static WaypointItemIcon fromStack(ItemStack stack) {
        if (stack == null || stack.getItem() == null) return null;
        String key = Item.itemRegistry.getNameForObject(stack.getItem());
        if (key == null || key.isEmpty() || key.getBytes(StandardCharsets.UTF_8).length > MAX_NAME_BYTES) return null;
        NBTTagCompound display = stack.hasTagCompound() ? stack.getTagCompound()
            .getCompoundTag("display") : null;
        int color = display != null && display.hasKey("color", 99) ? display.getInteger("color") & 0xffffff : -1;
        return new WaypointItemIcon(key, stack.getItemDamage(), color, false, stack.isItemEnchanted());
    }

    /** For blocks without a pick stack, use the face sprite from the loaded block atlas. */
    public static WaypointItemIcon fromFace(String sprite, int color) {
        if (sprite == null || sprite.isEmpty() || sprite.getBytes(StandardCharsets.UTF_8).length > MAX_NAME_BYTES)
            return null;
        return new WaypointItemIcon(sprite, 0, color & 0xffffff, true, false);
    }

    public String faceSprite() {
        return blockFace ? registryName : null;
    }

    public int color() {
        return dyeColor;
    }

    public ItemStack stack() {
        if (blockFace) return null;
        Item item = (Item) Item.itemRegistry.getObject(registryName);
        if (item == null) return null;
        ItemStack stack = new ItemStack(item, 1, damage);
        if (dyeColor >= 0) {
            NBTTagCompound display = new NBTTagCompound();
            display.setInteger("color", dyeColor);
            stack.setTagCompound(new NBTTagCompound());
            stack.getTagCompound()
                .setTag("display", display);
        }
        if (enchanted) {
            if (!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
            stack.getTagCompound()
                .setTag("ench", new net.minecraft.nbt.NBTTagList());
        }
        return stack;
    }

    public NBTTagCompound save() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("item", registryName);
        tag.setInteger("meta", damage);
        if (blockFace) tag.setBoolean("face", true);
        if (enchanted) tag.setBoolean("enchanted", true);
        tag.setInteger("color", dyeColor);
        return tag;
    }

    static WaypointItemIcon load(NBTTagCompound tag) {
        String name = tag.getString("item");
        if (name.isEmpty() || name.getBytes(StandardCharsets.UTF_8).length > MAX_NAME_BYTES) return null;
        return new WaypointItemIcon(
            name,
            SettingNbt.integer(tag, "meta", 0, Integer.MIN_VALUE, Integer.MAX_VALUE),
            SettingNbt.integer(tag, "color", -1, -1, 0xffffff),
            SettingNbt.flag(tag, "face", false),
            SettingNbt.flag(tag, "enchanted", false));
    }

    void write(ByteBuf out) {
        byte[] name = registryName.getBytes(StandardCharsets.UTF_8);
        out.writeByte(name.length)
            .writeBytes(name)
            .writeInt(damage)
            .writeInt(dyeColor)
            .writeByte(blockFace ? 2 : enchanted ? 1 : 0);
    }

    static WaypointItemIcon read(ByteBuf in) {
        int length = in.readUnsignedByte();
        if (length == 0 || length > MAX_NAME_BYTES || in.readableBytes() != length + 9) return null;
        String name = in.toString(in.readerIndex(), length, StandardCharsets.UTF_8);
        in.skipBytes(length);
        int damage = in.readInt(), color = in.readInt();
        int kind = in.readUnsignedByte();
        if (kind > 2 || color < -1 || color > 0xffffff) return null;
        return new WaypointItemIcon(name, damage, color, kind == 2, kind == 1);
    }
}
