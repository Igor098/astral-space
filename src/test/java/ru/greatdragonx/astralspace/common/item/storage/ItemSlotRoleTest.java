package ru.greatdragonx.astralspace.common.item.storage;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ItemSlotRoleTest {
    @Test
    void shouldContainOnlyInputAndOutputRoles() {
        assertEquals(
            Set.of(ItemSlotRole.INPUT, ItemSlotRole.OUTPUT),
            Set.of(ItemSlotRole.values())
        );
    }
}
