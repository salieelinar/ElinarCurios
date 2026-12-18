package elinarcurios.waypoint;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.WorldSavedData;

import elinarcurios.util.SettingNbt;

/** One overworld MapStorage record per player. Parent zero denotes a dimension root. */
public final class WaypointBook extends WorldSavedData {

    public static final int ICON_COUNT = 180;
    public static final int FOLLOW_BAG = -1, COLOR_COUNT = 16;

    public static final int SLOTS = 24, MAX_NODES = 2048;
    public static final int MAX_FOLDER_DEPTH = 4;
    public final Map<Integer, Node> nodes = new LinkedHashMap<>();
    public final Integer[] pins = new Integer[8];
    public int revision, home;
    private int nextId = 1;
    private NBTTagCompound beforeDelete;

    public WaypointBook(String key) {
        super(key);
    }

    public static final class Node {

        public int id, dim, parent, slot, icon;
        public int hudColor = FOLLOW_BAG;
        public WaypointItemIcon itemIcon;
        public boolean folder;
        public String name;
        public double x, y, z;
        public float yaw, pitch;

        private NBTTagCompound save() {
            NBTTagCompound n = new NBTTagCompound();
            n.setInteger("id", id);
            n.setInteger("dim", dim);
            n.setInteger("parent", parent);
            n.setByte("slot", (byte) slot);
            n.setByte("icon", (byte) icon);
            if (itemIcon != null) n.setTag("itemIcon", itemIcon.save());
            n.setBoolean("folder", folder);
            n.setString("name", name);
            if (!folder) {
                if (hudColor >= 0 && hudColor < COLOR_COUNT) n.setByte("hudColor", (byte) hudColor);
                n.setDouble("x", x);
                n.setDouble("y", y);
                n.setDouble("z", z);
                n.setFloat("yaw", yaw);
                n.setFloat("pitch", pitch);
            }
            return n;
        }

        private static Node load(NBTTagCompound n) {
            Node node = new Node();
            node.id = n.getInteger("id");
            node.dim = n.getInteger("dim");
            node.parent = n.getInteger("parent");
            node.slot = n.getByte("slot");
            if (n.hasKey("itemIcon", 10)) node.itemIcon = WaypointItemIcon.load(n.getCompoundTag("itemIcon"));
            node.folder = n.getBoolean("folder");
            node.icon = SettingNbt.unsignedByte(n, "icon", node.folder ? 7 : 0, ICON_COUNT - 1);
            // Missing on legacy points. Zero is an explicit white tile, never the default.
            if (!node.folder) node.hudColor = SettingNbt.unsignedByte(n, "hudColor", FOLLOW_BAG, COLOR_COUNT - 1);
            node.name = n.getString("name");
            node.x = n.getDouble("x");
            node.y = n.getDouble("y");
            node.z = n.getDouble("z");
            node.yaw = n.getFloat("yaw");
            node.pitch = n.getFloat("pitch");
            return node;
        }
    }

    public Set<Integer> dimensions() {
        Set<Integer> result = new TreeSet<>();
        result.add(0);
        for (Node node : nodes.values()) if (!node.folder) result.add(node.dim);
        return result;
    }

    public Node[] slots(int dim, int parent) {
        Node[] result = new Node[SLOTS];
        for (Node n : nodes.values()) {
            if (n.dim == dim && n.parent == parent) result[n.slot] = n;
        }
        return result;
    }

    public int free(int dim, int parent) {
        Node[] contents = slots(dim, parent);
        for (int i = 0; i < contents.length; i++) if (contents[i] == null) return i;
        return -1;
    }

    private boolean directory(int dim, int id) {
        if (id == 0) return true;
        Node node = nodes.get(id);
        return node != null && node.folder && node.dim == dim;
    }

    public static boolean validText(String name) {
        if (name == null || name.trim()
            .isEmpty() || name.length() > 48) return false;
        for (char c : name.toCharArray()) if (Character.isISOControl(c) || c == 167) return false;
        return true;
    }

    public static boolean validPosition(double x, double y, double z) {
        return Math.abs(x) <= 29999872 && Math.abs(z) <= 29999872 && y >= 0 && y < 256;
    }

    public Node add(int dim, int parent, int slot, String name, int icon, boolean folder) {
        if (nodes.size() >= MAX_NODES || !validText(name)
            || !directory(dim, parent)
            || slot < 0
            || slot >= SLOTS
            || slots(dim, parent)[slot] != null) return null;
        if (folder && (folderDepth(parent) >= MAX_FOLDER_DEPTH || !dimensions().contains(dim))) return null;
        Node n = new Node();
        n.id = nextId++;
        n.dim = dim;
        n.parent = parent;
        n.slot = slot;
        n.name = name.trim();
        n.icon = icon;
        n.folder = folder;
        nodes.put(n.id, n);
        return n;
    }

