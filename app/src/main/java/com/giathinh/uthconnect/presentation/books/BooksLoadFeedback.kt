package com.giathinh.uthconnect.presentation.books

import com.giathinh.uthconnect.R

internal const val BOOKS_REFRESH_INDICATOR_TAG = "books_refresh_indicator"

internal fun BooksFailure.booksLoadFailureLabel(): Int = when (this) {
    BooksFailure.LOAD_NETWORK -> R.string.books_load_network
    BooksFailure.LOAD_UNAUTHENTICATED -> R.string.books_load_unauthenticated
    BooksFailure.LOAD_FORBIDDEN -> R.string.books_load_forbidden
    BooksFailure.LOAD_SERVER -> R.string.books_load_server
    else -> R.string.books_error_title
}
