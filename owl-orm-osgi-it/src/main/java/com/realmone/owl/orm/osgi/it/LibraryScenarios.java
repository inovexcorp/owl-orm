/*
 *
 *   owl-orm: A Maven Plugin and API for working with POJOs representing ontological classes on top of RDF4j
 *   Copyright (c) 2024 RealmOne (https://realmone.com/)
 *
 *   Licensed under the MIT License
 */
package com.realmone.owl.orm.osgi.it;

import com.realmone.owl.orm.ThingFactory;
import com.realmone.owl.orm.osgi.OsgiThingFactory;
import com.realmone.owl.orm.osgi.it.library.Agent;
import com.realmone.owl.orm.osgi.it.library.Author;
import com.realmone.owl.orm.osgi.it.library.Book;
import org.eclipse.rdf4j.model.Model;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import java.util.function.Function;

/**
 * Code that uses OWL ORM from inside the consumer bundle. The tests run outside the framework, where they can't share
 * our types, so they pick a scenario by name and get back a string.
 */
@Component(service = Function.class)
public class LibraryScenarios implements Function<String, String> {

    private static final String AUTHOR = "urn://author";
    private static final String BOOK = "urn://book";

    @Reference
    private ThingFactory factory;

    @Reference
    private OsgiThingFactory osgiFactory;

    @Override
    public String apply(String scenario) {
        return switch (scenario) {
            case "createAndRead" -> createAndRead();
            case "link" -> link();
            case "mostSpecific" -> mostSpecific();
            default -> throw new IllegalArgumentException("Unknown scenario: " + scenario);
        };
    }

    private String createAndRead() {
        Model model = factory.getModelFactory().createEmptyModel();
        factory.create(Author.class, AUTHOR, model).setName("Ada");
        factory.create(Book.class, BOOK, model).setPages(42);
        return factory.get(Agent.class, AUTHOR, model).orElseThrow().getName().orElseThrow() + " "
                + factory.get(Book.class, BOOK, model).orElseThrow().getPages().orElseThrow();
    }

    private String link() {
        Author author = factory.create(Author.class, AUTHOR);
        author.setName("Ada");
        Book book = factory.create(Book.class, BOOK);
        book.addToWrittenBy(author);
        Agent linked = book.getWrittenBy().iterator().next();
        return linked.getName().orElseThrow() + " " + linked.equals(author);
    }

    private String mostSpecific() {
        Model model = factory.getModelFactory().createEmptyModel();
        Author author = factory.create(Author.class, AUTHOR, model);
        Agent found = osgiFactory.getExistingMostSpecific(author.getResource(), model, Agent.class).orElseThrow();
        return found.getTypeIri() + " " + (found instanceof Author);
    }
}
