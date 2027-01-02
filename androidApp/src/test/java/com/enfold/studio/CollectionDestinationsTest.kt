package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Test

class CollectionDestinationsTest {
    private val first = ManualCollection("one", "First collection")
    private val second = ManualCollection("two", "Second collection")
    private val groups = listOf(first, second)

    @Test fun singleCaptureCannotBeReaddedToItsCollection() {
        val targets = collectionDestinations(groups, listOf(CollectionItem(first.id, "capture")), setOf("capture"))
        assertEquals(listOf(first, second), targets.map(CollectionDestination::collection))
        assertEquals(listOf(emptySet<String>(), setOf("capture")), targets.map(CollectionDestination::missing))
    }

    @Test fun mixedMembershipAddsOnlyMissingCapturesWithoutMatchingOnNames() {
        val items = listOf(CollectionItem(first.id, "a"), CollectionItem(second.id, "a"),
            CollectionItem(second.id, "b"), CollectionItem(first.id, "outside-selection"))
        val targets = collectionDestinations(groups, items, setOf("a", "b"))
        assertEquals(listOf(setOf("b"), emptySet<String>()), targets.map(CollectionDestination::missing))
    }

    @Test fun uncheckedAndAlreadyAddedDestinationsAreNotSubmitted() {
        val third = ManualCollection("three", "Third collection")
        val choices = collectionDestinations(groups + third,
            listOf(CollectionItem(first.id, "a"), CollectionItem(third.id, "a"), CollectionItem(third.id, "b")),
            setOf("a", "b"))
        assertEquals(mapOf(first.id to setOf("b"), second.id to setOf("a", "b")),
            stagedCollectionMemberships(choices, setOf(first.id, second.id, third.id)))
        assertEquals(mapOf(second.id to setOf("a", "b")),
            stagedCollectionMemberships(choices, setOf(second.id, third.id)))
        assertEquals(emptyMap<String, Set<String>>(), stagedCollectionMemberships(choices, emptySet()))
    }
}
