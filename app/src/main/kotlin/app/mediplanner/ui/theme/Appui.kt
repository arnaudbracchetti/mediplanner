package app.mediplanner.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch

/**
 * L'effet d'appui de toute l'appli, à la place de la tache grise rectangulaire d'Android (DESIGN.md : pas de gris, jamais
 * droit) : tant qu'on appuie, ce qu'on touche pâlit, comme l'encre d'un tampon qu'on lève. Les éléments dessinés à l'encre
 * qui ont une ombre glissent plutôt sur elle (paramètre `enfoncement` de [encre]) et désactivent cet effet.
 */
object AppuiEncre : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Noeud(interactionSource)

    override fun equals(other: Any?) = other === this

    override fun hashCode() = javaClass.hashCode()

    private class Noeud(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
        private var appuye = false

        override fun onAttach() {
            coroutineScope.launch {
                val appuis = mutableListOf<PressInteraction.Press>()
                source.interactions.collect { i ->
                    when (i) {
                        is PressInteraction.Press -> appuis += i
                        is PressInteraction.Release -> appuis -= i.press
                        is PressInteraction.Cancel -> appuis -= i.press
                    }
                    if (appuis.isNotEmpty() != appuye) {
                        appuye = appuis.isNotEmpty()
                        invalidateDraw()
                    }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            if (!appuye) return drawContent()
            drawIntoCanvas { canvas ->
                canvas.saveLayer(Rect(0f, 0f, size.width, size.height), Paint().apply { alpha = .45f })
                drawContent()
                canvas.restore()
            }
        }
    }
}
