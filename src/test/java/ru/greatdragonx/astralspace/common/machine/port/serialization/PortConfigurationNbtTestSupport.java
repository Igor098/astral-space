package ru.greatdragonx.astralspace.common.machine.port.serialization;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import org.jspecify.annotations.NonNull;

import static org.junit.jupiter.api.Assertions.*;

public final class PortConfigurationNbtTestSupport {
    private PortConfigurationNbtTestSupport() {}

    public static @NonNull CompoundTag versionedModes(@NonNull CompoundTag modes) {
        return versionedModes(1, modes);
    }

    public static @NonNull CompoundTag versionedModes(int version, @NonNull CompoundTag modes) {
        CompoundTag section = new CompoundTag();
        section.putInt("version", version);
        section.put("modes", modes);
        return section;
    }

    public static @NonNull CompoundTag assertVersionedModes(
        @NonNull CompoundTag root,
        @NonNull String key
    )
    {
        CompoundTag section = assertInstanceOf(CompoundTag.class, root.get(key));
        assertEquals(IntTag.valueOf(1), section.get("version"));
        assertEquals(2, section.size());
        return assertInstanceOf(CompoundTag.class, section.get("modes"));
    }
}
