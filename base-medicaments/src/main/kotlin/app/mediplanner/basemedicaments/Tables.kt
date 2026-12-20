package app.mediplanner.basemedicaments

/**
 * Les seules tables et champs du jeu ANSM que la construction lit, avec leur type et leurs énumérations
 * tels que les déclare le `schema.json` de chaque table. Tout écart fait échouer la construction (ADR 0016) ;
 * les autres tables et champs sont ignorés.
 */
internal object Tables {
    const val NATURE_SUBSTANCE_ACTIVE = "Substance active"
    const val NATURE_FRACTION_ACTIVE = "Fraction active"

    val SPECIALITE = TableLue(
        "specialite",
        listOf(ChampLu("cis", "string"), ChampLu("denomination", "string")),
    )

    val PRESENTATION = TableLue(
        "presentation",
        listOf(
            ChampLu("cis", "string"),
            ChampLu("cip", "string"),
            ChampLu("denomination", "string"),
            ChampLu(
                "statut_commercialisation", "string",
                setOf("INCONNUE", "COMMERCIALISEE", "ARRETEE", "SUSPENDUE", "NON_COMMUNIQUEE", "RETIREE"),
            ),
            ChampLu("date_arret_commercialisation", "date"),
            ChampLu("statut", "string", setOf("ACTIVE", "ABROGEE")),
        ),
    )

    val RECIPIENT = TableLue(
        "recipient",
        listOf(
            ChampLu("cip", "string"),
            ChampLu("nombre", "integer"),
            ChampLu("quantite_contenance", "number"),
            ChampLu("unite_contenance", "string"),
        ),
    )

    val COMPOSANT = TableLue(
        "composant",
        listOf(
            ChampLu("cis", "string"),
            ChampLu("numero_element", "integer"),
            ChampLu("code_substance", "string"),
            ChampLu("substance", "string"),
            ChampLu("nature", "string", setOf(NATURE_SUBSTANCE_ACTIVE, NATURE_FRACTION_ACTIVE)),
            ChampLu("dosage", "string"),
            // Relie une fraction active à la substance active dont elle est tirée, dans le même élément.
            ChampLu("ordre", "integer"),
        ),
    )

    /** Un élément d'une spécialité (le comprimé, la poudre) et ce à quoi se rapportent les dosages sans « pour ». */
    val ELEMENT = TableLue(
        "element",
        listOf(ChampLu("cis", "string"), ChampLu("numero_element", "integer"), ChampLu("reference_dosage", "string")),
    )

    val GROUPE_GENERIQUE = TableLue(
        "groupe_generique",
        listOf(ChampLu("code_groupe", "integer"), ChampLu("libelle", "string")),
    )

    val SPECIALITE_GROUPE_GENERIQUE = TableLue(
        "specialite_groupe_generique",
        listOf(
            ChampLu("code_groupe", "integer"),
            ChampLu("cis", "string"),
            ChampLu(
                "role", "string",
                setOf(
                    "REFERENCE", "GENERIQUE", "GENERIQUE_AVEC_COMPLEMENTARITE_POSOLOGIQUE",
                    "COMPLEMENTARITE_POSOLOGIQUE", "SUBSTITUTION",
                ),
            ),
        ),
    )

    /** Les noms d'une substance : son nom de référence et ses synonymes (« aspirine » pour l'acide acétylsalicylique). */
    val SUBSTANCE_NOM = TableLue(
        "substance_nom",
        listOf(
            ChampLu("code_substance", "string"),
            ChampLu("nom", "string"),
            ChampLu("type", "string", setOf(TYPE_NOM_CANONIQUE, TYPE_NOM_SYNONYME)),
        ),
    )

    const val TYPE_NOM_CANONIQUE = "CANONIQUE"
    const val TYPE_NOM_SYNONYME = "SYNONYME"
}
