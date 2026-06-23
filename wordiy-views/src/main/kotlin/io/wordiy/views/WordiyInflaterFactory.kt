package io.wordiy.views

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView

/**
 * A [LayoutInflater.Factory2] that auto-translates XML text attributes during inflation.
 *
 * It delegates view creation to the existing factory (AppCompat's, if present) — and falls back to
 * manual class loading for bare/non-AppCompat hosts and custom views — then rewrites
 * `text`/`hint`/`contentDescription` whose value is a `@string` reference, tagging the view with the
 * resId so [retranslate] can re-apply after a locale/OTA change. Strings that take runtime args
 * (sprintf placeholders) are skipped (they're handled by `getString(id, args)`).
 *
 * Re-application reads through [WordiyResources] (`view.resources`), so OTA-vs-bundled and the active
 * locale are resolved live.
 */
internal class WordiyInflaterFactory(
    private val delegate: LayoutInflater.Factory?,
    private val delegate2: LayoutInflater.Factory2?,
) : LayoutInflater.Factory2 {

    override fun onCreateView(parent: View?, name: String, context: Context, attrs: AttributeSet): View? {
        val view = delegate2?.onCreateView(parent, name, context, attrs)
            ?: delegate2?.onCreateView(name, context, attrs)
            ?: delegate?.onCreateView(name, context, attrs)
            ?: createViewWithFallback(name, context, attrs)
        view?.let { applyTranslations(it, context, attrs) }
        return view
    }

    override fun onCreateView(name: String, context: Context, attrs: AttributeSet): View? {
        val view = delegate2?.onCreateView(name, context, attrs)
            ?: delegate?.onCreateView(name, context, attrs)
            ?: createViewWithFallback(name, context, attrs)
        view?.let { applyTranslations(it, context, attrs) }
        return view
    }

    private fun applyTranslations(view: View, context: Context, attrs: AttributeSet) {
        val ta = context.obtainStyledAttributes(attrs, TRANSLATABLE_ATTRS)
        try {
            val textResId = ta.getResourceId(IDX_TEXT, 0)
            val hintResId = ta.getResourceId(IDX_HINT, 0)
            val descResId = ta.getResourceId(IDX_DESC, 0)
            if (textResId != 0 && !hasFormatPlaceholders(context, textResId)) {
                view.setTag(R.id.wordiy_text_res_id, textResId)
                applyText(view, textResId)
            }
            if (hintResId != 0 && !hasFormatPlaceholders(context, hintResId)) {
                view.setTag(R.id.wordiy_hint_res_id, hintResId)
                applyHint(view, hintResId)
            }
            if (descResId != 0 && !hasFormatPlaceholders(context, descResId)) {
                view.setTag(R.id.wordiy_content_desc_res_id, descResId)
                applyContentDescription(view, descResId)
            }
        } finally {
            ta.recycle()
        }
    }

    private fun createViewWithFallback(name: String, context: Context, attrs: AttributeSet): View? = try {
        if (name.contains('.')) {
            instantiate(name, context, attrs)
        } else {
            CLASS_PREFIXES.firstNotNullOfOrNull { prefix ->
                runCatching { instantiate(prefix + name, context, attrs) }.getOrNull()
            }
        }
    } catch (e: Exception) {
        null
    }

    private fun instantiate(className: String, context: Context, attrs: AttributeSet): View {
        val clazz = context.classLoader.loadClass(className).asSubclass(View::class.java)
        val ctor = clazz.getConstructor(Context::class.java, AttributeSet::class.java)
        return ctor.newInstance(context, attrs)
    }

    private fun hasFormatPlaceholders(context: Context, resId: Int): Boolean = runCatching {
        FORMAT_PLACEHOLDER.containsMatchIn(context.resources.getString(resId))
    }.getOrElse { true } // if unreadable, skip auto-translation

    companion object {
        private val CLASS_PREFIXES = arrayOf("android.widget.", "android.webkit.", "android.app.")
        private val TRANSLATABLE_ATTRS = intArrayOf(
            android.R.attr.text, android.R.attr.hint, android.R.attr.contentDescription,
        )
        private const val IDX_TEXT = 0
        private const val IDX_HINT = 1
        private const val IDX_DESC = 2
        private val FORMAT_PLACEHOLDER = Regex("""%(\d+\$)?[sdxXfegGc]""")

        /** Re-applies translations to every tagged view in [root]'s hierarchy (after locale/OTA change). */
        fun retranslate(root: View) {
            (root.getTag(R.id.wordiy_text_res_id) as? Int)?.let { applyText(root, it) }
            (root.getTag(R.id.wordiy_hint_res_id) as? Int)?.let { applyHint(root, it) }
            (root.getTag(R.id.wordiy_content_desc_res_id) as? Int)?.let { applyContentDescription(root, it) }
            if (root is ViewGroup) for (i in 0 until root.childCount) retranslate(root.getChildAt(i))
        }

        private fun applyText(view: View, resId: Int) {
            (view as? TextView)?.text = view.resources.getText(resId) // WordiyResources: OTA -> bundled
        }

        private fun applyHint(view: View, resId: Int) {
            (view as? TextView)?.hint = view.resources.getText(resId)
        }

        private fun applyContentDescription(view: View, resId: Int) {
            view.contentDescription = view.resources.getText(resId)
        }
    }
}
