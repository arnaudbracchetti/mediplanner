package app.mediplanner.ui.composants

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Durée de l'appui long qui note la prise (DESIGN.md, La pastille). */
const val DUREE_APPUI_MS = 1100

/** Relâché plus tôt, c'est un simple toucher ; plus tard, un appui abandonné, qui ne fait rien. */
private const val DUREE_TOUCHER_MS = 400L

/** L'appui en cours sur une pastille, un seul à la fois : [progres], de 0 à 1, remplit son anneau. */
class AppuiLong(progresInitial: Float, private val scope: CoroutineScope) {
    val progres = Animatable(progresInitial)
    private var appui: Job? = null
    private var court = false

    fun commencer(noter: () -> Unit) {
        if (appui?.isActive == true) return
        court = true
        appui = scope.launch {
            // L'anneau suit l'échelle d'animation du système (instantané si les animations sont coupées),
            // la durée de l'appui, elle, reste de 1,1 s : c'est elle qui évite les validations par erreur.
            launch { progres.animateTo(1f, tween(DUREE_APPUI_MS, easing = LinearEasing)) }
            delay(DUREE_TOUCHER_MS)
            court = false
            delay(DUREE_APPUI_MS - DUREE_TOUCHER_MS)
            noter()
        }
    }

    /** Vrai si l'appui n'a duré que le temps d'un toucher. */
    fun relacher(): Boolean {
        val enCours = appui?.takeIf { it.isActive } ?: return false
        enCours.cancel()
        vider()
        return court
    }

    /** Vide l'anneau : l'appui est abandonné, ou la pastille sert encore après avoir noté. */
    fun vider() {
        scope.launch { progres.snapTo(0f) }
    }
}

@Composable
fun rememberAppuiLong(progresInitial: Float = 0f): AppuiLong {
    val scope = rememberCoroutineScope()
    return remember { AppuiLong(progresInitial, scope) }
}

/**
 * Le geste des pastilles : maintenir au doigt, ou Entrée ou Espace au clavier, jusqu'à [onNoter]. [onToucher] : relâché tout de
 * suite. Inactif, il laisse le toucher à ce qui l'entoure.
 */
@Composable
fun Modifier.maintenir(
    appui: AppuiLong,
    actif: Boolean,
    interactions: MutableInteractionSource,
    onNoter: () -> Unit,
    onToucher: () -> Unit = {},
): Modifier {
    val noter by rememberUpdatedState(onNoter)
    val toucher by rememberUpdatedState(onToucher)
    return this
        .onKeyEvent { e ->
            if (e.key != Key.Enter && e.key != Key.Spacebar && e.key != Key.NumPadEnter) return@onKeyEvent false
            when (e.type) {
                // une touche maintenue se répète : après avoir noté, il faut la relâcher pour recommencer
                KeyEventType.KeyDown -> if (actif && e.nativeKeyEvent.repeatCount == 0) appui.commencer { noter() }
                KeyEventType.KeyUp -> if (appui.relacher()) toucher()
            }
            true
        }
        .focusable(interactionSource = interactions)
        .pointerInput(actif) {
            if (!actif) return@pointerInput
            detectTapGestures(onPress = {
                appui.commencer { noter() }
                // glisser hors de la pastille ou faire défiler l'écran abandonne l'appui, sans compter comme un toucher
                val releve = tryAwaitRelease()
                if (appui.relacher() && releve) toucher()
            })
        }
}
