package com.appic.cameralib

import org.junit.Assert.assertEquals
import org.junit.Test

class DocumentNumberParserTest {
    @Test fun extractsPanAndDob() {
        val result = DocumentNumberParser.parse("ABCDE1234F 31/12/1990")
        assertEquals("ABCDE1234F", result.panNumber)
        assertEquals("31/12/1990", result.dateOfBirth)
    }

    @Test fun extractsAadhaarWithoutSeparators() {
        val result = DocumentNumberParser.parse("2345 6789 0123")
        assertEquals("234567890123", result.aadhaarNumber)
    }

    @Test fun leavesMissingFieldsNull() {
        val result = DocumentNumberParser.parse("Nothing to extract")
        assertEquals(null, result.panNumber)
        assertEquals(null, result.aadhaarNumber)
        assertEquals(null, result.dateOfBirth)
    }
}
