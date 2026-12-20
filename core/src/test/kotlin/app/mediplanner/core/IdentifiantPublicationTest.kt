package app.mediplanner.core

import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** L'identifiant d'une publication de la base médicaments, qui est aussi le tag de sa release. */
class IdentifiantPublicationTest {
    @Test
    fun `l'identifiant porte le schéma, puis la date et l'heure UTC de la construction`() {
        assertEquals("base-v2-20260305-0907", SchemaBaseMedicaments.identifiantPublication(LocalDateTime(2026, 3, 5, 9, 7)))
    }

    @Test
    fun `la date de publication se lit dans l'identifiant et se compare comme du texte`() {
        assertEquals("20261217-1945", SchemaBaseMedicaments.dateDePublication("base-v1-20261217-1945"))
        assertTrue(SchemaBaseMedicaments.dateDePublication("base-v1-20261217-1945") < SchemaBaseMedicaments.dateDePublication("base-v2-20261221-0300"))
    }

    @Test
    fun `un identifiant mal formé n'a pas de date de publication`() {
        assertEquals("", SchemaBaseMedicaments.dateDePublication("base-v1-2026-12-17"))
    }
}
