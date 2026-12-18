package elinarcurios;

import java.io.File;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

/** Only check keys requested by this version. Let Forge recreate invalid entries with their declared defaults. */
final class CheckedConfiguration extends Configuration {

    CheckedConfiguration(File file) {
        super(file);
    }

    @Override
    public int getInt(String name, String category, int fallback, int min, int max, String comment, String langKey) {
        ConfigCategory group = getCategory(category);
        Property entry = group.get(name);
        if (entry != null) {
            // Forge getInt normally clamps at runtime but leaves the bad value in the file.
            if (entry.isList() || entry.getType() != Property.Type.INTEGER
                || !entry.isIntValue()
                || entry.getInt() < min
                || entry.getInt() > max) group.remove(name);
        }
        return super.getInt(name, category, fallback, min, max, comment, langKey);
    }

    @Override
    public boolean getBoolean(String name, String category, boolean fallback, String comment, String langKey) {
        ConfigCategory group = getCategory(category);
        Property entry = group.get(name);
        if (entry != null && (entry.isList() || entry.getType() != Property.Type.BOOLEAN || !entry.isBooleanValue()))
            group.remove(name);
        return super.getBoolean(name, category, fallback, comment, langKey);
    }
}
