package com.example.aiadventchatbot.ui.utils

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.Image
import org.commonmark.node.Link
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text
import org.commonmark.parser.Parser

@Composable
fun MarkdownText(
    markdown: String,
    defaultColor: Color = MaterialTheme.colorScheme.onSurface
): AnnotatedString {
    val parser = Parser.builder().build()
    val document = parser.parse(markdown)
    return buildAnnotatedString {
        var currentNode: Node? = document.firstChild
        while (currentNode != null) {
            appendMarkdownNode(currentNode, this, defaultColor)
            currentNode = currentNode.next
            // Добавляем перенос только между элементами, а не после последнего
            if (currentNode != null) {
                append("\n")
            }
        }
    }
}

@Composable
private fun appendMarkdownNode(node: Node, builder: AnnotatedString.Builder, defaultColor: Color) {
    when (node) {
        is Text -> {
            builder.append(node.literal ?: "")
        }

        is Heading -> {
            val style = when (node.level) {
                1 -> SpanStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = defaultColor)
                2 -> SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = defaultColor)
                3 -> SpanStyle(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = defaultColor
                )

                else -> SpanStyle(fontWeight = FontWeight.SemiBold, color = defaultColor)
            }
            builder.pushStyle(style)
            processChildren(node, builder, defaultColor)
            builder.pop()
            // Убрали лишние переносы
        }

        is Paragraph -> {
            processChildren(node, builder, defaultColor)
            // Убрали лишние переносы
        }

        is StrongEmphasis -> {
            builder.pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = defaultColor))
            processChildren(node, builder, defaultColor)
            builder.pop()
        }

        is Emphasis -> {
            builder.pushStyle(SpanStyle(fontStyle = FontStyle.Italic, color = defaultColor))
            processChildren(node, builder, defaultColor)
            builder.pop()
        }

        is Link -> {
            val linkColor = MaterialTheme.colorScheme.primary
            builder.pushStyle(
                SpanStyle(
                    color = linkColor,
                    textDecoration = TextDecoration.Underline
                )
            )
            processChildren(node, builder, linkColor)
            builder.pop()
        }

        is BulletList -> {
            processChildren(node, builder, defaultColor)
            // Убрали лишний перенос
        }

        is OrderedList -> {
            var counter = node.startNumber ?: 1
            var itemNode = node.firstChild
            while (itemNode != null) {
                if (itemNode is ListItem) {
                    builder.pushStyle(SpanStyle(color = defaultColor))
                    builder.append("$counter. ")
                    builder.pop()
                    processChildren(itemNode, builder, defaultColor)
                    // Перенос только между элементами списка
                    if (itemNode.next != null) {
                        builder.append("\n")
                    }
                    counter++
                }
                itemNode = itemNode.next
            }
        }

        is ListItem -> {
            if (node.parent is BulletList) {
                builder.pushStyle(SpanStyle(color = defaultColor))
                builder.append("• ")
                builder.pop()
            }
            processChildren(node, builder, defaultColor)
        }

        is BlockQuote -> {
            builder.pushStyle(SpanStyle(fontStyle = FontStyle.Italic, color = Color.Gray))
            builder.append("> ")
            processChildren(node, builder, defaultColor)
            builder.pop()
            // Убрали лишние переносы
        }

        is Code -> {
            builder.pushStyle(
                SpanStyle(
                    background = Color.LightGray.copy(alpha = 0.3f),
                    fontFamily = FontFamily.Monospace,
                    color = defaultColor
                )
            )
            builder.append(node.literal ?: "")
            builder.pop()
        }

        is Image -> {
            builder.pushStyle(SpanStyle(fontStyle = FontStyle.Italic, color = Color.Blue))
            builder.append("[Изображение: ${node.title ?: "image"}]")
            builder.pop()
        }

        is SoftLineBreak -> {
            builder.append(" ")
        }

        is HardLineBreak -> {
            builder.append("\n")
        }

        else -> {
            processChildren(node, builder, defaultColor)
        }
    }
}

@Composable
private fun processChildren(node: Node, builder: AnnotatedString.Builder, defaultColor: Color) {
    var child: Node? = node.firstChild
    while (child != null) {
        appendMarkdownNode(child, builder, defaultColor)
        child = child.next
    }
}