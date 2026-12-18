package elinarcurios;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.common.util.Constants.NBT;

import cpw.mods.fml.relauncher.FMLInjectionData;
import elinarcurios.item.ItemInfiniteBackpack;
import elinarcurios.util.BagSettings;
import elinarcurios.util.SettingNbt;
import elinarcurios.waypoint.WaypointBook;
import elinarcurios.waypoint.WaypointItemIcon;
import elinarcurios.waypoint.WaypointPacket;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** Real Forge configuration and Minecraft NBT, isolated from the game directory. */
public final class SettingsCheck {

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void config() throws Exception {
        Path temp = Files.createTempDirectory(new File(".").toPath(), "settings-");
        Field home = FMLInjectionData.class.getDeclaredField("minecraftHome");
        home.setAccessible(true);
        home.set(null, temp.toFile());
        Path path = temp.resolve("test.cfg");
        Files.write(path, Arrays.asList("general {", "    I:valid=73", "    I:high=999", "    I:low=-2",
            "    S:wrong=73", "    B:bad=maybe", "    S:bool=false", "    I:number=oops", "    B:off=false",
            "    I:list <", "        10", "     >", "    S:old=keep", "}"), StandardCharsets.UTF_8);
        for (int pass = 0; pass < 2; pass++) {
            CheckedConfiguration cfg = new CheckedConfiguration(path.toFile());
            check(cfg.getInt("valid", "general", 30, 0, 100, "") == 73, "valid int");
            for (String key : new String[] { "missing", "wrong", "high", "low", "number", "list" }) {
                check(cfg.getInt(key, "general", 30, 0, 100, "") == 30, key);
                Property prop = cfg.getCategory("general").get(key);
                check(prop.getType() == Property.Type.INTEGER && !prop.isList() && prop.getInt() == 30, key);
            }
            check(cfg.getBoolean("bad", "general", true, ""), "bad boolean");
            check(cfg.getBoolean("bool", "general", true, ""), "wrong boolean type");
            check(!cfg.getBoolean("off", "general", true, ""), "explicit false");
            check("keep".equals(cfg.getCategory("general").get("old").getString()), "unknown key");
            check(cfg.hasChanged() == (pass == 0), "startup should be idempotent");
            if (cfg.hasChanged()) cfg.save();
        }
        Files.delete(path);
        Files.delete(temp);
    }

    private static void backpack() {
        ItemStack bag = new ItemStack(new ItemInfiniteBackpack());
        NBTTagCompound root = ItemInfiniteBackpack.getRootTag(bag);
        NBTTagCompound settings = new NBTTagCompound();
        root.setTag("settings", settings);
        root.setInteger("currentPage", 10);
        NBTTagCompound pages = new NBTTagCompound();
        pages.setLong("untouched", Long.MAX_VALUE);
        root.setTag("pages", pages);
        NBTTagCompound buffs = new NBTTagCompound();
        buffs.setByte("nightVision", (byte) 2);
        buffs.setInteger("ghost", 1);
        root.setTag("buffs", buffs);
        settings.setLong("aeSecurityKey", Long.MIN_VALUE);
        settings.setBoolean("aePickup", true);
        settings.setBoolean("flight", false);
        settings.setFloat("flySpeed", 2.75F);
        settings.setFloat("healthRegen", Float.NaN);
        settings.setFloat("healthBonus", Float.POSITIVE_INFINITY);
        settings.setFloat("hudTileSize", 74);
        settings.setInteger("hudColor", 0);
        settings.setFloat("hudBend", 45.5F);
        settings.setByte("protection", (byte) 2);
        settings.setFloat("hudSphereDiameter", 400);
        settings.setString("unknown", "keep");
        check(BagSettings.getFloat(bag, BagSettings.HUD_COLOR) == 9, "wrong type before open");
        check(settings.hasKey("hudColor", NBT.TAG_INT), "getter wrote to NBT");
        BagSettings.repair(bag);
        check(!settings.getBoolean("flight") && settings.getFloat("flySpeed") == 2.75F, "valid choices");
        check(settings.getByte("protection") == 1 && settings.getFloat("healthRegen") == 0
            && settings.getFloat("healthBonus") == 0, "bad byte or non-finite");
        check(settings.hasKey("hudColor", NBT.TAG_FLOAT) && settings.getFloat("hudColor") == 9
            && settings.getFloat("hudTileSize") == 100 && settings.getFloat("hudBend") == 100, "HUD defaults");
        check(settings.getFloat("hudTransparency") == 15, "new key");
        check(settings.getFloat("hudSphereDiameter") == 400 && "keep".equals(settings.getString("unknown")),
            "retired and foreign keys");
        check(buffs.getByte("nightVision") == 1 && !buffs.getBoolean("ghost") && root.getInteger("currentPage") == 0,
            "buffs and page");
        check(BagSettings.aeKey(bag) == Long.MIN_VALUE && settings.getBoolean("aePickup"), "signed AE key");
        check(root.getCompoundTag("pages") == pages && pages.getLong("untouched") == Long.MAX_VALUE, "storage");
        NBTTagCompound copy = (NBTTagCompound) root.copy();
        BagSettings.repair(bag);
        check(root.equals(copy), "second load changed the bag");
        settings.setString("aeSecurityKey", "broken");
        settings.setFloat("hudColor", 0);
        BagSettings.repair(bag);
        check(BagSettings.aeKey(bag) == null && !settings.getBoolean("aePickup"), "unbound AE pickup");
        check(settings.getFloat("hudColor") == 0, "explicit white");
        root.setInteger("currentPage", 9);
        BagSettings.repair(bag);
        check(root.getInteger("currentPage") == 9, "last valid page");
        root.setShort("currentPage", (short) 5);
        BagSettings.repair(bag);
        check(root.hasKey("currentPage", NBT.TAG_INT) && root.getInteger("currentPage") == 0, "page type");
    }

