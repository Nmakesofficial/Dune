package com.example.ui.components

import com.example.R

/** Drawable for a file, or null when there is no matching icon. */
fun languageIconFor(path: String): Int? = when (path.substringAfterLast('.').lowercase()) {
    "kt", "kts" -> R.drawable.ic_svg_kotlin
    "py" -> R.drawable.ic_svg_py
    "js", "mjs" -> R.drawable.ic_svg_js
    "ts" -> R.drawable.ic_svg_ts
    "tsx", "jsx" -> R.drawable.ic_svg_react
    "cpp", "cc", "hpp" -> R.drawable.ic_svg_cpp
    "rs" -> R.drawable.ic_svg_rust
    "vue" -> R.drawable.ic_svg_vue
    "sh" -> R.drawable.ic_svg_terminal
    else -> null
}
