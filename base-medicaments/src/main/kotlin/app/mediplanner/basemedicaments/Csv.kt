package app.mediplanner.basemedicaments

import java.io.Reader

/**
 * Lit un CSV RFC 4180 : virgule, guillemets doublés dans un champ entre guillemets,
 * fins de ligne CRLF ou LF, sauts de ligne permis dans un champ entre guillemets.
 * Rend chaque enregistrement, en-tête compris, sous forme de liste de champs.
 */
internal fun lireCsv(lecteur: Reader): Sequence<List<String>> = sequence {
    val entree = lecteur.buffered()
    val champs = mutableListOf<String>()
    val champ = StringBuilder()
    var entreGuillemets = false
    var enregistrementCommence = false

    fun finirChamp() {
        champs += champ.toString()
        champ.setLength(0)
    }

    while (true) {
        val code = entree.read()
        if (code == -1) break
        val c = code.toChar()
        if (entreGuillemets) {
            if (c == '"') {
                entree.mark(1)
                if (entree.read() == '"'.code) champ.append('"')
                else {
                    entree.reset()
                    entreGuillemets = false
                }
            } else champ.append(c)
            continue
        }
        when (c) {
            '"' -> { entreGuillemets = true; enregistrementCommence = true }
            ',' -> { finirChamp(); enregistrementCommence = true }
            '\r' -> {}
            '\n' -> {
                finirChamp()
                yield(champs.toList())
                champs.clear()
                enregistrementCommence = false
            }
            else -> { champ.append(c); enregistrementCommence = true }
        }
    }
    check(!entreGuillemets) { "CSV : guillemet ouvert jamais refermé" }
    if (enregistrementCommence || champ.isNotEmpty()) {
        finirChamp()
        yield(champs.toList())
    }
}
