/*
 * This project is dual-licensed under the terms of the Common Development and Distribution License (CDDL) v1.0 and the GNU General Public License (GPL) v2.0 with Classpath Exception.
 *
 * You may choose either license.
 *
 * See LICENSE-CDDL-1.0 and LICENSE-GPL-2.0-CE for full license texts.
 */
package com.revinate.ws.spring;

import com.sun.istack.NotNull;
import com.sun.xml.ws.api.BindingID;
import com.sun.xml.ws.api.WSBinding;
import com.sun.xml.ws.api.pipe.TubelineAssembler;
import com.sun.xml.ws.api.pipe.TubelineAssemblerFactory;
import com.sun.xml.ws.api.server.BoundEndpoint;
import com.sun.xml.ws.api.server.Container;
import com.sun.xml.ws.api.server.InstanceResolver;
import com.sun.xml.ws.api.server.Invoker;
import com.sun.xml.ws.api.server.SDDocumentSource;
import com.sun.xml.ws.api.server.WSEndpoint;
import com.sun.xml.ws.binding.BindingImpl;
import com.sun.xml.ws.server.EndpointFactory;
import com.sun.xml.ws.server.ServerRtException;
import com.sun.xml.ws.util.xml.XmlUtil;

import jakarta.servlet.ServletContext;
import jakarta.xml.ws.BindingType;
import jakarta.xml.ws.WebServiceFeature;
import jakarta.xml.ws.handler.Handler;
import jakarta.xml.ws.http.HTTPBinding;
import jakarta.xml.ws.soap.SOAPBinding;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import javax.xml.namespace.QName;

import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.web.context.ServletContextAware;
import org.xml.sax.EntityResolver;

/**
 * Endpoint. A service object and the infrastructure around it.
 *
 * @author Kohsuke Kawaguchi
 */
public class SpringService implements FactoryBean<WSEndpoint>, ServletContextAware, InitializingBean {

    /** The impl type. */
    @NotNull
    private Class<?> implType;

    /** The invoker. */
    // everything else can be null
    private Invoker invoker;

    /** The service name. */
    private QName serviceName;

    /** The port name. */
    private QName portName;

    /** The container. */
    private Container container;

    /**
     * Source for the service's primary WSDL. Set by {@link #afterPropertiesSet()}.
     */
    private SDDocumentSource primaryWsdl;

    /**
     * Resource for the service's primary WSDL.
     *
     * @see #setPrimaryWsdl(Object)
     */
    private Object primaryWSDLResource;

    /**
     * Sources for the service's metadata. Set by {@link #afterPropertiesSet()}.
     */
    private Collection<? extends SDDocumentSource> metadata;

    /**
     * Resources for the service's metadata.
     *
     * @see #setMetadata(java.util.Collection)
     */
    private Collection<Object> metadataResources;

    /**
     * Entity resolver to use for resolving XML resources.
     *
     * @see #setResolver(org.xml.sax.EntityResolver)
     */
    private EntityResolver resolver;

    /**
     * Either {@link TubelineAssembler} or {@link TubelineAssemblerFactory}.
     */
    private Object assembler;

    // binding.

    // either everything is null, in which case we default to SOAP 1.1 + features from annotation

    /** The binding. */
    // ... or a WSBinding configured externally
    private WSBinding binding;

    /** The binding ID. */
    // ... or a BindingID and features
    private BindingID bindingID;

    /** The features. */
    private List<WebServiceFeature> features;

    /**
     * Technically speaking, handlers belong to {@link WSBinding} and as such it should be configured there, but it's
     * just more convenient to let people do so at this object, because often people use a stock binding ID constant
     * instead of a configured {@link WSBinding} bean.
     */
    private List<Handler> handlers;

    /** The servlet context. */
    private ServletContext servletContext;

    /**
     * Set automatically by Spring if JAX-WS is used inside web container.
     */
    @Override
    public void setServletContext(ServletContext servletContext) {
        this.servletContext = servletContext;
    }

    /**
     * Fully qualified class name of the SEI class. Required.
     *
     * @param implType
     *            the new impl
     */
    public void setImpl(Class implType) {
        this.implType = implType;
    }

    /**
     * Sets the bean that implements the web service methods.
     *
     * @param sei
     *            the new bean
     */
    public void setBean(Object sei) {
        this.invoker = InstanceResolver.createSingleton(sei).createInvoker();
        if (this.implType == null) {
            // sei could be a AOP proxy, so getClass() is not always reliable.
            // so if set explicitly via setImpl, don't override that.
            this.implType = sei.getClass();
        }
    }

