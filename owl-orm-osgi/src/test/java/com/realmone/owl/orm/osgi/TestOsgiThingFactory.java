/*
 *
 *   owl-orm: A Maven Plugin and API for working with POJOs representing ontological classes on top of RDF4j
 *   Copyright (c) 2024 RealmOne (https://realmone.com/)
 *
 *   Licensed under the MIT License
 */
package com.realmone.owl.orm.osgi;

import com.realmone.owl.orm.Thing;
import com.realmone.owl.orm.TypeMetadata;
import com.realmone.owl.orm.TypeRegistry;
import com.realmone.owl.orm.annotations.Type;
import com.realmone.owl.orm.basic.SimpleTypeMetadata;
import com.realmone.owl.orm.basic.SimpleTypeRegistry;
import com.realmone.owl.orm.types.ValueConverterRegistry;
import com.realmone.owl.orm.types.impl.DefaultValueConverterRegistry;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.Resource;
import org.eclipse.rdf4j.model.ValueFactory;
import org.eclipse.rdf4j.model.impl.LinkedHashModel;
import org.eclipse.rdf4j.model.impl.SimpleValueFactory;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Tests how {@link OsgiThingFactory} finds things by their registered types. How it runs in an OSGi framework is covered
 * by the owl-orm-osgi-it module.
 */
public class TestOsgiThingFactory {

    private static final String NS = "urn://test#";
    private static final ValueFactory VF = SimpleValueFactory.getInstance();

    private static final IRI AGENT = VF.createIRI(NS, "Agent");
    private static final IRI PERSON = VF.createIRI(NS, "Person");
    private static final IRI AUTHOR = VF.createIRI(NS, "Author");
    private static final IRI BOOK = VF.createIRI(NS, "Book");

    private static final IRI ALICE = VF.createIRI("urn://alice");
    private static final IRI BOB = VF.createIRI("urn://bob");
    private static final IRI NOVEL = VF.createIRI("urn://novel");

    @Type(NS + "Agent")
    public interface Agent extends Thing {
    }

    @Type(NS + "Person")
    public interface Person extends Agent {
    }

    @Type(NS + "Author")
    public interface Author extends Person {
    }

    @Type(NS + "Book")
    public interface Book extends Thing {
    }

    private final SimpleTypeRegistry registry = new SimpleTypeRegistry();
    private final Model model = new LinkedHashModel();
    private OsgiThingFactory factory;

    @Before
    public void setUp() throws Exception {
        registry.register(new SimpleTypeMetadata<>(Agent.class, AGENT, Set.of()));
        registry.register(new SimpleTypeMetadata<>(Person.class, PERSON, Set.of(AGENT)));
        registry.register(new SimpleTypeMetadata<>(Author.class, AUTHOR, Set.of(PERSON, AGENT)));
        registry.register(new SimpleTypeMetadata<>(Book.class, BOOK, Set.of()));

        factory = new OsgiThingFactory();
        inject(TypeRegistry.class, registry);
        inject(ValueConverterRegistry.class, new DefaultValueConverterRegistry());
        factory.activate();

        factory.create(Author.class, ALICE, model);
        factory.create(Person.class, BOB, model);
        factory.create(Book.class, NOVEL, model);
    }

    @Test
    public void findsMostSpecificType() {
        Assert.assertEquals(Author.class, mostSpecificType(ALICE, Agent.class));
        Assert.assertEquals(Person.class, mostSpecificType(BOB, Agent.class));
        Assert.assertEquals(Author.class, mostSpecificType(ALICE, Thing.class));
    }

    @Test
    public void onlyConsidersSubtypesOfTheBaseType() {
        Assert.assertNull(mostSpecificType(NOVEL, Agent.class));
        Assert.assertNull(mostSpecificType(BOB, Author.class));
        Assert.assertNull(mostSpecificType(VF.createIRI("urn://missing"), Agent.class));
    }

    @Test
    public void fallsBackWhenTheMostSpecificTypeIsNotRegistered() {
        registry.unregister(Author.class);
        Assert.assertEquals(Person.class, mostSpecificType(ALICE, Agent.class));
    }

    @Test
    public void getsExistingAsMostSpecificType() {
        Agent alice = factory.getExistingMostSpecific(ALICE, model, Agent.class).orElseThrow();
        Assert.assertTrue(alice instanceof Author);
        Assert.assertEquals(ALICE, alice.getResource());
        Assert.assertTrue(factory.getExistingMostSpecific(NOVEL, model, Agent.class).isEmpty());
    }

    @Test
    public void findsResourcesOfTypeOnce() {
        List<Resource> agents = factory.findResourcesOfType(model, Agent.class);
        Assert.assertEquals("Resources with several matching types shouldn't repeat", 2, agents.size());
        Assert.assertEquals(Set.of(ALICE, BOB), Set.copyOf(agents));
    }

    @Test
    public void findsResourcesOnlyTypedAsTheSubtype() {
        IRI carol = VF.createIRI("urn://carol");
        model.add(carol, RDF.TYPE, AUTHOR);
        Assert.assertTrue(factory.findResourcesOfType(model, Agent.class).contains(carol));
        Assert.assertTrue(factory.getExistingMostSpecific(carol, model, Agent.class).orElseThrow() instanceof Author);
    }

    @Test
    public void getsAllExistingAsTheirOwnTypes() {
        Map<Resource, Agent> agents = factory.getAllExisting(model, Agent.class).stream()
                .collect(Collectors.toMap(Agent::getResource, Function.identity()));
        Assert.assertEquals(Set.of(ALICE, BOB), agents.keySet());
        Assert.assertTrue(agents.get(ALICE) instanceof Author);
        Assert.assertFalse(agents.get(BOB) instanceof Author);
    }

    private Class<?> mostSpecificType(Resource resource, Class<? extends Thing> baseType) {
        return factory.findMostSpecificType(resource, model, baseType).<Class<?>>map(TypeMetadata::getType)
                .orElse(null);
    }

    /** Stands in for the OSGi container, which fills in the private reference fields. */
    private <T> void inject(Class<T> type, T value) throws IllegalAccessException {
        for (Field field : OsgiThingFactory.class.getDeclaredFields()) {
            if (field.getType().equals(type)) {
                field.setAccessible(true);
                field.set(factory, value);
                return;
            }
        }
        throw new AssertionError("No reference to " + type);
    }
}
