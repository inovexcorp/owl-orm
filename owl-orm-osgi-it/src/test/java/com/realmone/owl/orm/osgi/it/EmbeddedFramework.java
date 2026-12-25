/*
 *
 *   owl-orm: A Maven Plugin and API for working with POJOs representing ontological classes on top of RDF4j
 *   Copyright (c) 2024 RealmOne (https://realmone.com/)
 *
 *   Licensed under the MIT License
 */
package com.realmone.owl.orm.osgi.it;

import aQute.bnd.osgi.Builder;
import org.junit.rules.ExternalResource;
import org.junit.rules.TemporaryFolder;
import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.BundleException;
import org.osgi.framework.Constants;
import org.osgi.framework.FrameworkEvent;
import org.osgi.framework.launch.Framework;
import org.osgi.framework.launch.FrameworkFactory;
import org.osgi.framework.wiring.FrameworkWiring;
import org.osgi.util.tracker.ServiceTracker;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

/**
 * An embedded OSGi framework that is started empty for each test and thrown away afterwards.
 */
class EmbeddedFramework extends ExternalResource {

    private static final long TIMEOUT_MILLIS = 5_000;

    private final TemporaryFolder cache = new TemporaryFolder();
    private Framework framework;

    @Override
    protected void before() throws Throwable {
        cache.create();
        framework = ServiceLoader.load(FrameworkFactory.class).iterator().next().newFramework(Map.of(
                Constants.FRAMEWORK_STORAGE, cache.getRoot().getAbsolutePath(),
                // Only java.* comes from the JVM running the tests; everything else must come from a bundle.
                Constants.FRAMEWORK_BOOTDELEGATION, ""));
        framework.start();
    }

    @Override
    protected void after() {
        try {
            framework.stop();
            framework.waitForStop(TIMEOUT_MILLIS);
        } catch (BundleException e) {
            throw new IllegalStateException("Couldn't stop the framework", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            cache.delete();
        }
    }

    /** Install one of the bundles collected by the build. */
    Bundle install(String artifactId) throws BundleException {
        return install(new File(System.getProperty("bundles.directory"), artifactId + ".jar"));
    }

    /** Wrap the RDF4J jars collected by the build into a single bundle, and install it. */
    Bundle installRdf4j() throws Exception {
        try (Builder builder = new Builder()) {
            builder.setBundleSymbolicName("rdf4j");
            builder.setBundleVersion(System.getProperty("rdf4j.version"));
            builder.setProperty(Constants.EXPORT_PACKAGE, "org.eclipse.rdf4j.*;version=${Bundle-Version}");
            builder.setProperty(Constants.IMPORT_PACKAGE, "org.slf4j.*,*;resolution:=optional");
            builder.addClasspath(List.of(new File(System.getProperty("rdf4j.directory")).listFiles()));
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            builder.build().write(bytes);
            if (!builder.isOk()) {
                throw new IllegalStateException("Couldn't wrap RDF4J: " + builder.getErrors());
            }
            return context().installBundle("rdf4j", new ByteArrayInputStream(bytes.toByteArray()));
        }
    }

    /** Install the bundle built by this module. */
    Bundle installConsumer() throws BundleException {
        return install(new File(System.getProperty("consumer.bundle")));
    }

    /**
     * Install a bundle without any classes, which lists the given names as its type metadata.
     */
    Bundle installWithMetadata(String symbolicName, String... metadataClasses) throws BundleException, IOException {
        Manifest manifest = new Manifest();
        Attributes attributes = manifest.getMainAttributes();
        attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
        attributes.putValue(Constants.BUNDLE_MANIFESTVERSION, "2");
        attributes.putValue(Constants.BUNDLE_SYMBOLICNAME, symbolicName);
        attributes.putValue(Constants.IMPORT_PACKAGE, "com.realmone.owl.orm");

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (JarOutputStream jar = new JarOutputStream(bytes, manifest)) {
            jar.putNextEntry(new JarEntry("META-INF/services/com.realmone.owl.orm.TypeMetadata"));
            jar.write(String.join("\n", metadataClasses).getBytes(StandardCharsets.UTF_8));
            jar.closeEntry();
        }
        return context().installBundle(symbolicName, new ByteArrayInputStream(bytes.toByteArray()));
    }

    void start(Collection<Bundle> bundles) throws BundleException {
        for (Bundle bundle : bundles) {
            if (bundle.getHeaders().get(Constants.FRAGMENT_HOST) == null) {
                bundle.start();
            }
        }
    }

    /** Rewire a bundle, giving it a new class loader. */
    void refresh(Bundle bundle) throws InterruptedException {
        CountDownLatch refreshed = new CountDownLatch(1);
        framework.adapt(FrameworkWiring.class).refreshBundles(List.of(bundle), event -> {
            if (event.getType() == FrameworkEvent.PACKAGES_REFRESHED) {
                refreshed.countDown();
            }
        });
        if (!refreshed.await(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) {
            throw new AssertionError("Timed out refreshing " + bundle);
        }
    }

    /** Wait for a service, whichever version of its interface it was registered with. */
    Object service(String name) throws InterruptedException {
        ServiceTracker<Object, Object> tracker = new ServiceTracker<>(context(), name, null);
        tracker.open(true);
        try {
            Object service = tracker.waitForService(TIMEOUT_MILLIS);
            if (service == null) {
                throw new AssertionError("Service never appeared: " + name);
            }
            return service;
        } finally {
            tracker.close();
        }
    }

    private Bundle install(File file) throws BundleException {
        return context().installBundle(file.toURI().toString());
    }

    private BundleContext context() {
        return framework.getBundleContext();
    }
}