    /**
     * Sets {@link Invoker} for this endpoint. Defaults to {@link InstanceResolver#createDefault(Class) the standard
     * invoker}.
     *
     * @param invoker
     *            the new invoker
     */
    public void setInvoker(Invoker invoker) {
        this.invoker = invoker;
    }

    /**
     * Sets the {@link TubelineAssembler} or {@link TubelineAssemblerFactory} instance.
     * <p>
     * This is an advanced configuration option for those who would like to control what processing JAX-WS runtime
     * performs. The default value is {@code null}, in which case the {@link TubelineAssemblerFactory} is looked up from
     * the <code>META-INF/services</code>.
     *
     * @param assembler
     *            the new assembler
     */
    public void setAssembler(Object assembler) {
        if (assembler instanceof TubelineAssembler || assembler instanceof TubelineAssemblerFactory) {
            this.assembler = assembler;
        } else {
            throw new IllegalArgumentException("Invalid type for assembler " + assembler);
        }
    }

    /**
     * Sets the service name of this endpoint. Defaults to the name inferred from the impl attribute.
     *
     * @param serviceName
     *            the new service name
     */
    public void setServiceName(QName serviceName) {
        this.serviceName = serviceName;
    }

    /**
     * Sets the port name of this endpoint. Defaults to the name inferred from the impl attribute.
     *
     * @param portName
     *            the new port name
     */
    public void setPortName(QName portName) {
        this.portName = portName;
    }

    /**
     * Sets the custom {@link Container}. Optional.
     *
     * @param container
     *            the new container
     */
    // TODO: how to set the default container?
    public void setContainer(Container container) {
        this.container = container;
    }

    /**
     * Accepts an externally configured {@link WSBinding} for advanced users.
     *
     * @param binding
     *            the new binding
     */
    // is there a better way to do this in Spring?
    // http://opensource.atlassian.com/projects/spring/browse/SPR-2528?page=all
    // says it doesn't support method overloading, so that's out.
    public void setBinding(WSBinding binding) {
        this.binding = binding;
    }

    /**
     * Sets the binding ID, such as <code>{@value SOAPBinding#SOAP11HTTP_BINDING}</code> or
     * <code>{@value SOAPBinding#SOAP12HTTP_BINDING}</code>.
     * <p>
     * If none is specified, {@link BindingType} annotation on SEI is consulted. If that fails,
     * {@link SOAPBinding#SOAP11HTTP_BINDING}.
     *
     * @param id
     *            the new binding ID
     *
     * @see SOAPBinding#SOAP11HTTP_BINDING
     * @see SOAPBinding#SOAP12HTTP_BINDING
     * @see HTTPBinding#HTTP_BINDING
     */
    public void setBindingID(String id) {
        this.bindingID = BindingID.parse(id);
    }

    /**
     * {@link WebServiceFeature}s that are activated in this endpoint.
     *
     * @param features
     *            the new features
     */
    public void setFeatures(List<WebServiceFeature> features) {
        this.features = features;
    }

    /**
     * {@link Handler}s for this endpoint. Note that the order is significant.
     * <p>
     * If there's just one handler and that handler is declared elsewhere, you can use this as a nested attribute like
     * <code>handlers="#myHandler"</code>. Or otherwise a nested &lt;bean&gt; or &lt;ref&gt; tag can be used to specify
     * multiple handlers.
     *
     * @param handlers
     *            the new handlers
     */
    public void setHandlers(List<Handler> handlers) {
        this.handlers = handlers;
    }

    /**
     * Optional WSDL for this endpoint.
     * <p>
     * Defaults to the WSDL discovered in <code>META-INF/wsdl</code>,
     * <p>
     * It can be either {@link String}, {@link URL}, or {@link SDDocumentSource}.
     * <p>
     * If <code>primaryWsdl</code> is a <code>String</code>, {@link ServletContext} (if available) and
     * {@link ClassLoader} are searched for this path, then failing that, it's treated as an absolute {@link URL}.
     *
     * @param primaryWsdl
     *            the new primary wsdl
     *
     * @throws IOException
     *             Signals that an I/O exception has occurred.
     */
    public void setPrimaryWsdl(Object primaryWsdl) throws IOException {
        this.primaryWSDLResource = primaryWsdl;
    }

