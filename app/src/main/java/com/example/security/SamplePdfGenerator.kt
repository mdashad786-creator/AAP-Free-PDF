package com.example.security

import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream

data class SeedNoteSpec(
    val title: String,
    val subject: String,
    val className: String,
    val description: String,
    val pages: List<List<String>>
)

object SamplePdfGenerator {
    fun buildDefaultNotes(): List<Pair<SeedNoteSpec, ByteArray>> {
        val specs = listOf(
            SeedNoteSpec(
                title = "Electrostatics & Gauss's Law",
                subject = "Physics",
                className = "Class 12",
                description = "Complete revision notes on electric flux, Coulomb's law, Gauss theorem applications, and solved numericals (English + हिन्दी सारांश).",
                pages = listOf(
                    listOf(
                        "Chapter 1: Electrostatics & Gauss's Law",
                        "1. Coulomb's Law in Vector Form:",
                        "   F = (1 / 4*pi*e0) * (q1 * q2 / r^2) * r_hat",
                        "   Permittivity of free space e0 = 8.854 x 10^-12 C^2 N^-1 m^-2.",
                        "2. Electric Field Intensity (E):",
                        "   Force experienced per unit positive test charge: E = F / q0.",
                        "   SI Unit: N/C or V/m. Vector directed radially outward for +q.",
                        "3. हिन्दी मुख्य बिंदु (Hindi Key Summary):",
                        "   • विद्युत क्षेत्र की तीव्रता एक सदिश राशि है।",
                        "   • आवेश संरक्षण का नियम: कुल आवेश सदैव संरक्षित रहता है।"
                    ),
                    listOf(
                        "Page 2: Electric Flux & Gauss's Theorem",
                        "1. Electric Flux (Phi):",
                        "   Phi = Integral(E . dA) = E * A * cos(theta)",
                        "   Scalar quantity; SI Unit: N m^2 / C.",
                        "2. Gauss's Law Statement:",
                        "   Total electric flux through any closed Gaussian surface equals",
                        "   1 / e0 times the net charge enclosed inside the surface:",
                        "   Phi_closed = Q_enclosed / e0",
                        "3. Applications:",
                        "   • Infinite Line Charge: E = lambda / (2 * pi * e0 * r)",
                        "   • Infinite Plane Sheet: E = sigma / (2 * e0)"
                    ),
                    listOf(
                        "Page 3: Solved Board Exam Practice",
                        "Problem: A point charge +10 uC is at distance 5 cm directly",
                        "above the center of a square of side 10 cm. Find electric flux.",
                        "Solution:",
                        "   Imagine a cube of side 10 cm enclosing the charge at center.",
                        "   By symmetry, flux through 1 of 6 faces:",
                        "   Phi_face = Q / (6 * e0) = (10 x 10^-6) / (6 x 8.854 x 10^-12)",
                        "   Phi_face = 1.88 x 10^5 N m^2 / C.",
                        "Exam Tip: Always draw the symmetric Gaussian surface first!"
                    )
                )
            ),
            SeedNoteSpec(
                title = "Limits, Continuity & Derivatives",
                subject = "Mathematics",
                className = "Class 11",
                description = "Core calculus foundation covering standard trigonometric limits, L'Hopital intuition, differentiability rules, and practice problems.",
                pages = listOf(
                    listOf(
                        "Unit 3: Limits & Continuity",
                        "1. Existence of Limit at x = a:",
                        "   lim(x -> a-) f(x) = lim(x -> a+) f(x) = L (finite)",
                        "2. Essential Standard Limits:",
                        "   • lim(x -> 0) [sin(x) / x] = 1",
                        "   • lim(x -> 0) [tan(x) / x] = 1",
                        "   • lim(x -> 0) [(e^x - 1) / x] = 1",
                        "   • lim(x -> a) [(x^n - a^n) / (x - a)] = n * a^(n - 1)",
                        "3. हिन्दी नोट्स (Calculus Summary):",
                        "   • किसी फलन के संतत होने के लिए LHL = RHL = f(a) होना आवश्यक है।"
                    ),
                    listOf(
                        "Page 2: First Principles & Differentiation Rules",
                        "1. Derivative from First Principle:",
                        "   f'(x) = lim(h -> 0) [f(x + h) - f(x)] / h",
                        "2. Algebra of Derivatives:",
                        "   • Product Rule: (u * v)' = u'v + uv'",
                        "   • Quotient Rule: (u / v)' = (u'v - uv') / v^2",
                        "   • Chain Rule: d/dx [f(g(x))] = f'(g(x)) * g'(x)",
                        "3. Standard Results:",
                        "   d/dx(sin x) = cos x,  d/dx(cos x) = -sin x",
                        "   d/dx(ln x) = 1/x,     d/dx(e^x) = e^x"
                    )
                )
            ),
            SeedNoteSpec(
                title = "Data Structures: Stacks, Queues & Trees",
                subject = "Computer Science",
                className = "Class 12",
                description = "Structured algorithms guide explaining LIFO/FIFO operations, infix-to-postfix conversion, binary tree traversals, and Big-O complexity.",
                pages = listOf(
                    listOf(
                        "Chapter 4: Stacks & Queues",
                        "1. Stack (LIFO - Last In, First Out):",
                        "   Core Operations: push(x), pop(), peek(), isEmpty().",
                        "   All primary operations run in O(1) time complexity.",
                        "   Applications: Function call stack, balanced parentheses,",
                        "   Undo/Redo buffers, Infix to Postfix expression evaluation.",
                        "2. Queue (FIFO - First In, First Out):",
                        "   Core Operations: enqueue(x), dequeue(), front().",
                        "   Circular Queue prevents memory wastage in fixed arrays.",
                        "3. हिन्दी सारांश: स्टैक LIFO तथा क्यू FIFO सिद्धांत पर कार्य करता है।"
                    ),
                    listOf(
                        "Page 2: Binary Trees & Complexity",
                        "1. Tree Traversals (Depth-First):",
                        "   • Preorder:  Root -> Left -> Right",
                        "   • Inorder:   Left -> Root -> Right (Sorted order for BST!)",
                        "   • Postorder: Left -> Right -> Root",
                        "2. Binary Search Tree (BST) Time Complexity:",
                        "   • Average Search / Insert: O(log n)",
                        "   • Worst-Case Skewed Tree: O(n)",
                        "3. Breadth-First Search (Level Order):",
                        "   Uses a Queue to visit nodes level by level from root."
                    )
                )
            )
        )

        return specs.map { spec -> spec to renderPdfBytes(spec) }
    }

