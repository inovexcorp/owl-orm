/*
 *
 *   owl-orm: A Maven Plugin and API for working with POJOs representing ontological classes on top of RDF4j
 *   Copyright (c) 2024 RealmOne (https://realmone.com/)
 *
 *   Licensed under the MIT License
 */
package com.realmone.owl.orm.osgi.it;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.osgi.framework.Bundle;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Runs the real bundles in a real framework. Each test runs with the API and engine installed in both orders, since the
 * framework may use that to choose between bundles that export the same package.
 */
@RunWith(Parameterized.class)
public class OsgiBundlesIT {

    private static final String API = "com.realmone.owl.orm.";
    private static final String LIBRARY = "com.realmone.owl.orm.osgi.it.library.";
    private static final Set<String> LIBRARY_TYPES = Set.of(LIBRARY + "Agent", LIBRARY + "Person", LIBRARY + "Author",
            LIBRARY + "Book");

    @Parameterized.Parameters(name = "{0} first")
    public static Object[][] installOrders() {
        return new Object[][]{{"owl-orm-api", "owl-orm-engine"}, {"owl-orm-engine", "owl-orm-api"}};
    }

    @Rule
    public final EmbeddedFramework framework = new EmbeddedFramework();

    private final List<String> artifacts;
    private final Map<String, Bundle> bundles = new LinkedHashMap<>();

    public OsgiBundlesIT(String first, String second) {
        artifacts = List.of(first, second, "owl-orm-types", "owl-orm-osgi", "slf4j-api", "slf4j-simple",
                "org.apache.felix.scr", "org.osgi.service.component", "org.osgi.util.promise",
                "org.osgi.util.function");
    }

    @Before
    public void startBundles() throws Exception {
        for (String artifact : artifacts) {
            bundles.put(artifact, framework.install(artifact));
        }
        bundles.put("rdf4j", framework.installRdf4j());
        framework.start(bundles.values());
    }

    @Test
    public void servicesAreRegistered() throws Exception {
        framework.service(API + "ThingFactory");
        framework.service(API + "TypeRegistry");
        framework.service(API + "types.ValueConverterRegistry");
        framework.service(API + "osgi.OsgiThingFactory");
    }

    @Test
    public void bundlesShareOneCopyOfTheApi() throws Exception {
        bundles.put("consumer", startConsumer());
        Class<?> thing = bundles.get("owl-orm-api").loadClass(API + "Thing");
        for (String user : List.of("owl-orm-engine", "owl-orm-osgi", "consumer")) {
            Assert.assertSame("Thing as seen by " + user, thing, bundles.get(user).loadClass(API + "Thing"));
        }
        // The types bundle doesn't use Thing, but its exceptions extend one from the same package.
        Assert.assertSame("OrmException as seen by owl-orm-types",
                bundles.get("owl-orm-api").loadClass(API + "OrmException"),
                bundles.get("owl-orm-types").loadClass(API + "types.ValueConversionException").getSuperclass());
    }

    @Test
    public void consumerTypesAreRegistered() throws Exception {
        Assert.assertEquals(Set.of(), registeredTypes());
        startConsumer();
        Assert.assertEquals(LIBRARY_TYPES, registeredTypes());
    }

    @Test
    public void consumerStartedBeforeTheRegistryIsRegistered() throws Exception {
        bundles.get("owl-orm-osgi").stop();
        startConsumer();
        bundles.get("owl-orm-osgi").start();
        Assert.assertEquals(LIBRARY_TYPES, registeredTypes());
    }

    @Test
    public void consumerCanUseThings() throws Exception {
        startConsumer();
        Assert.assertEquals("Ada 42", run("createAndRead"));
        Assert.assertEquals("Ada true", run("link"));
        Assert.assertEquals("urn://library#Author true", run("mostSpecific"));
    }

    @Test
    public void typesFollowTheConsumerLifecycle() throws Exception {
        Bundle consumer = startConsumer();
        Class<?> original = consumer.loadClass(LIBRARY + "Agent");

        consumer.stop();
        Assert.assertEquals(Set.of(), registeredTypes());
        consumer.start();
        Assert.assertEquals(LIBRARY_TYPES, registeredTypes());

        framework.refresh(consumer);
        Class<?> reloaded = consumer.loadClass(LIBRARY + "Agent");
        Assert.assertNotSame("Refreshing should give the bundle new classes", original, reloaded);
        Assert.assertTrue(registeredClasses().contains(reloaded));
        Assert.assertFalse("Classes from before the refresh shouldn't linger", registeredClasses().contains(original));
        Assert.assertEquals("Ada true", run("link"));
    }

    @Test
    public void brokenMetadataDoesNotAffectOtherBundles() throws Exception {
        Bundle broken = framework.installWithMetadata("broken", "does.not.Exist");
        broken.start();
        startConsumer();
        Assert.assertEquals(LIBRARY_TYPES, registeredTypes());
    }

    @Test
    public void brokenMetadataDoesNotStopTheRegistryFromStarting() throws Exception {
        bundles.get("owl-orm-osgi").stop();
        framework.installWithMetadata("broken", "does.not.Exist").start();
        startConsumer();
        bundles.get("owl-orm-osgi").start();
        Assert.assertEquals(LIBRARY_TYPES, registeredTypes());
    }

    private Bundle startConsumer() throws Exception {
        Bundle consumer = framework.installConsumer();
        consumer.start();
        return consumer;
    }

    @SuppressWarnings("unchecked")
    private String run(String scenario) throws Exception {
        return ((Function<String, String>) framework.service(Function.class.getName())).apply(scenario);
    }

    private Set<String> registeredTypes() throws Exception {
        return registeredClasses().stream().map(Class::getName).collect(Collectors.toSet());
    }

    private List<Class<?>> registeredClasses() throws Exception {
        // Our own classpath has a different TypeRegistry to the one in the framework, so go through reflection.
        Object registry = framework.service(API + "TypeRegistry");
        List<Class<?>> types = new ArrayList<>();
        for (Object type : (Set<?>) registry.getClass().getMethod("getRegisteredTypes").invoke(registry)) {
            types.add((Class<?>) type);
        }
        return types;
    }
}