    private static void waypoints() {
        WaypointBook book = new WaypointBook("check");
        WaypointBook.Node n = book.add(180, 0, 0, "test", 179, false);
        n.x = -51.5;
        n.hudColor = 0;
        NBTTagCompound tag = new NBTTagCompound();
        book.writeToNBT(tag);
        NBTTagList nodes = tag.getTagList("nodes", NBT.TAG_COMPOUND);
        NBTTagCompound point = nodes.getCompoundTagAt(0);
        for (int i = 0; i < 16; i++) {
            point.setByte("hudColor", (byte) i);
            book.readFromNBT(tag);
            check(book.nodes.get(n.id).hudColor == i && book.nodes.get(n.id).icon == 179, "valid color and icon");
        }
        for (int i = 0; i < 4; i++) {
            if (i == 0) point.removeTag("hudColor");
            if (i == 1) point.setInteger("hudColor", 7);
            if (i == 2) point.setByte("hudColor", (byte) 16);
            if (i == 3) point.setByte("hudColor", (byte) -2);
            book.readFromNBT(tag);
            check(book.nodes.get(n.id).hudColor == WaypointBook.FOLLOW_BAG, "legacy/default color");
            check(book.nodes.get(n.id).x == -51.5, "coordinate");
        }
        NBTTagCompound saved = new NBTTagCompound();
        book.writeToNBT(saved);
        check(!saved.getTagList("nodes", NBT.TAG_COMPOUND).getCompoundTagAt(0).hasKey("hudColor"),
            "follow mode must omit the override");
    }

    private static void waypointEdits() {
        for (Integer color : new Integer[] { null, WaypointBook.FOLLOW_BAG, 0, 15, 16, -2 }) {
            WaypointPacket edit = new WaypointPacket();
            edit.op = WaypointPacket.Op.EDIT;
            edit.hudColor = color;
            edit.itemIcon = WaypointItemIcon.fromFace("stone", 0xabcdef);
            ByteBuf bytes = Unpooled.buffer();
            try {
                edit.toBytes(bytes);
                WaypointPacket received = new WaypointPacket();
                received.fromBytes(bytes);
                if (color != null && (color < -1 || color > 15)) {
                    check(received.op == null, "invalid color packet");
                } else {
                    check(received.op == edit.op && java.util.Objects.equals(color, received.hudColor),
                        "legacy, reset and custom color edits");
                    check("stone".equals(received.itemIcon.faceSprite()) && received.itemIcon.color() == 0xabcdef,
                        "item icon after optional color");
                }
            } finally {
                bytes.release();
            }
        }
    }

    private static void machineSettings() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("mode", 4);
        tag.setInteger("rate", 25);
        tag.setDouble("energyEv", Double.NaN);
        check(SettingNbt.integer(tag, "mode", 2, 1, 3) == 2, "mode must reset, not clamp");
        check(SettingNbt.longValue(tag, "rate", 0, 0, Integer.MAX_VALUE) == 0, "rate type");
        check(SettingNbt.doubleValue(tag, "energyEv", 0, 0, 1e18) == 0, "beam energy");
        tag.setLong("rate", Integer.MAX_VALUE);
        check(SettingNbt.longValue(tag, "rate", 0, 0, Integer.MAX_VALUE) == Integer.MAX_VALUE, "rate boundary");
    }

    public static void main(String[] args) throws Exception {
        config();
        backpack();
        waypoints();
        waypointEdits();
        machineSettings();
        System.out.println("PASS Forge startup and reload, backpack, waypoints and machine setting readers");
    }
}
