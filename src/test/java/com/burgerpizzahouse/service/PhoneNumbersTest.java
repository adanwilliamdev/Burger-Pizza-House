package com.burgerpizzahouse.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class PhoneNumbersTest {

    @Test
    void sameKeyRegardlessOfFormatting() {
        assertEquals("38999990000", PhoneNumbers.digits("(38) 99999-0000"));
        assertEquals("38999990000", PhoneNumbers.digits("38 99999 0000"));
        assertEquals("38999990000", PhoneNumbers.digits("38999990000"));
    }

    @Test
    void unusableNumbersGiveNoKey() {
        assertNull(PhoneNumbers.digits(null));
        assertNull(PhoneNumbers.digits("   "));
        assertNull(PhoneNumbers.digits("123-456"));
        assertNull(PhoneNumbers.digits("1".repeat(21)));
    }
}