    /**
     * Optional metadata for this endpoint.
     * <p>
     * The collection can contain {@link String}, {@link URL}, or {@link SDDocumentSource} elements.
     * <p>
     * If element is a <code>String</code>, {@link ServletContext} (if available) and {@link ClassLoader} are searched
     * for this path, then failing that, it's treated as an absolute {@link URL}.
     *
     * @param metadata
     *            the new metadata
     */
    public void setMetadata(Collection<Object> metadata) {
        this.metadataResources = metadata;
    }

    /**
     * Sets the {@link EntityResolver} to be used for resolving schemas/WSDLs that are referenced. Optional.
     * <p>
     * If omitted, the default catalog resolver is created by looking at <code>/WEB-INF/jax-ws-catalog.xml</code> (if we
     * run as a servlet) or <code>/META-INF/jax-ws-catalog.xml</code> (otherwise.)
     *
     * @param resolver
     *            the new resolver
     */
    public void setResolver(EntityResolver resolver) {
        this.resolver = resolver;
    }

    /**
     * Lazily created {@link WSEndpoint} instance.
     */
    private WSEndpoint<?> endpoint;

    /**
     * Instantiates a new spring service.
     */
    public SpringService() {
    }

    @Override
    public WSEndpoint<?> getObject() throws Exception {
        if (endpoint == null) {
            if (binding == null) {
                if (bindingID == null) {
                    bindingID = BindingID.parse(implType);
                }
                if (features == null || features.isEmpty()) {
                    binding = BindingImpl.create(bindingID);
                } else {
                    binding = BindingImpl.create(bindingID, features.toArray(new WebServiceFeature[features.size()]));
                }
            } else {
                if (bindingID != null) {
                    throw new IllegalStateException("Both bindingID and binding are configured");
                }
                if (features != null) {
                    throw new IllegalStateException("Both features and binding are configured");
                }
            }

            // configure handlers. doing this here ensures
            // that we are not doing this more than once.
            if (handlers != null) {
                List<Handler> chain = binding.getHandlerChain();
                chain.addAll(handlers);
                binding.setHandlerChain(chain);
            }

            if (primaryWsdl == null) {
                // attempt to find it on the impl class.
                EndpointFactory.verifyImplementorClass(implType, null);
                String wsdlLocation = EndpointFactory.getWsdlLocation(implType);
                if (wsdlLocation != null) {
                    primaryWsdl = convertStringToSource(wsdlLocation);
                }
            }

            // resolver defaulting.
            EntityResolver resolver = this.resolver;
            if (resolver == null) {
                if (servletContext != null) {
                    resolver = XmlUtil.createEntityResolver(servletContext.getResource("/WEB-INF/jax-ws-catalog.xml"));
                } else {
                    resolver = XmlUtil.createEntityResolver(
                            getClass().getClassLoader().getResource("/META-INF/jax-ws-catalog.xml"));
                }
            }

            endpoint = WSEndpoint.create(implType, false, invoker, serviceName, portName, new ContainerWrapper(),
                    binding, primaryWsdl, metadata, resolver, true);
        }
        return endpoint;
    }

    /**
     * Called automatically by Spring after all properties have been set, including {@link #servletContext}. This
     * implementation creates <code>SDDocumentSource</code>s from the {@link #primaryWSDLResource} and
     * {@link #metadataResources} properties, if provided.
     * <p>
     * See {@link #setMetadata(java.util.Collection)} and {@link #setPrimaryWsdl(Object)} for conversion rules.
     *
     * @throws Exception
     *             if an error occurs while creating <code>SDDocumentSource</code>s from the
     *             {@link #primaryWSDLResource} and {@link #metadataResources} properties
     *
     * @see #resolveSDDocumentSource(Object)
     */
    @Override
    public void afterPropertiesSet() throws Exception {
        if (this.primaryWSDLResource != null) {
            this.primaryWsdl = this.resolveSDDocumentSource(this.primaryWSDLResource);
        }

        if (this.metadataResources != null) {
            List<SDDocumentSource> tempList = new ArrayList<>(this.metadataResources.size());

            for (Object resource : this.metadataResources) {
                tempList.add(this.resolveSDDocumentSource(resource));
            }

            this.metadata = tempList;
        }
    }