    private fun renderPdfBytes(spec: SeedNoteSpec): ByteArray {
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842

        val headerBgPaint = Paint().apply { color = Color.rgb(30, 58, 138) }
        val accentPaint = Paint().apply { color = Color.rgb(217, 119, 6) }
        val cardBgPaint = Paint().apply { color = Color.rgb(241, 245, 249) }
        val borderPaint = Paint().apply {
            color = Color.rgb(203, 213, 225)
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.rgb(219, 234, 254)
            textSize = 12f
            isAntiAlias = true
        }
        val headingPaint = Paint().apply {
            color = Color.rgb(30, 58, 138)
            textSize = 16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.rgb(30, 41, 59)
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            isAntiAlias = true
        }
        val footerPaint = Paint().apply {
            color = Color.rgb(100, 116, 139)
            textSize = 10f
            isAntiAlias = true
        }

        spec.pages.forEachIndexed { idx, lines ->
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            canvas.drawColor(Color.WHITE)

            // Header bar
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 96f, headerBgPaint)
            canvas.drawRect(0f, 92f, pageWidth.toFloat(), 96f, accentPaint)
            canvas.drawText(spec.title, 36f, 44f, titlePaint)
            canvas.drawText(
                "${spec.subject}  •  ${spec.className}  •  Secure Notes Library",
                36f,
                70f,
                subtitlePaint
            )

            // Main content panel
            val boxRect = RectF(32f, 124f, pageWidth - 32f, pageHeight - 72f)
            canvas.drawRoundRect(boxRect, 12f, 12f, cardBgPaint)
            canvas.drawRoundRect(boxRect, 12f, 12f, borderPaint)

            var y = 166f
            lines.forEachIndexed { lineIdx, line ->
                val paint = if (lineIdx == 0) headingPaint else bodyPaint
                canvas.drawText(line, 52f, y, paint)
                y += if (lineIdx == 0) 34f else 28f
            }

            // Footer
            canvas.drawText(
                "Protected Study Material — View Only Inside App  |  Page ${idx + 1} of ${spec.pages.size}",
                36f,
                pageHeight - 32f,
                footerPaint
            )

            document.finishPage(page)
        }

        val out = ByteArrayOutputStream()
        document.writeTo(out)
        document.close()
        return out.toByteArray()
    }
}
