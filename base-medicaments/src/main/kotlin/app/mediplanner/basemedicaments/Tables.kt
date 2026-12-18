package app.mediplanner.basemedicaments

/**
 * Les seules tables et champs du jeu ANSM que la construction lit, avec leur type et leurs énumérations
 * tels que les déclare le `schema.json` de chaque table. Tout écart fait échouer la construction (ADR 0016) ;
 * les autres tables et champs sont ignorés.
 */
internal object Tables {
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
        listOf(ChampLu("cis", "string"), ChampLu("substance", "string")),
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
}
