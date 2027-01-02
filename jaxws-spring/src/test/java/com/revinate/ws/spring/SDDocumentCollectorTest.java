/*
 * This project is dual-licensed under the terms of the Common Development and Distribution License (CDDL) v1.0 and the GNU General Public License (GPL) v2.0 with Classpath Exception.
 *
 * You may choose either license.
 *
 * See LICENSE-CDDL-1.0 and LICENSE-GPL-2.0-CE for full license texts.
 */
package com.revinate.ws.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests for {@link SDDocumentCollector}.
 */
public class SDDocumentCollectorTest {

    /** The temp dir. */
    @TempDir
    Path tempDir;

    /**
     * Instantiates a new sd document collector test.
     */
    public SDDocumentCollectorTest() {
    }

    /**
     * Collect docs returns wsdl and xsd from directory.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void collectDocsReturnsWsdlAndXsdFromDirectory() throws Exception {
        Path docsDir = Files.createDirectory(tempDir.resolve("sample-docs"));
        Files.writeString(docsDir.resolve("service.wsdl"), "wsdl");
        Files.writeString(docsDir.resolve("schema.xsd"), "xsd");
        Files.writeString(docsDir.resolve("ignore.txt"), "text");
        Path nestedDir = Files.createDirectory(docsDir.resolve("nested"));
        Files.writeString(nestedDir.resolve("nested.wsdl"), "wsdl");

        ClassLoader cl = new FixedResourceClassLoader("sample-docs", docsDir.toUri().toURL());

        Map<URL, Object> docs = SDDocumentCollector.collectDocs("sample-docs", cl);

        assertEquals(3, docs.size());
        Set<String> fileNames = docs.keySet().stream().map(this::extractFileName).collect(Collectors.toSet());
        assertTrue(fileNames.contains("service.wsdl"));
        assertTrue(fileNames.contains("schema.xsd"));
        assertTrue(fileNames.contains("nested.wsdl"));
    }

    /**
     * Collect docs returns wsdl and xsd from jar resource.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void collectDocsReturnsWsdlAndXsdFromJarResource() throws Exception {
        Path jarFile = tempDir.resolve("docs.jar");
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jarFile))) {
            writeJarEntry(output, "sample/service.wsdl", "wsdl");
            writeJarEntry(output, "sample/schema.xsd", "xsd");
            writeJarEntry(output, "sample/ignore.txt", "text");
        }

        URL resourceUrl = URI.create("jar:" + jarFile.toUri() + "!/sample").toURL();
        ClassLoader classLoader = new FixedResourceClassLoader("sample", resourceUrl);

        Map<URL, Object> docs = SDDocumentCollector.collectDocs("sample", classLoader);

        assertEquals(2, docs.size());
        Set<String> fileNames = docs.keySet().stream().map(this::extractFileName).collect(Collectors.toSet());
        assertTrue(fileNames.contains("service.wsdl"));
        assertTrue(fileNames.contains("schema.xsd"));
    }

    /**
     * Collect docs returns empty map when resource is missing.
     */
    @Test
    void collectDocsReturnsEmptyMapWhenResourceIsMissing() {
        ClassLoader cl = new FixedResourceClassLoader("other", null);

        Map<URL, Object> docs = SDDocumentCollector.collectDocs("sample-docs", cl);

        assertTrue(docs.isEmpty());
    }

    /**
     * Write jar entry.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void collectDocsSearchesOnlyRequestedArchiveAndDirectory() throws Exception {
        Path outer = tempDir.resolve("app.jar");
        try (JarOutputStream app = new JarOutputStream(Files.newOutputStream(outer))) {
            writeJarEntry(app, "lib/", "");
            writeJarEntry(app, "docs/outer.wsdl", "outer");
            app.putNextEntry(new JarEntry("lib/services.jar"));
            try (JarOutputStream services = new JarOutputStream(app)) {
                writeJarEntry(services, "docs/", "");
                writeJarEntry(services, "docs/service.wsdl", "wsdl");
                writeJarEntry(services, "docs/README", "text");
                writeJarEntry(services, "other/schema.xsd", "xsd");
            }
        }

        String root = "jar:" + outer.toUri() + "!/lib/services.jar!/docs";
        ClassLoader loader = new FixedResourceClassLoader("docs", URI.create(root).toURL());

        assertEquals(Set.of(URI.create(root + "/service.wsdl").toURL()),
                SDDocumentCollector.collectDocs("docs", loader).keySet());

        URL missing = URI.create("jar:" + outer.toUri() + "!/lib/missing.jar!/docs").toURL();
        assertTrue(SDDocumentCollector.collectDocs("docs", new FixedResourceClassLoader("docs", missing)).isEmpty());
    }

    /**
     * Collect docs ignores missing archives and non directories.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void collectDocsIgnoresMissingArchivesAndNonDirectories() throws Exception {
        URL missing = URI.create("jar:" + tempDir.resolve("missing.jar").toUri() + "!/docs").toURL();
        URL file = Files.createFile(tempDir.resolve("file")).toUri().toURL();
        for (URL resource : Set.of(missing, file, URI.create("https://example.org/docs").toURL())) {
            assertTrue(
                    SDDocumentCollector.collectDocs("docs", new FixedResourceClassLoader("docs", resource)).isEmpty());
        }
    }

    /**
     * Write jar entry.
     *
     * @param output
     *            the output
     * @param name
     *            the name
     * @param content
     *            the content
     *
     * @throws Exception
     *             the exception
     */
    private void writeJarEntry(JarOutputStream output, String name, String content) throws Exception {
        output.putNextEntry(new JarEntry(name));
        output.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        output.closeEntry();
    }

    /**
     * Extract file name.
     *
     * @param url
     *            the url
     *
     * @return the string
     */
    private String extractFileName(URL url) {
        String path = url.getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /**
     * The Class FixedResourceClassLoader.
     */
    private static final class FixedResourceClassLoader extends ClassLoader {

        /** The resource name. */
        private final String resourceName;

        /** The resource url. */
        private final URL resourceUrl;

        /**
         * Instantiates a new fixed resource class loader.
         *
         * @param resourceName
         *            the resource name
         * @param resourceUrl
         *            the resource url
         */
        private FixedResourceClassLoader(String resourceName, URL resourceUrl) {
            this.resourceName = resourceName;
            this.resourceUrl = resourceUrl;
        }

        @Override
        public URL getResource(String name) {
            if (this.resourceName.equals(name)) {
                return this.resourceUrl;
            }
            return null;
        }
    }
}
