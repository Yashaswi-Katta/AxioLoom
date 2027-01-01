package com.axioloom.app.domain.templates

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.axioloom.app.domain.clustering.InkWorkspaceState
import com.axioloom.app.domain.model.*
import java.util.UUID

data class TemplateBlockSpec(
    val latex: String,
    val bounds: Rect,
    val displayMode: BlockDisplayMode = BlockDisplayMode.TYPESET
)

data class EngineeringTemplate(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val blockSpecs: List<TemplateBlockSpec>
)

/**
 * 1-Tap Offline Engineering Starter Templates.
 * Allows users to immediately explore every capability of AxioLoom without authoring equations from scratch.
 */
object WorkspaceTemplates {

    val CALCULUS_MVT = EngineeringTemplate(
        id = "calc_mvt",
        title = "Calculus & Mean Value Theorem",
        category = "Calculus",
        description = "Definite integration, function assignment, and Lagrange Mean Value Theorem on [0, 2].",
        blockSpecs = listOf(
            TemplateBlockSpec(latex = "a = 2", bounds = Rect(80f, 80f, 240f, 140f)),
            TemplateBlockSpec(latex = "f(x) = x^3 - 3*x", bounds = Rect(80f, 180f, 380f, 250f)),
            TemplateBlockSpec(latex = "\\int_{0}^{a} f(x) d x =", bounds = Rect(80f, 290f, 420f, 370f)),
            TemplateBlockSpec(latex = "3*c^2 - 3 = 1", bounds = Rect(80f, 410f, 300f, 480f))
        )
    )

    val LINEAR_ALGEBRA = EngineeringTemplate(
        id = "linear_algebra",
        title = "Linear Algebra & Eigenvalues",
        category = "Linear Algebra",
        description = "2x2 Matrix definition, determinant, eigenvalues, and matrix inverse.",
        blockSpecs = listOf(
            TemplateBlockSpec(latex = "A = \\begin{bmatrix} 4 & 1 \\\\ 2 & 3 \\end{bmatrix}", bounds = Rect(80f, 80f, 400f, 200f)),
            TemplateBlockSpec(latex = "\\det(A) =", bounds = Rect(80f, 240f, 280f, 310f)),
            TemplateBlockSpec(latex = "\\operatorname{eigenvalues}(A) =", bounds = Rect(80f, 350f, 440f, 420f)),
            TemplateBlockSpec(latex = "A^{-1} =", bounds = Rect(80f, 460f, 300f, 530f))
        )
    )

    val DIFFERENTIAL_EQUATIONS = EngineeringTemplate(
        id = "ode_basics",
        title = "Differential Equations (ODE)",
        category = "ODE",
        description = "First-order and second-order linear ordinary differential equations.",
        blockSpecs = listOf(
            TemplateBlockSpec(latex = "y' = y", bounds = Rect(80f, 80f, 260f, 140f)),
            TemplateBlockSpec(latex = "y'' + y = 0", bounds = Rect(80f, 180f, 320f, 240f)),
            TemplateBlockSpec(latex = "y' + 2*y = 4", bounds = Rect(80f, 280f, 340f, 340f))
        )
    )

    val LAPLACE_TRANSFORMS = EngineeringTemplate(
        id = "laplace_basics",
        title = "Laplace & Inverse Laplace",
        category = "Transforms",
        description = "Common forward and inverse Laplace transforms.",
        blockSpecs = listOf(
            TemplateBlockSpec(latex = "\\mathcal{L}{t} =", bounds = Rect(80f, 80f, 300f, 140f)),
            TemplateBlockSpec(latex = "\\mathcal{L}{e^{-2*t}} =", bounds = Rect(80f, 180f, 340f, 240f)),
            TemplateBlockSpec(latex = "\\mathcal{L}^{-1}{\\frac{1}{s+1}} =", bounds = Rect(80f, 280f, 400f, 360f))
        )
    )

    val ALL_TEMPLATES = listOf(
        CALCULUS_MVT,
        LINEAR_ALGEBRA,
        DIFFERENTIAL_EQUATIONS,
        LAPLACE_TRANSFORMS
    )

    fun instantiateTemplate(template: EngineeringTemplate): InkWorkspaceState {
        val strokes = mutableListOf<TimedStroke>()
        val blocks = mutableListOf<EquationBlock>()

        template.blockSpecs.forEachIndexed { index, spec ->
            val strokeId = UUID.randomUUID()
            val blockId = UUID.randomUUID()

            // Construct synthetic stroke geometry
            val p1 = InkPoint(spec.bounds.left, spec.bounds.center.y, 0L)
            val p2 = InkPoint(spec.bounds.center.x, spec.bounds.top, 5L)
            val p3 = InkPoint(spec.bounds.right, spec.bounds.center.y, 10L)
            val p4 = InkPoint(spec.bounds.center.x, spec.bounds.bottom, 15L)
            val geom = StrokeGeometry(strokeId, listOf(p1, p2, p3, p4), spec.bounds)
            val stroke = TimedStroke.forTesting(geom, finishedAtMillis = (index * 100).toLong())

            strokes += stroke

            val block = EquationBlock(
                id = blockId,
                strokes = listOf(stroke),
                bounds = spec.bounds,
                medianStrokeHeight = 24f,
                resultAnchorPoint = Offset(spec.bounds.right + 20f, spec.bounds.center.y),
                revision = 0L,
                recognizedLatex = spec.latex,
                displayMode = spec.displayMode,
                status = BlockStatus.Dirty
            )
            blocks += block
        }

        return InkWorkspaceState(strokes = strokes, blocks = blocks, version = 1L)
    }
}
