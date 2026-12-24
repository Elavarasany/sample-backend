package com.villageseva;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ServiceImageTest {
    @Test
    void identifiesSupportedImageHeaders() {
        assertEquals("jpg", ServiceImageController.imageType(new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff}));
        assertEquals("png", ServiceImageController.imageType(new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a}));
        assertEquals("webp", ServiceImageController.imageType(new byte[]{'R','I','F','F',0,0,0,0,'W','E','B','P'}));
        assertNull(ServiceImageController.imageType(new byte[]{1, 2, 3}));
    }
}