    /**
     * Resolves a resource ({@link String}, {@link URL}, or {@link SDDocumentSource}) to a {@link SDDocumentSource}.
     * <p>
     * See {@link #convertStringToSource(String)} for processing rules relating to a <code>String</code> argument.
     *
     * @param resource
     *            the <code>String</code>, <code>URL</code>, or <code>SDDocumentSource</code> to resolve
     *
     * @return a <code>SDDocumentSource</code> for the provided <code>resource</code>
     *
     * @throws IllegalArgumentException
     *             if <code>resource</code> is not an instance of <code>String</code>, <code>URL</code>, or
     *             <code>SDDocumentSource</code>
     *
     * @see #convertStringToSource(String)
     * @see SDDocumentSource#create(java.net.URL)
     */
    private SDDocumentSource resolveSDDocumentSource(Object resource) {
        SDDocumentSource source;

        if (resource instanceof String stringResource) {
            source = this.convertStringToSource(stringResource);
        } else if (resource instanceof URL urlResource) {
            source = SDDocumentSource.create(urlResource);
        } else if (resource instanceof SDDocumentSource sdDocumentSourceResource) {
            source = sdDocumentSourceResource;
        } else {
            throw new IllegalArgumentException(
                    "Unknown type \"" + resource.getClass().getName() + "\" for resource " + resource);
        }

        return source;
    }

    /**
     * Converts {@link String} into {@link SDDocumentSource}.
     * <p>
     * If <code>resourceLocation</code> is a <code>String</code>, {@link ServletContext} (if available) and
     * {@link ClassLoader} are searched for this path, then failing that, it's treated as an absolute {@link URL}.
     *
     * @param resourceLocation
     *            the resource location
     *
     * @return the SD document source
     *
     * @throws ServerRtException
     *             if <code>resourceLocation</code> cannot be resolved through {@link ServletContext} (if available),
     *             {@link ClassLoader}, or as an absolute {@link java.net.URL}.
     */
    private SDDocumentSource convertStringToSource(String resourceLocation) {
        URL url = null;

        if (servletContext != null) {
            // in the servlet environment, consult ServletContext so that we can load
            // WEB-INF/wsdl/... and so on.
            try {
                url = servletContext.getResource(resourceLocation);
            } catch (MalformedURLException e) {
                // ignore it and try the next method
            }
        }

        if (url == null) {
            // also check a resource in classloader.
            ClassLoader cl = implType.getClassLoader();
            url = cl.getResource(resourceLocation);
        }

        if (url == null) {
            try {
                url = URI.create(resourceLocation).toURL();
            } catch (IllegalArgumentException | MalformedURLException e) {
                // ignore it throw exception later
            }
        }

        if (url == null) {
            throw new ServerRtException("cannot.load.wsdl", resourceLocation);
        }

        return SDDocumentSource.create(url);
    }

    @Override
    public boolean isSingleton() {
        return true;
    }

    @Override
    public Class<WSEndpoint> getObjectType() {
        return WSEndpoint.class;
    }

    /**
     * The Class ContainerWrapper.
     */
    private class ContainerWrapper extends Container {

        @Override
        public <T> T getSPI(Class<T> spiType) {
            // allow specified TubelineAssembler to be used
            if (spiType == TubelineAssemblerFactory.class) {
                if (assembler instanceof TubelineAssemblerFactory) {
                    return spiType.cast(assembler);
                }
                if (assembler instanceof TubelineAssembler) {
                    return spiType.cast(new TubelineAssemblerFactory() {
                        @Override
                        public TubelineAssembler doCreate(BindingID bindingID) {
                            return (TubelineAssembler) assembler;
                        }
                    });
                }
            }

            if (spiType == ServletContext.class) {
                return spiType.cast(servletContext);
            }

            if (container != null) {
                // delegate to the specified container
                T t = container.getSPI(spiType);
                if (t != null) {
                    return t;
                }
            }

            if (spiType == com.sun.xml.ws.api.server.Module.class) {
                // fall back default implementation
                return spiType.cast(module);
            }

            return null;
        }

        /** The module. */
        private final com.sun.xml.ws.api.server.Module module = new com.sun.xml.ws.api.server.Module() {
            /** The endpoints. */
            private final List<BoundEndpoint> endpoints = new ArrayList<>();

            @Override
            public @NotNull List<BoundEndpoint> getBoundEndpoints() {
                return endpoints;
            }
        };

        /**
         * Instantiates a new container wrapper.
         */
        private ContainerWrapper() {
        }
    }
}
