/*
 *
 *   owl-orm: A Maven Plugin and API for working with POJOs representing ontological classes on top of RDF4j
 *   Copyright (c) 2024 RealmOne (https://realmone.com/)
 *
 *   Licensed under the MIT License
 */
package com.realmone.owl.orm.basic;

import com.realmone.owl.orm.OrmException;
import com.realmone.owl.orm.Thing;
import com.realmone.owl.orm.ThingFactory;
import com.realmone.owl.orm.annotations.Property;
import com.realmone.owl.orm.annotations.Type;
import com.realmone.owl.orm.types.impl.DefaultValueConverterRegistry;
import com.realmone.owl.orm.types.impl.StringValueConverter;
import org.eclipse.rdf4j.model.BNode;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.ModelFactory;
import org.eclipse.rdf4j.model.ValueFactory;
import org.eclipse.rdf4j.model.impl.DynamicModelFactory;
import org.eclipse.rdf4j.model.impl.ValidatingValueFactory;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Tests the behavior of proxied {@link Thing} instances, using interfaces shaped like the generated ones.
 */
public class TestProxyBehavior {

    private static final String NS = "urn://test#";
    private static final ValueFactory VF = new ValidatingValueFactory();
    private static final ModelFactory MODEL_FACTORY = new DynamicModelFactory();

    private static final IRI AGENT = VF.createIRI(NS, "Agent");
    private static final IRI PERSON = VF.createIRI(NS, "Person");
    private static final IRI EMPLOYEE = VF.createIRI(NS, "Employee");
    private static final IRI NAME = VF.createIRI(NS, "name");
    private static final IRI BOSS = VF.createIRI(NS, "boss");
    private static final IRI KNOWS = VF.createIRI(NS, "knows");

    /** Mirrors the generated per-ontology base interface, which carries no {@link Type} annotation. */
    public interface OntologyThing extends Thing {
    }

    @Type(NS + "Agent")
    public interface Agent extends OntologyThing {
        @Property(value = NS + "name", functional = true, type = String.class)
        Optional<String> getName();

        @Property(value = NS + "name", functional = true, type = String.class)
        void setName(String name);

        @Property(value = NS + "name", functional = true, type = String.class)
        boolean clearOutName();

        @Property(value = NS + "name", functional = true, type = String.class)
        boolean addToName(String name);

        @Property(value = NS + "name", functional = true, type = String.class)
        boolean removeFromName(String name);
    }

    @Type(NS + "Person")
    public interface Person extends Agent {
        @Property(value = NS + "boss", functional = true, type = Agent.class)
        Optional<Agent> getBoss();

        @Property(value = NS + "boss", functional = true, type = Agent.class)
        void setBoss(Agent boss);

        @Property(value = NS + "boss", functional = true, type = Agent.class)
        boolean clearOutBoss();

        @Property(value = NS + "knows", type = Agent.class)
        Set<Agent> getKnows();

        @Property(value = NS + "knows", type = Agent.class)
        void setKnows(Set<Agent> knows);

        @Property(value = NS + "knows", type = Agent.class)
        boolean addToKnows(Agent agent);

        default String greet(String greeting) {
            return greeting + " " + getName().orElse("stranger");
        }

        default void fail() {
            throw new UnsupportedOperationException("from default method");
        }

        String getUnannotated();
    }

    @Type(NS + "Employee")
    public interface Employee extends Person {
    }

    private ThingFactory factory;
    private Model model;
    private Person alice;
    private Person bob;

    @Before
    public void setUp() {
        // Deliberately no IRI or Resource converter: object properties shouldn't need one.
        DefaultValueConverterRegistry registry = new DefaultValueConverterRegistry();
        registry.register(new StringValueConverter());
        factory = BaseThingFactory.builder()
                .modelFactory(MODEL_FACTORY)
                .valueFactory(VF)
                .valueConverterRegistry(registry)
                .build();
        model = MODEL_FACTORY.createEmptyModel();
        alice = factory.create(Person.class, NS + "alice", model);
        bob = factory.create(Person.class, NS + "bob", model);
    }

    // Equality

