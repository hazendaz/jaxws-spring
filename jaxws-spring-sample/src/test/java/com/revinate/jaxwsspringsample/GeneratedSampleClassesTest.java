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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.revinate.sample.datatype.Factorial;
import com.revinate.sample.datatype.FactorialResponse;
import com.revinate.sample.datatype.Fibonacci;
import com.revinate.sample.datatype.FibonacciResponse;
import com.revinate.sample.datatype.ObjectFactory;
import com.revinate.sample.service.FactorialFault;
import com.revinate.sample.service.SampleService;

import jakarta.xml.ws.BindingProvider;
import jakarta.xml.ws.WebServiceFeature;
import jakarta.xml.ws.soap.MTOMFeature;
import jakarta.xml.ws.soap.SOAPBinding;

import java.net.URL;

import javax.xml.namespace.QName;

import org.junit.jupiter.api.Test;

/**
 * Coverage tests for generated SOAP classes.
 */
public class GeneratedSampleClassesTest {

    /**
     * Instantiates a new generated sample classes test.
     */
    public GeneratedSampleClassesTest() {
    }

    /**
     * Datatype accessors and factory methods work.
     */
    @Test
    void datatypeAccessorsAndFactoryMethodsWork() {
        ObjectFactory factory = new ObjectFactory();

        Fibonacci fibonacci = factory.createFibonacci();
        fibonacci.setIndex(8);
        assertEquals(8, fibonacci.getIndex());

        FibonacciResponse fibonacciResponse = factory.createFibonacciResponse();
        fibonacciResponse.setReturn(21);
        assertEquals(21, fibonacciResponse.getReturn());

        com.revinate.sample.datatype.FibonacciFault fibonacciFault = factory.createFibonacciFault();
        fibonacciFault.setFaultInfo("bad-index");
        fibonacciFault.setMessage("invalid");
        assertEquals("bad-index", fibonacciFault.getFaultInfo());
        assertEquals("invalid", fibonacciFault.getMessage());

        Factorial factorial = factory.createFactorial();
        factorial.setNumber(6);
        assertEquals(6, factorial.getNumber());

        FactorialResponse factorialResponse = factory.createFactorialResponse();
        factorialResponse.setReturn(720);
        assertEquals(720, factorialResponse.getReturn());

        com.revinate.sample.datatype.FactorialFault factorialFault = factory.createFactorialFault();
        factorialFault.setFaultInfo("bad-number");
        factorialFault.setMessage("invalid");
        assertEquals("bad-number", factorialFault.getFaultInfo());
        assertEquals("invalid", factorialFault.getMessage());
    }

    /**
     * Service fault wrappers expose fault beans.
     */
    @Test
    void serviceFaultWrappersExposeFaultBeans() {
        com.revinate.sample.datatype.FibonacciFault fibonacciFaultInfo = new com.revinate.sample.datatype.FibonacciFault();
        Throwable cause = new IllegalArgumentException("cause");

        com.revinate.sample.service.FibonacciFault fibonacciFault = new com.revinate.sample.service.FibonacciFault(
                "fibonacci-error", fibonacciFaultInfo, cause);

        assertEquals("fibonacci-error", fibonacciFault.getMessage());
        assertSame(cause, fibonacciFault.getCause());
        assertSame(fibonacciFaultInfo, fibonacciFault.getFaultInfo());

        com.revinate.sample.datatype.FactorialFault factorialFaultInfo = new com.revinate.sample.datatype.FactorialFault();
        FactorialFault factorialFault = new FactorialFault("factorial-error", factorialFaultInfo, cause);

        assertEquals("factorial-error", factorialFault.getMessage());
        assertSame(cause, factorialFault.getCause());
        assertSame(factorialFaultInfo, factorialFault.getFaultInfo());
    }

    /**
     * Sample service constructors and port accessors are usable.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void sampleServiceConstructorsAndPortAccessorsAreUsable() throws Exception {
        SampleService defaultService = new SampleService();
        assertNotNull(defaultService);
        assertNotNull(defaultService.getFibonacciPort());
        assertNotNull(defaultService.getFactorialPort());

        URL wsdl = getClass().getClassLoader().getResource("sample/wsdl/SampleService.wsdl");
        assertNotNull(wsdl);
        QName qName = new QName("http://www.revinate.com/sample", "SampleService");

        assertEquals(qName, new SampleService(wsdl).getServiceName());
        WebServiceFeature[] features = new WebServiceFeature[0];
        assertEquals(qName, new SampleService(features).getServiceName());
        assertEquals(qName, new SampleService(wsdl, features).getServiceName());
        SampleService configured = new SampleService(wsdl, qName, features);
        MTOMFeature mtom = new MTOMFeature(true);
        BindingProvider fibonacci = (BindingProvider) configured.getFibonacciPort(mtom);
        BindingProvider factorial = (BindingProvider) configured.getFactorialPort(mtom);
        assertTrue(((SOAPBinding) fibonacci.getBinding()).isMTOMEnabled());
        assertTrue(((SOAPBinding) factorial.getBinding()).isMTOMEnabled());

        SampleService explicitService = new SampleService(wsdl, qName);
        assertNotNull(explicitService);
        assertNotNull(explicitService.getFibonacciPort());
        assertNotNull(explicitService.getFactorialPort());
    }
}
