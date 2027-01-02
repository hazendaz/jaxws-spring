/*
 * This project is dual-licensed under the terms of the Common Development and Distribution License (CDDL) v1.0 and the GNU General Public License (GPL) v2.0 with Classpath Exception.
 *
 * You may choose either license.
 *
 * See LICENSE-CDDL-1.0 and LICENSE-GPL-2.0-CE for full license texts.
 */
package com.revinate.ws.spring.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.xml.ws.transport.http.servlet.ServletAdapterList;
import com.sun.xml.ws.transport.http.servlet.WSServletDelegate;

import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.support.GenericWebApplicationContext;

/**
 * Tests for {@link WSSpringServlet}.
 */
public class WSSpringServletTest {

    /**
     * Instantiates a new ws spring servlet test.
     */
    public WSSpringServletTest() {
    }

    /**
     * Sets the application context injects only web application context.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void setApplicationContextInjectsOnlyWebApplicationContext() throws Exception {
        WSSpringServlet servlet = new WSSpringServlet();

        servlet.setApplicationContext(new GenericApplicationContext());
        assertNull(readField(servlet, "webApplicationContext"));

        GenericWebApplicationContext webContext = new GenericWebApplicationContext();
        servlet.setApplicationContext(webContext);

        assertSame(webContext, readField(servlet, "webApplicationContext"));
        assertTrue((Boolean) readField(servlet, "webApplicationContextInjected"));
    }

    /**
     * Inits the web application context returns existing context.
     */
    @Test
    void initWebApplicationContextReturnsExistingContext() {
        GenericWebApplicationContext webContext = new GenericWebApplicationContext();
        WSSpringServlet servlet = new WSSpringServlet(webContext);

        assertSame(webContext, servlet.initWebApplicationContext());
    }

