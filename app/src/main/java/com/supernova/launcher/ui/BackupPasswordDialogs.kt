package com.supernova.launcher.ui

import android.content.Context
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.R
import com.supernova.launcher.security.BackupCrypto

// Password prompt dialogs for encrypted backup export and import.
internal object BackupPasswordDialogs {

    private const val FIELD_PADDING_DP = 20
    private const val FIELD_GAP_DP = 12

    fun promptForExport(context: Context, onPassword: (CharArray) -> Unit) {
        val first = passwordField(context, R.string.backup_password_hint)
        val confirm = passwordField(context, R.string.backup_password_confirm_hint)
        val container = fieldContainer(context, listOf(first, confirm))
        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.backup_password_title)
            .setView(container)
            .setPositiveButton(R.string.export_backup, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val pass = first.text?.toString().orEmpty()
                val again = confirm.text?.toString().orEmpty()
                when {
                    pass.length < BackupCrypto.MIN_PASSWORD_LENGTH ->
                        Toast.makeText(
                            context,
                            context.resources.getQuantityString(
                                R.plurals.backup_password_too_short,
                                BackupCrypto.MIN_PASSWORD_LENGTH,
                                BackupCrypto.MIN_PASSWORD_LENGTH
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                    pass != again ->
                        Toast.makeText(context, R.string.backup_password_mismatch, Toast.LENGTH_SHORT).show()
                    else -> {
                        dialog.dismiss()
                        onPassword(pass.toCharArray())
                    }
                }
            }
        }
        dialog.show()
    }

    fun promptForImport(context: Context, name: String?, onPassword: (CharArray) -> Unit) {
        val field = passwordField(context, R.string.backup_password_hint)
        val container = fieldContainer(context, listOf(field))
        val builder = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.backup_decrypt_title)
            .setView(container)
            .setPositiveButton(R.string.backup_decrypt_action) { _, _ ->
                val pass = field.text?.toString().orEmpty()
                if (pass.isNotEmpty()) onPassword(pass.toCharArray())
            }
            .setNegativeButton(R.string.cancel, null)
        if (!name.isNullOrBlank()) builder.setMessage(name)
        builder.show()
    }

    private fun passwordField(context: Context, hintRes: Int): EditText = EditText(context).apply {
        setHint(hintRes)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        maxLines = 1
    }

    private fun fieldContainer(context: Context, fields: List<EditText>): LinearLayout {
        val density = context.resources.displayMetrics.density
        val pad = (FIELD_PADDING_DP * density).toInt()
        val gap = (FIELD_GAP_DP * density).toInt()
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, gap, pad, 0)
            fields.forEachIndexed { index, field ->
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (index > 0) topMargin = gap
                }
                addView(field, lp)
            }
        }
    }
}
