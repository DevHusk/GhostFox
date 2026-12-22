package com.example

import android.app.Activity
import android.app.AlertDialog
import android.view.ContextThemeWrapper
import android.widget.EditText
import android.widget.LinearLayout
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession

/**
 * Provides native Android dialogs for JavaScript alert(), confirm(), prompt(),
 * HTML <select> menus, and website content permission requests.
 */
class GeckoPromptHandler(private val activity: Activity) :
    GeckoSession.PromptDelegate,
    GeckoSession.PermissionDelegate {

    private fun dialogBuilder(): AlertDialog.Builder =
        AlertDialog.Builder(ContextThemeWrapper(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert))

    override fun onAlertPrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.AlertPrompt
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed) {
                result.complete(prompt.dismiss())
                return@runOnUiThread
            }
            dialogBuilder()
                .setTitle(prompt.title?.takeIf { it.isNotBlank() } ?: "Page alert")
                .setMessage(prompt.message.orEmpty())
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    result.complete(prompt.dismiss())
                }
                .setOnCancelListener {
                    result.complete(prompt.dismiss())
                }
                .show()
        }
        return result
    }

    override fun onButtonPrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.ButtonPrompt
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed) {
                result.complete(prompt.dismiss())
                return@runOnUiThread
            }
            dialogBuilder()
                .setTitle(prompt.title?.takeIf { it.isNotBlank() } ?: "Confirm")
                .setMessage(prompt.message.orEmpty())
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    result.complete(prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE))
                }
                .setNegativeButton(android.R.string.cancel) { _, _ ->
                    result.complete(prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE))
                }
                .setOnCancelListener {
                    result.complete(prompt.dismiss())
                }
                .show()
        }
        return result
    }

    override fun onTextPrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.TextPrompt
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed) {
                result.complete(prompt.dismiss())
                return@runOnUiThread
            }
            val input = EditText(activity).apply {
                setText(prompt.defaultValue.orEmpty())
                setSelection(text.length)
            }
            val container = LinearLayout(activity).apply {
                val pad = (20 * activity.resources.displayMetrics.density).toInt()
                setPadding(pad, pad / 2, pad, 0)
                addView(
                    input,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                )
            }
            dialogBuilder()
                .setTitle(prompt.title?.takeIf { it.isNotBlank() } ?: "Input")
                .setMessage(prompt.message.orEmpty())
                .setView(container)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    result.complete(prompt.confirm(input.text?.toString().orEmpty()))
                }
                .setNegativeButton(android.R.string.cancel) { _, _ ->
                    result.complete(prompt.dismiss())
                }
                .setOnCancelListener {
                    result.complete(prompt.dismiss())
                }
                .show()
        }
        return result
    }

    override fun onChoicePrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.ChoicePrompt
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
        val choices = prompt.choices
        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed || choices.isEmpty()) {
                result.complete(prompt.dismiss())
                return@runOnUiThread
            }
            val labels = choices.map { it.label }.toTypedArray()
            val isMultiple = prompt.type == GeckoSession.PromptDelegate.ChoicePrompt.Type.MULTIPLE
            val builder = dialogBuilder()
                .setTitle(prompt.title?.takeIf { it.isNotBlank() } ?: "Select")
                .setOnCancelListener { result.complete(prompt.dismiss()) }

            if (isMultiple) {
                val checked = choices.map { it.selected }.toBooleanArray()
                builder
                    .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                        checked[which] = isChecked
                    }
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        val selected = choices.filterIndexed { index, _ -> checked[index] }.toTypedArray()
                        result.complete(prompt.confirm(selected))
                    }
                    .setNegativeButton(android.R.string.cancel) { _, _ ->
                        result.complete(prompt.dismiss())
                    }
            } else {
                val selectedIdx = choices.indexOfFirst { it.selected }
                builder
                    .setSingleChoiceItems(labels, selectedIdx) { dialog, which ->
                        result.complete(prompt.confirm(choices[which]))
                        dialog.dismiss()
                    }
                    .setNegativeButton(android.R.string.cancel) { _, _ ->
                        result.complete(prompt.dismiss())
                    }
            }
            builder.show()
        }
        return result
    }

    override fun onContentPermissionRequest(
        session: GeckoSession,
        perm: GeckoSession.PermissionDelegate.ContentPermission
    ): GeckoResult<Int> {
        // Auto-allow harmless encrypted/autoplay checks only? Better for privacy browser: ask user!
        val result = GeckoResult<Int>()
        val label = when (perm.permission) {
            GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> "location"
            GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> "notifications"
            GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
            GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> "media autoplay"
            GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> "persistent storage"
            GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS -> "protected media (DRM)"
            else -> "site permission"
        }
        val host = UrlUtils.hostLabel(perm.uri)

        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed) {
                result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                return@runOnUiThread
            }
            dialogBuilder()
                .setTitle("Allow $label?")
                .setMessage("$host wants to access $label for this ephemeral session.")
                .setPositiveButton("Allow") { _, _ ->
                    result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                }
                .setNegativeButton("Deny") { _, _ ->
                    result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                }
                .setOnCancelListener {
                    result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                }
                .show()
        }
        return result
    }
}
