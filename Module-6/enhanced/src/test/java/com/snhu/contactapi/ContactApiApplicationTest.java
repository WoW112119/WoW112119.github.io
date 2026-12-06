package com.snhu.contactapi;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.snhu.contactapi.controller.ContactController;

/** Smoke test: the full Spring application starts and wires the controller. */
@SpringBootTest
public class ContactApiApplicationTest {

    @Autowired
    private ContactController contactController;

    @Test
    public void contextLoads() {
        assertNotNull(contactController);
    }
}
