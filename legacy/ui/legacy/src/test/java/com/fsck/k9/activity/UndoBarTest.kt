package com.fsck.k9.activity

import assertk.assertThat
import assertk.assertions.containsExactly
import kotlin.test.Test
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class UndoBarTest {
    @Test
    fun `should show the latest item that is still there`() = runTest {
        val items = flowOf(
            emptyList(),
            listOf("removal"),
            listOf("removal", "sending"),
            listOf("removal"),
            listOf("removal 2", "sending"),
            listOf("sending"),
            emptyList(),
        )

        val result = items.observeLatest().toList()

        assertThat(result).containsExactly(null, "removal", "sending", "removal", "removal 2", "sending", null)
    }

    @Test
    fun `should keep the item when an older one disappears`() = runTest {
        val items = flowOf(listOf("sending"), listOf("removal", "sending"), listOf("removal"))

        val result = items.observeLatest().toList()

        assertThat(result).containsExactly(null, "sending", "removal")
    }
}