    @Test
    public void equalityIsBasedOnResource() {
        Agent aliceAsAgent = factory.get(Agent.class, alice.getResource(), model).orElseThrow();
        Person aliceElsewhere = factory.create(Person.class, alice.getResource());
        BaseThing aliceUnproxied = BaseThing.builder().useResource(alice.getResource()).useModel(model)
                .useTypeIri(PERSON).useRegistry(new DefaultValueConverterRegistry()).build();

        for (Object same : new Object[]{alice, aliceAsAgent, aliceElsewhere, aliceUnproxied}) {
            Assert.assertEquals(alice, same);
            Assert.assertEquals(same, alice);
            Assert.assertEquals(alice.hashCode(), same.hashCode());
        }
        Assert.assertNotEquals(alice, bob);
        Assert.assertNotEquals(alice, null);
        Assert.assertNotEquals(alice, alice.getResource());
    }

    @Test
    public void getterResultsContainLinkedThing() {
        alice.addToKnows(bob);
        Assert.assertTrue(alice.getKnows().contains(bob));
    }

    // Dispatch to the delegate

    @Test
    public void voidThingMethodWorksThroughProxy() {
        alice.setProperties(Set.of(VF.createLiteral("a"), VF.createLiteral("b")), NAME);
        Assert.assertEquals(2, alice.getProperties(NAME).size());
    }

    @Test
    public void delegateExceptionsAreNotWrapped() {
        Assert.assertThrows(NullPointerException.class, () -> alice.getProperty(null));

        Person readOnly = factory.get(Person.class, alice.getResource(), model.unmodifiable()).orElseThrow();
        Assert.assertThrows(UnsupportedOperationException.class,
                () -> readOnly.addProperty(VF.createLiteral("a"), NAME));
    }

    // Methods without @Property

    @Test
    public void defaultMethodsRun() {
        Assert.assertEquals("Hello stranger", alice.greet("Hello"));
        alice.setName("Alice");
        Assert.assertEquals("Hello Alice", alice.greet("Hello"));
    }

    @Test
    public void defaultMethodExceptionsAreNotWrapped() {
        Assert.assertThrows(UnsupportedOperationException.class, alice::fail);
    }

    @Test
    public void unannotatedAbstractMethodGivesClearError() {
        OrmException e = Assert.assertThrows(OrmException.class, alice::getUnannotated);
        Assert.assertTrue(e.getMessage(), e.getMessage().contains("getUnannotated"));
    }

    // Clearing functional properties

    @Test
    public void clearOutWorksOnFunctionalProperties() {
        alice.setName("Alice");
        Assert.assertTrue(alice.clearOutName());
        Assert.assertTrue(alice.getName().isEmpty());
        Assert.assertFalse("Nothing left to clear", alice.clearOutName());

        alice.setBoss(bob);
        Assert.assertTrue(alice.clearOutBoss());
        Assert.assertTrue(alice.getBoss().isEmpty());
    }

    @Test
    public void addAndRemoveStillRejectedOnFunctionalProperties() {
        Assert.assertThrows(OrmException.class, () -> alice.addToName("Alice"));
        Assert.assertThrows(OrmException.class, () -> alice.removeFromName("Alice"));
    }

    @Test
    public void settingNullClearsFunctionalProperties() {
        bob.setName("Bob");
        alice.setBoss(bob);
        alice.setBoss(null);
        Assert.assertTrue(alice.getProperty(BOSS).isEmpty());
        Assert.assertEquals("Only the link should go", "Bob", bob.getName().orElseThrow());

        bob.setName(null);
        Assert.assertTrue(bob.getName().isEmpty());
    }

    // Object property targets

    @Test
    public void blankNodeTargetsAreReturned() {
        BNode node = VF.createBNode();
        model.add(node, RDF.TYPE, AGENT);
        model.add(node, NAME, VF.createLiteral("Anonymous"));
        alice.setProperty(node, BOSS);
        alice.setProperty(node, KNOWS);

        Assert.assertEquals("Anonymous", alice.getBoss().orElseThrow().getName().orElseThrow());
        Assert.assertEquals(node, alice.getKnows().iterator().next().getResource());
    }

    @Test
    public void literalTargetsAreRejected() {
        alice.setProperty(VF.createLiteral(NS + "bob"), BOSS);
        alice.setProperty(VF.createLiteral(NS + "bob"), KNOWS);

        OrmException e = Assert.assertThrows(OrmException.class, alice::getBoss);
        Assert.assertTrue(e.getMessage(), e.getMessage().contains(BOSS.stringValue()));
        Assert.assertThrows(OrmException.class, alice::getKnows);
    }

