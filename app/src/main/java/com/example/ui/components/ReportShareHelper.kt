package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.R

/**
 * مساعد إرسال التقارير الإدارية للمدير عبر البريد الإلكتروني أو تطبيقات المحادثة أو ملف CSV.
 * يستخدم نوايا Android القياسية دون الحاجة لأي صلاحيات إضافية.
 */
object ReportShareHelper {

    fun sendReportByEmail(
        context: Context,
        recipientEmail: String,
        subject: String,
        body: String,
        csvAttachmentUri: Uri? = null
    ): Boolean {
        return try {
            val intent = if (csvAttachmentUri != null) {
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    if (recipientEmail.isNotBlank()) {
                        putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail.trim()))
                    }
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, body)
                    putExtra(Intent.EXTRA_STREAM, csvAttachmentUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:${Uri.encode(recipientEmail.trim())}")
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, body)
                }
            }
            val chooser = Intent.createChooser(intent, context.getString(R.string.report_send_email))
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareReportText(
        context: Context,
        subject: String,
        body: String
    ): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
            }
            val chooser = Intent.createChooser(intent, context.getString(R.string.report_share_manager))
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareCsvFile(
        context: Context,
        subject: String,
        summaryText: String,
        csvUri: Uri
    ): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, summaryText)
                putExtra(Intent.EXTRA_STREAM, csvUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, context.getString(R.string.report_send_csv_manager))
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareMarkdownFile(
        context: Context,
        subject: String,
        markdownUri: Uri
    ): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/markdown"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_STREAM, markdownUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, context.getString(R.string.report_send_markdown))
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun copyReportToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, context.getString(R.string.report_copied_success), Toast.LENGTH_SHORT).show()
    }
}
