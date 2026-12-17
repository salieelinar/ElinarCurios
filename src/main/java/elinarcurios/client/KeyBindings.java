package elinarcurios.client;

import net.minecraft.client.settings.KeyBinding;

import org.lwjgl.input.Keyboard;

public class KeyBindings {

    static final String KEYS_CATEGORY = "keys.elinarcurios.category";

    public static final KeyBinding aePickup = new KeyBinding(
        "keys.elinarcurios.aePickup",
        Keyboard.KEY_NONE,
        KEYS_CATEGORY);
    public static final KeyBinding honeycomb = new KeyBinding(
        "keys.elinarcurios.honeycomb",
        Keyboard.KEY_NONE,
        KEYS_CATEGORY);
    public static final KeyBinding honeycombEdit = new KeyBinding(
        "keys.elinarcurios.honeycomb.edit",
        Keyboard.KEY_NONE,
        KEYS_CATEGORY);
    public static final KeyBinding waypoints = new KeyBinding(
        "keys.elinarcurios.waypoints",
        Keyboard.KEY_NONE,
        KEYS_CATEGORY);

    /**
     * 「打开无尽背包」: no GUI open -&gt; open the full backpack GUI (the one merged with the
     * player inventory).
     */
    public static KeyBinding openBag = new KeyBinding("keys.elinarcurios.open", Keyboard.KEY_B, KEYS_CATEGORY);

    /**
     * 「打开无尽背包悬窗」: GUI open -&gt; toggle the floating backpack panel on top of it.
     */
    public static KeyBinding openBagOverlay = new KeyBinding(
        "keys.elinarcurios.open.overlay",
        Keyboard.KEY_F6,
        KEYS_CATEGORY);
}
