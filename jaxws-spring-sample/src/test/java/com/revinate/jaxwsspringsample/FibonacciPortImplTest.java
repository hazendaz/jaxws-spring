/*
 * This project is dual-licensed under the terms of the Common Development and Distribution License (CDDL) v1.0 and the GNU General Public License (GPL) v2.0 with Classpath Exception.
 *
 * You may choose either license.
 *
 * See LICENSE-CDDL-1.0 and LICENSE-GPL-2.0-CE for full license texts.
 */
package com.revinate.jaxwsspringsample;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.revinate.sample.service.FibonacciFault;

import java.lang.reflect.Field;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link FibonacciPortImpl}.
 */
public class FibonacciPortImplTest {

    /**
     * Instantiates a new fibonacci port impl test.
     */
    public FibonacciPortImplTest() {
    }

    /**
     * Fibonacci delegates to number service for valid index.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void fibonacciDelegatesToNumberServiceForValidIndex() throws Exception {
        FibonacciPortImpl port = new FibonacciPortImpl();
        injectNumberService(port, new NumberService());

        int result = port.fibonacci(5);

        assertEquals(5, result);
    }

    /**
     * Fibonacci throws fault for negative index.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void fibonacciThrowsFaultForNegativeIndex() throws Exception {
        FibonacciPortImpl port = new FibonacciPortImpl();
        injectNumberService(port, new NumberService());

        FibonacciFault fault = assertThrows(FibonacciFault.class, () -> port.fibonacci(-3));

        assertEquals("Index cannot be negative.", fault.getMessage());
        assertNotNull(fault.getFaultInfo());
        assertEquals("Index: -3", fault.getFaultInfo().getFaultInfo());
    }

    /**
     * Inject number service.
     *
     * @param port
     *            the port
     * @param service
     *            the service
     *
     * @throws Exception
     *             the exception
     */
    private void injectNumberService(FibonacciPortImpl port, NumberService service) throws Exception {
        Field field = FibonacciPortImpl.class.getDeclaredField("numberService");
        field.setAccessible(true);
        field.set(port, service);
    }
}
