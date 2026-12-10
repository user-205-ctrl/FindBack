package com.findback.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordUtilTest {
    @Test
    void acceptsTheCorrectPasswordAndRejectsTheWrongPassword() {
        char[] password = "独立的测试密码#17".toCharArray();
        PasswordUtil.PasswordHash saved = PasswordUtil.hash(password);

        assertTrue(PasswordUtil.verify(password, saved.hash(), saved.salt()));
        assertFalse(PasswordUtil.verify("错误密码".toCharArray(), saved.hash(), saved.salt()));
        assertNotEquals(new String(password), saved.hash());
        assertFalse(saved.toString().contains(saved.hash()));
        assertFalse(saved.toString().contains(saved.salt()));
    }

    @Test
    void generatesDifferentSaltsAndHashesForTheSamePassword() {
        char[] password = "相同的输入密码#17".toCharArray();
        PasswordUtil.PasswordHash first = PasswordUtil.hash(password);
        PasswordUtil.PasswordHash second = PasswordUtil.hash(password);
        assertNotEquals(first.salt(), second.salt());
        assertNotEquals(first.hash(), second.hash());
    }

    @Test
    void rejectsEmptyPasswordsAndMalformedCredentials() {
        char[] empty = new char[0];
        assertThrows(IllegalArgumentException.class, () -> PasswordUtil.hash(empty));
        assertFalse(PasswordUtil.verify(empty, "", ""));
        assertFalse(PasswordUtil.verify("密码".toCharArray(), "!invalid!", "AA=="));
        assertFalse(PasswordUtil.verify("密码".toCharArray(), "AA==", "AA=="));
    }
}
