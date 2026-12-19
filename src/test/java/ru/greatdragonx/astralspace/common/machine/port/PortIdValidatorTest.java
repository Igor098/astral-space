package ru.greatdragonx.astralspace.common.machine.port;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PortIdValidatorTest {
    @Test
    void shouldAcceptValidValuesWithoutRestrictingInternalWhitespace() {
        assertAll(
            () -> assertDoesNotThrow(() -> PortIdValidator.validate("north")),
            () -> assertDoesNotThrow(() -> PortIdValidator.validate("Machine.Back")),
            () -> assertDoesNotThrow(() -> PortIdValidator.validate("machine  name.\tback\u2003port"))
        );
    }

    @Test
    void shouldRejectNullValue() {
        assertThrows(NullPointerException.class, () -> PortIdValidator.validate(null));
    }

    @Test
    void shouldRejectEmptyAndBlankValues() {
        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> PortIdValidator.validate("")),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> PortIdValidator.validate("   ")
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> PortIdValidator.validate("\t\n\u2003")
            )
        );
    }

    @Test
    void shouldRejectLeadingAndTrailingWhitespace() {
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> PortIdValidator.validate(" north")
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> PortIdValidator.validate("north ")
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> PortIdValidator.validate("\tnorth")
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> PortIdValidator.validate("north\n")
            )
        );
    }

    @Test
    void shouldRejectUnicodeWhitespaceAtEdges() {
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> PortIdValidator.validate("\u2003north")
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> PortIdValidator.validate("north\u2003")
            )
        );
    }
}