    private boolean wouldNest(Node moving, int parent) {
        while (parent != 0) {
            if (parent == moving.id) return true;
            parent = nodes.get(parent).parent;
        }
        return false;
    }

    int folderDepth(int parent) {
        int depth = 0;
        for (Node n = nodes.get(parent); n != null; n = nodes.get(n.parent)) depth++;
        return depth;
    }

    // Scan only folder generations: points can occupy every slot in the deepest folder.
    private boolean fitsAtDepth(Node root, int parentDepth) {
        if (!root.folder) return true;
        Set<Integer> level = Collections.singleton(root.id);
        while (!level.isEmpty()) {
            if (++parentDepth > MAX_FOLDER_DEPTH) return false;
            Set<Integer> children = new HashSet<>();
            for (Node n : nodes.values()) {
                if (n.folder && level.contains(n.parent)) children.add(n.id);
            }
            level = children;
        }
        return true;
    }

    public boolean move(Node n, int dim, int parent, int slot) {
        return tryMove(n, dim, parent, slot).isEmpty();
    }

    String tryMove(Node n, int dim, int parent, int slot) {
        if (n.dim != dim || !directory(dim, parent) || slot < 0 || slot >= SLOTS || wouldNest(n, parent)) return "slot";
        Node other = slots(dim, parent)[slot];
        if (other != null && wouldNest(other, n.parent)) return "slot";
        int from = folderDepth(n.parent), to = folderDepth(parent);
        // Legacy trees may move sideways or toward the root. Check the subtree moving deeper in a swap.
        if (to > from && !fitsAtDepth(n, to) || other != null && from > to && !fitsAtDepth(other, from)) return "depth";
        if (other != null) {
            other.slot = n.slot;
            other.parent = n.parent;
        }
        n.slot = slot;
        n.parent = parent;
        return "";
    }

    public boolean wrap(Node n, String name, int icon) {
        return tryWrap(n, name, icon).isEmpty();
    }

    String tryWrap(Node n, String name, int icon) {
        if (nodes.size() >= MAX_NODES || !validText(name)) return "slot";
        int depth = folderDepth(n.parent) + 1;
        if (depth > MAX_FOLDER_DEPTH || !fitsAtDepth(n, depth)) return "depth";
        Node folder = new Node();
        folder.id = nextId++;
        folder.name = name.trim();
        folder.folder = true;
        folder.dim = n.dim;
        folder.parent = n.parent;
        folder.slot = n.slot;
        folder.icon = icon;
        nodes.put(folder.id, folder);
        n.parent = folder.id;
        n.slot = 0;
        return "";
    }

    void rememberRemoval() {
        beforeDelete = new NBTTagCompound();
        writeToNBT(beforeDelete);
    }

    public void delete(Node root) {
        rememberRemoval();
        ArrayDeque<Node> pending = new ArrayDeque<>();
        pending.add(root);
        while (!pending.isEmpty()) {
            Node n = pending.remove();
            if (n.folder) for (Node child : slots(n.dim, n.id)) if (child != null) pending.add(child);
            nodes.remove(n.id);
            if (home == n.id) home = 0;
        }
        if (!dimensions().contains(root.dim)) {
            nodes.values()
                .removeIf(n -> n.dim == root.dim);
            for (int i = 0; i < pins.length; i++) if (Integer.valueOf(root.dim)
                .equals(pins[i])) pins[i] = null;
        }
    }

    public boolean canUndo() {
        return beforeDelete != null;
    }

    public boolean undo() {
        if (beforeDelete == null) return false;
        int version = revision;
        readFromNBT(beforeDelete);
        beforeDelete = null;
        revision = version;
        return true;
    }

    public void changed(boolean deletion) {
        if (!deletion) beforeDelete = null;
        revision++;
        markDirty();
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        nbt.setInteger("next", nextId);
        nbt.setInteger("revision", revision);
        nbt.setInteger("home", home);
        NBTTagList list = new NBTTagList();
        for (Node n : nodes.values()) list.appendTag(n.save());
        nbt.setTag("nodes", list);
        for (int i = 0; i < pins.length; i++) if (pins[i] != null) nbt.setInteger("pin" + i, pins[i]);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        nodes.clear();
        nextId = Math.max(1, nbt.getInteger("next"));
        revision = nbt.getInteger("revision");
        home = SettingNbt.integer(nbt, "home", 0, 0, Integer.MAX_VALUE);
        for (int i = 0; i < pins.length; i++) pins[i] = nbt.hasKey("pin" + i, 3) ? nbt.getInteger("pin" + i) : null;
        NBTTagList entries = nbt.getTagList("nodes", 10);
        for (int i = 0; i < entries.tagCount(); i++) {
            Node n = Node.load(entries.getCompoundTagAt(i));
            if (n.id > 0 && n.slot >= 0 && n.slot < SLOTS) nodes.put(n.id, n);
        }
        Node target = nodes.get(home);
        if (target == null || target.folder) home = 0;
    }
}