    @Test
    public void unresolvableTargetsAreWrapped() {
        IRI missing = VF.createIRI(NS, "missing");
        BNode missingNode = VF.createBNode();
        alice.addToKnows(bob);
        alice.addProperty(missing, KNOWS);
        alice.addProperty(missingNode, KNOWS);
        alice.setProperty(missing, BOSS);
        int size = model.size();

        Assert.assertEquals(Set.of(bob.getResource(), missing, missingNode),
                alice.getKnows().stream().map(Thing::getResource).collect(Collectors.toSet()));
        Agent boss = alice.getBoss().orElseThrow();
        Assert.assertEquals(missing, boss.getResource());
        Assert.assertTrue(boss.getName().isEmpty());
        Assert.assertEquals("Reading shouldn't add statements", size, model.size());
    }

    @Test
    public void getRequiresMatchingType() {
        IRI untyped = VF.createIRI(NS, "untyped");
        model.add(untyped, NAME, VF.createLiteral("Untyped"));

        Assert.assertTrue("Different type", factory.get(Employee.class, alice.getResource(), model).isEmpty());
        Assert.assertTrue("No type", factory.get(Agent.class, untyped, model).isEmpty());
        Assert.assertTrue("Not in model", factory.get(Agent.class, NS + "missing", model).isEmpty());
        Assert.assertTrue(factory.get(Person.class, alice.getResource(), model).isPresent());
    }

    @Test
    public void untypedTargetsAreStillReadable() {
        IRI untyped = VF.createIRI(NS, "untyped");
        model.add(untyped, NAME, VF.createLiteral("Untyped"));
        alice.setProperty(untyped, BOSS);

        Assert.assertEquals("Untyped", alice.getBoss().orElseThrow().getName().orElseThrow());
    }

    @Test
    public void wrappedThingsReportParents() {
        Employee wrapped = factory.wrap(Employee.class, VF.createIRI(NS, "missing"), model);
        Assert.assertEquals(Set.of(PERSON, AGENT), wrapped.getParents());
    }

    // Linking things from other models

    @Test
    public void everyWritePathCopiesTheEntireModel() {
        Model other = MODEL_FACTORY.createEmptyModel();
        Person carol = factory.create(Person.class, NS + "carol", other);
        Person dave = factory.create(Person.class, NS + "dave", other);
        carol.setBoss(dave);

        Person viaSet = factory.create(Person.class, NS + "viaSet");
        viaSet.setBoss(carol);
        Person viaSetAll = factory.create(Person.class, NS + "viaSetAll");
        viaSetAll.setKnows(Set.of(carol));
        Person viaAdd = factory.create(Person.class, NS + "viaAdd");
        viaAdd.addToKnows(carol);

        for (Person person : new Person[]{viaSet, viaSetAll, viaAdd}) {
            Assert.assertTrue(person + " should hold everything from the other model",
                    person.getModel().containsAll(other));
        }
        Person linked = factory.get(Person.class, carol.getResource(), viaSet.getModel()).orElseThrow();
        Assert.assertEquals(dave, linked.getBoss().orElseThrow());
    }

    @Test
    public void functionalSetterReplacesValueCarriedByOtherModel() {
        // The other model has its own opinion about who alice's boss is.
        Model other = MODEL_FACTORY.createEmptyModel();
        Person carol = factory.create(Person.class, NS + "carol", other);
        other.add(alice.getResource(), BOSS, bob.getResource());

        alice.setBoss(carol);
        Assert.assertEquals(Set.of(carol.getResource()), alice.getProperties(BOSS));
    }

    // Parents

    @Test
    public void createAndGetReportTheSameParents() {
        Set<IRI> expected = Set.of(PERSON, AGENT);
        Employee created = factory.create(Employee.class, NS + "erin", model);
        Assert.assertEquals(expected, created.getParents());
        Assert.assertEquals(expected,
                factory.get(Employee.class, NS + "erin", model).orElseThrow().getParents());
    }

    @Test
    public void getDoesNotAssertParentTypes() {
        IRI frank = VF.createIRI(NS, "frank");
        model.add(frank, RDF.TYPE, EMPLOYEE);
        int size = model.size();

        Employee found = factory.get(Employee.class, frank, model).orElseThrow();
        Assert.assertEquals(Set.of(PERSON, AGENT), found.getParents());
        Assert.assertEquals(size, model.size());
    }
}
