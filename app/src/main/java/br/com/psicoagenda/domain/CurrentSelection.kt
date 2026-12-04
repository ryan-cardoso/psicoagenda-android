package br.com.psicoagenda.domain

/** Keep only an ID in UI state; render against the currently observed records. */
internal fun <T> currentSelection(id: String?, records: List<T>, idOf: (T) -> String): T? =
    if (id == null) null else records.firstOrNull { idOf(it) == id }