    /**
     * Inits the resolves context from servlet context and creates delegate.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void initResolvesContextFromServletContextAndCreatesDelegate() throws Exception {
        GenericWebApplicationContext webContext = new GenericWebApplicationContext();
        webContext.refresh();

        Map<String, Object> attributes = new HashMap<>();
        attributes.put(WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE, webContext);
        ServletContext servletContext = servletContext(attributes);

        WSSpringServlet servlet = new WSSpringServlet();
        servlet.init(new SimpleServletConfig(servletContext));

        assertSame(webContext, readField(servlet, "webApplicationContext"));
        assertNotNull(readField(servlet, "delegate"));

        webContext.close();
    }

    /**
     * Destroy closes owned context and always destroys delegate.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void destroyClosesOwnedContextAndAlwaysDestroysDelegate() throws Exception {
        GenericWebApplicationContext webContext = new GenericWebApplicationContext();
        webContext.refresh();

        WSSpringServlet servlet = new WSSpringServlet();
        RecordingDelegate delegate = new RecordingDelegate(servletContext(new HashMap<>()));
        writeField(servlet, "webApplicationContext", webContext);
        writeField(servlet, "webApplicationContextInjected", false);
        writeField(servlet, "delegate", delegate);

        servlet.destroy();

        assertEquals(1, delegate.destroyCalls);
        org.junit.jupiter.api.Assertions.assertFalse(webContext.isActive());
        assertNull(readField(servlet, "delegate"));
    }

    /**
     * Destroy does not close injected context.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void destroyDoesNotCloseInjectedContext() throws Exception {
        GenericWebApplicationContext webContext = new GenericWebApplicationContext();
        webContext.refresh();

        WSSpringServlet servlet = new WSSpringServlet();
        RecordingDelegate delegate = new RecordingDelegate(servletContext(new HashMap<>()));
        writeField(servlet, "webApplicationContext", webContext);
        writeField(servlet, "webApplicationContextInjected", true);
        writeField(servlet, "delegate", delegate);

        servlet.destroy();

        assertTrue(webContext.isActive());
        webContext.close();
    }

    /**
     * Http methods delegate to WS servlet delegate.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void httpMethodsDelegateToWSServletDelegate() throws Exception {
        GenericWebApplicationContext webContext = new GenericWebApplicationContext();
        webContext.refresh();

        Map<String, Object> attributes = new HashMap<>();
        attributes.put(WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE, webContext);
        ServletContext servletContext = servletContext(attributes);

        WSSpringServlet servlet = new WSSpringServlet();
        servlet.init(new SimpleServletConfig(servletContext));

        RecordingDelegate delegate = new RecordingDelegate(servletContext);
        writeField(servlet, "delegate", delegate);

        HttpServletRequest request = proxy(HttpServletRequest.class);
        HttpServletResponse response = proxy(HttpServletResponse.class);

        servlet.doGet(request, response);
        servlet.doPost(request, response);
        servlet.doPut(request, response);
        servlet.doDelete(request, response);
        servlet.doHead(request, response);

        assertEquals(1, delegate.getCalls);
        assertEquals(1, delegate.postCalls);
        assertEquals(1, delegate.putCalls);
        assertEquals(1, delegate.deleteCalls);
        assertEquals(1, delegate.headCalls);

        webContext.close();
    }

    /**
     * Read field.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void initUsesConstructorContextAndCreatesEachDistinctBindingOnce() throws Exception {
        ArrayList<ServletAdapterList> owners = new ArrayList<>();
        SpringBinding binding = new SpringBinding() {
            @Override
            public void create(ServletAdapterList owner) {
                owners.add(owner);
            }
        };
        WebApplicationContext context = proxy(WebApplicationContext.class, (method, args) -> {
            if ("getBeansOfType".equals(method) && args[0] == SpringBinding.class) {
                return Map.of("echo", binding, "alias", binding);
            }
            return null;
        });
        WSSpringServlet servlet = new WSSpringServlet(context);
        servlet.setApplicationContext(proxy(WebApplicationContext.class));
        servlet.init(new SimpleServletConfig(servletContext(new HashMap<>())));
        try {
            assertSame(context, servlet.initWebApplicationContext());
            assertEquals(1, owners.size());
            assertNotNull(owners.get(0));
        } finally {
            servlet.destroy();
        }
        assertNull(readField(servlet, "delegate"));
    }

    /**
     * Read field.
     *
     * @param target
     *            the target
     * @param name
     *            the name
     *
     * @return the object
     *
     * @throws Exception
     *             the exception
     */
    private Object readField(Object target, String name) throws Exception {
        Field field = WSSpringServlet.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    /**
     * Write field.
     *
     * @param target
     *            the target
     * @param name
     *            the name
     * @param value
     *            the value
     *
     * @throws Exception
     *             the exception
     */
    private void writeField(Object target, String name, Object value) throws Exception {
        Field field = WSSpringServlet.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    /**
     * Servlet context.
     *
     * @param attributes
     *            the attributes
     *
     * @return the servlet context
     */
    private static ServletContext servletContext(Map<String, Object> attributes) {
        return proxy(ServletContext.class, (methodName, args) -> {
            if ("getAttribute".equals(methodName)) {
                return attributes.get(args[0]);
            }
            if ("setAttribute".equals(methodName)) {
                attributes.put((String) args[0], args[1]);
                return null;
            }
            if ("removeAttribute".equals(methodName)) {
                attributes.remove(args[0]);
                return null;
            }
            return null;
        });
    }

    /**
     * Proxy.
     *
     * @param <T>
     *            the generic type
     * @param type
     *            the type
     *
     * @return the t
     */
    private static <T> T proxy(Class<T> type) {
        return proxy(type, (name, args) -> null);
    }

    /**
     * Proxy.
     *
     * @param <T>
     *            the generic type
     * @param type
     *            the type
     * @param invocations
     *            the invocations
     *
     * @return the t
     */
    private static <T> T proxy(Class<T> type, Invocations invocations) {
        return type
                .cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
                    Object value = invocations.call(method.getName(), args == null ? new Object[0] : args);
                    if (value != null) {
                        return value;
                    }
                    Class<?> returnType = method.getReturnType();
                    if (!returnType.isPrimitive()) {
                        return null;
                    }
                    if (returnType == boolean.class) {
                        return false;
                    }
                    if (returnType == char.class) {
                        return '\0';
                    }
                    return 0;
                }));
    }

    /**
     * The Interface Invocations.
     */
    private interface Invocations {

        /**
         * Call.
         *
         * @param methodName
         *            the method name
         * @param args
         *            the args
         *
         * @return the object
         */
        Object call(String methodName, Object[] args);
    }

    /**
     * The Class SimpleServletConfig.
     */
    private static final class SimpleServletConfig implements ServletConfig {

        /** The servlet context. */
        private final ServletContext servletContext;

        /**
         * Instantiates a new simple servlet config.
         *
         * @param servletContext
         *            the servlet context
         */
        private SimpleServletConfig(ServletContext servletContext) {
            this.servletContext = servletContext;
        }

        @Override
        public String getServletName() {
            return "WSSpringServletTest";
        }

        @Override
        public ServletContext getServletContext() {
            return servletContext;
        }

        @Override
        public String getInitParameter(String name) {
            return null;
        }

        @Override
        public java.util.Enumeration<String> getInitParameterNames() {
            return java.util.Collections.emptyEnumeration();
        }
    }

    /**
     * The Class RecordingDelegate.
     */
    private static final class RecordingDelegate extends WSServletDelegate {

        /** The destroy calls. */
        private int destroyCalls;

        /** The get calls. */
        private int getCalls;

        /** The post calls. */
        private int postCalls;

        /** The put calls. */
        private int putCalls;

        /** The delete calls. */
        private int deleteCalls;

        /** The head calls. */
        private int headCalls;

        /**
         * Instantiates a new recording delegate.
         *
         * @param servletContext
         *            the servlet context
         */
        private RecordingDelegate(ServletContext servletContext) {
            super(new ArrayList<>(), servletContext);
        }

        @Override
        public void destroy() {
            destroyCalls++;
        }

        @Override
        public void doHead(HttpServletRequest request, HttpServletResponse response, ServletContext servletContext) {
            headCalls++;
        }

        @Override
        public void doGet(HttpServletRequest request, HttpServletResponse response, ServletContext servletContext) {
            getCalls++;
        }

        @Override
        public void doPost(HttpServletRequest request, HttpServletResponse response, ServletContext servletContext) {
            postCalls++;
        }

        @Override
        public void doPut(HttpServletRequest request, HttpServletResponse response, ServletContext servletContext) {
            putCalls++;
        }

        @Override
        public void doDelete(HttpServletRequest request, HttpServletResponse response, ServletContext servletContext) {
            deleteCalls++;
        }
    }
}
