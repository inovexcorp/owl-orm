/*
 *
 *   owl-orm: A Maven Plugin and API for working with POJOs representing ontological classes on top of RDF4j
 *   Copyright (c) 2024 RealmOne (https://realmone.com/)
 *
 *   Licensed under the MIT License
 */
package com.realmone.owl.orm;

import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.ModelFactory;
import org.eclipse.rdf4j.model.Resource;
import org.eclipse.rdf4j.model.ValueFactory;

import java.util.Optional;

/**
 * This interface describes the front door to working with the OWL ORM API. To create instances of your types
 * of {@link Thing}s, simple use a {@link ThingFactory} implementation to get/create them.
 */
public interface ThingFactory {

    /**
     * Create a new instance of your type of {@link Thing} in a new model.
     *
     * @param type     The interface class that extends {@link Thing} that you want to work with
     * @param resource The {@link Resource} that uniquely identifies your instance of the {@link Thing}
     * @param <T>      The type of {@link Thing} you want to work with
     * @return The instance of your {@link Thing}
     * @throws OrmException If a {@link Thing} already exists with the {@link Resource} you tried to create
     */
    <T extends Thing> T create(Class<T> type, Resource resource) throws OrmException;

    /**
     * Create a new instance of your type of {@link Thing}.
     *
     * @param type     The interface class that extends {@link Thing} that you want to work with
     * @param resource The {@link Resource} that uniquely identifies your instance of the {@link Thing}
     * @param model    The {@link Model} to use to underpin your {@link Thing}
     * @param <T>      The type of {@link Thing} you want to work with
     * @return The instance of your {@link Thing}
     * @throws OrmException If a {@link Thing} already exists with the {@link Resource} you tried to create
     */
    <T extends Thing> T create(Class<T> type, Resource resource, Model model) throws OrmException;

    /**
     * Create a new instance of your type of {@link Thing}.
     *
     * @param type     The interface class that extends {@link Thing} that you want to work with
     * @param resource The String resource that uniquely identifies your instance of the {@link Thing}
     * @param model    The {@link Model} to use to underpin your {@link Thing}
     * @param <T>      The type of {@link Thing} you want to work with
     * @return The instance of your {@link Thing}
     * @throws OrmException If a {@link Thing} already exists with the {@link Resource} you tried to create
     */
    <T extends Thing> T create(Class<T> type, String resource, Model model) throws OrmException;

    /**
     * Create a new instance of your type of {@link Thing} in a new model.
     *
     * @param type     The interface class that extends {@link Thing} that you want to work with
     * @param resource The String resource that uniquely identifies your instance of the {@link Thing}
     * @param <T>      The type of {@link Thing} you want to work with
     * @return The type of {@link Thing} you want to work with
     * @throws OrmException If a {@link Thing} already exists with the {@link Resource} you tried to create
     */
    <T extends Thing> T create(Class<T> type, String resource) throws OrmException;


    /**
     * Get a {@link Thing} that should exist in the underling {@link Model} you're working with.
     *
     * @param type     The interface class that extends {@link Thing} that you want to work with
     * @param resource The {@link Resource} that uniquely identifies your instance of the {@link Thing}
     * @param model    The {@link Model} to use to underpin your {@link Thing}
     * @param <T>      The type of {@link Thing} you want to work with
     * @return The instance of your {@link Thing} or an empty {@link Optional} if your {@link Model} doesn't state that
     * the resource has the {@code rdf:type} of the requested type
     * @throws OrmException If there is an issue with getting your instance
     */
    <T extends Thing> Optional<T> get(Class<T> type, Resource resource, Model model) throws OrmException;

    /**
     * Get a {@link Thing} that should exist in the underling {@link Model} you're working with.
     *
     * @param type     The interface class that extends {@link Thing} that you want to work with
     * @param resource The {@link String} resource representation that uniquely identifies your instance of the {@link Thing}
     * @param model    The {@link Model} to use to underpin your {@link Thing}
     * @param <T>      The type of {@link Thing} you want to work with
     * @return The instance of your {@link Thing} or an empty {@link Optional} if your {@link Model} doesn't state that
     * the resource has the {@code rdf:type} of the requested type
     * @throws OrmException If there is an issue with getting your instance
     */
    <T extends Thing> Optional<T> get(Class<T> type, String resource, Model model) throws OrmException;

    /**
     * Wrap a resource in a proxy without modifying the underlying model. Unlike {@code create()},
     * this does NOT add any type triples to the model, and unlike {@code get()}, it does not
     * require the resource to have a matching {@code rdf:type} in the model. This is useful for creating
     * lightweight proxy references to Things that may or may not have full data in the model.
     *
     * @param type     The interface class that extends {@link Thing} that you want to work with
     * @param resource The {@link Resource} that uniquely identifies your instance of the {@link Thing}
     * @param model    The {@link Model} to use to underpin your {@link Thing}
     * @param <T>      The type of {@link Thing} you want to work with
     * @return The proxy instance of your {@link Thing}
     * @throws OrmException If there is an issue creating the proxy
     */
    <T extends Thing> T wrap(Class<T> type, Resource resource, Model model) throws OrmException;

    /**
     * @return The RDF4j {@link ValueFactory} backing this {@link ThingFactory}.
     */
    ValueFactory getValueFactory();

    /**
     * @return The RDF4j {@link ModelFactory} backing this {@link ThingFactory}.
     */
    ModelFactory getModelFactory();
}
