package com.jlindemann.science.model

/** [name] is the English key; [displayName] is what is shown, in the app's language. */
data class Ion(val name: String, val short: String, val count: Int, var displayName: String = name.replaceFirstChar { it.uppercase() })

