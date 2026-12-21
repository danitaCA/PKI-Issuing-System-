package com.pki.ca.controller;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import com.pki.ca.exception.BadRequestException;

class CertificateBoundsTest {
    @Test void capsAndOrdersPages() {
        var page=CertificateController.certificatePage(1,Integer.MAX_VALUE);
        assertEquals(100,page.getPageSize());
        assertEquals(100,page.getOffset());
        assertTrue(page.getSort().getOrderFor("id").isDescending());
        assertThrows(BadRequestException.class,()->CertificateController.certificatePage(0,0));
        assertThrows(BadRequestException.class,()->CertificateController.certificatePage(Integer.MAX_VALUE,100));
    }
}
