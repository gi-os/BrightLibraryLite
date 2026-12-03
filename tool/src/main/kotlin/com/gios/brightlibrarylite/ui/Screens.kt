package com.gios.brightlibrarylite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.gios.brightlibrarylite.data.AppFiles
import com.gios.brightlibrarylite.data.Book
import com.gios.brightlibrarylite.data.BookKind
import com.gios.brightlibrarylite.data.BookRepository
import com.gios.brightlibrarylite.data.Library
import com.gios.brightlibrarylite.data.SettingsRepository
import com.gios.brightlibrarylite.hw.KeyedViewModel
import com.gios.brightlibrarylite.hw.WheelScroll
import com.gios.brightlibrarylite.ui.comic.ComicReader
import com.gios.brightlibrarylite.ui.home.BookActions
import com.gios.brightlibrarylite.ui.home.HomeScreen
import com.gios.brightlibrarylite.ui.home.SeriesShelf
import com.gios.brightlibrarylite.ui.light.LightBarItem
import com.gios.brightlibrarylite.ui.light.LightBottomBar
import com.gios.brightlibrarylite.ui.light.LightIcons
import com.gios.brightlibrarylite.ui.light.LightRule
import com.gios.brightlibrarylite.ui.light.LightText
import com.gios.brightlibrarylite.ui.light.LightTextVariant
import com.gios.brightlibrarylite.ui.light.LightThemeTokens
import com.gios.brightlibrarylite.ui.light.LightTopBar
import com.gios.brightlibrarylite.ui.light.designVerticalPxToDp
import com.gios.brightlibrarylite.ui.light.gridUnitsAsDp
import com.gios.brightlibrarylite.ui.light.lightClickable
import com.gios.brightlibrarylite.ui.light.lightInset
import com.gios.brightlibrarylite.ui.reader.BookPages
import com.gios.brightlibrarylite.ui.reader.ReaderScreen
import com.gios.brightlibrarylite.ui.settings.SettingsScreen
import com.gios.brightlibrarylite.ui.theme.FastReadTheme
import com.thelightphone.sdk.InitialScreen
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.textentry.LightTextEditResult
import com.thelightphone.sdk.ui.LightTextField
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Every screen in the tool.
 *
 * The full app was one Activity with a Compose NavHost. A Light SDK tool is a stack of
 * `LightScreen`s instead, and the system back gesture pops the current one. That decided where the
 * seams are: anything the back gesture should close (a book's actions, the word reader on top of
 * the pages) is its own screen, and the reader's sheets are drawn inside the reader.
 */
abstract class BooksScreen<R>(sealedActivity: SealedLightActivity) :
    LightScreen<R, KeyedViewModel<R>>(sealedActivity) {

    init {
        // The SDK gives screens the tool's files directory; everything on disk hangs off it.
        AppFiles.init(lightContext.filesDir)
        BookRepository.load()
        SettingsRepository.load()
    }

    @Suppress("UNCHECKED_CAST")
    override val viewModelClass: Class<KeyedViewModel<R>> = KeyedViewModel::class.java as Class<KeyedViewModel<R>>

    override fun createViewModel(): KeyedViewModel<R> = KeyedViewModel()

    override fun onAppPause() {
        PauseHooks.run()
    }

    override fun willHide() {
        PauseHooks.run()
    }

    @Composable
    final override fun Content() {
        FastReadTheme { Screen() }
    }

    @Composable
    abstract fun Screen()
}

/** The shelf. Sweeps the Books folder every time it is shown. */
@InitialScreen
class ShelfScreen(sealedActivity: SealedLightActivity) : BooksScreen<Unit>(sealedActivity) {

    @Composable
    override fun Screen() {
        LaunchedEffect(Unit) { Library.sync() }
        HomeScreen(
            onOpenBook = { openBook(this, it) },
            onOpenSettings = { navigateTo(::SettingsPage) },
            onAddBooks = { navigateTo(::AddBooksScreen) },
            onOpenSeries = { key -> navigateTo({ SeriesScreen(it, key) }) },
            onBookActions = { book -> navigateTo({ BookActionsScreen(it, book.id) }) },
        )
    }
}

internal fun openBook(from: BooksScreen<*>, book: Book) {
    if (book.kind == BookKind.Comic) {
        from.navigateTo({ ComicScreen(it, book.id) })
    } else {
        from.navigateTo({ BookScreen(it, book.id) })
    }
}

class SeriesScreen(
    sealedActivity: SealedLightActivity,
    private val seriesKey: String,
) : BooksScreen<Unit>(sealedActivity) {

    @Composable
    override fun Screen() {
        SeriesShelf(
            seriesKey = seriesKey,
            onOpenBook = { openBook(this, it) },
            onBookActions = { book -> navigateTo({ BookActionsScreen(it, book.id) }) },
            onBack = { goBack() },
        )
    }
}

/** A text book, opened to its pages. FASTREAD puts the word reader on top. */
class BookScreen(
    sealedActivity: SealedLightActivity,
    private val bookId: String,
) : BooksScreen<Unit>(sealedActivity) {

    @Composable
    override fun Screen() {
        BookPages(
            bookId = bookId,
            onFastRead = { index -> navigateTo({ RsvpScreen(it, bookId, index) }) },
            onExit = { goBack() },
        )
    }
}

/** The RSVP word reader. Returns the word it reached, which the pages then open at. */
class RsvpScreen(
    sealedActivity: SealedLightActivity,
    private val bookId: String,
    private val startIndex: Int,
) : BooksScreen<Int>(sealedActivity) {

    @Composable
    override fun Screen() {
        ReaderScreen(
            bookId = bookId,
            startIndex = startIndex,
            onBack = { index ->
                BookRepository.updateProgress(bookId, index)
                goBack(index)
            },
        )
    }
}

class ComicScreen(
    sealedActivity: SealedLightActivity,
    private val bookId: String,
) : BooksScreen<Unit>(sealedActivity) {

    @Composable
    override fun Screen() {
        ComicReader(bookId = bookId, onBack = { goBack() })
    }
}

class SettingsPage(sealedActivity: SealedLightActivity) : BooksScreen<Unit>(sealedActivity) {

    @Composable
    override fun Screen() {
        SettingsScreen(onBack = { goBack() })
    }
}

/** A book's long-press actions. */
class BookActionsScreen(
    sealedActivity: SealedLightActivity,
    private val bookId: String,
) : BooksScreen<Unit>(sealedActivity) {

    @Composable
    override fun Screen() {
        val book = BookRepository.books.firstOrNull { it.id == bookId }
        if (book == null) {
            LaunchedEffect(Unit) { goBack() }
            return
        }
        BookActions(
            book = book,
            onRename = { navigateTo({ RenameScreen(it, bookId) }) { goBack() } },
            onFlipDirection = {
                BookRepository.setReadingDirection(book.id, !book.rightToLeft)
                goBack()
            },
            onDelete = {
                BookRepository.deleteBook(book)
                goBack()
            },
            onDismiss = { goBack() },
        )
    }
}

/**
 * Fix a book's title and author, on the LP3 keyboard.
 *
 * The full app had one page with two text fields and the system keyboard. The SDK's way is a field
 * that opens a full-screen editor, so each field is edited on its own; the values wait here, on the
 * screen object, while the editor is up.
 */
class RenameScreen(
    sealedActivity: SealedLightActivity,
    private val bookId: String,
) : BooksScreen<Boolean>(sealedActivity) {

    private val original = BookRepository.getBook(bookId)
    private var title by mutableStateOf(original?.title.orEmpty())
    private var author by mutableStateOf(original?.author.orEmpty())

    @Composable
    override fun Screen() {
        val colors = LightThemeTokens.colors
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding(),
        ) {
            LightTopBar(
                title = "Name",
                left = LightBarItem.Icon(LightIcons.Back, onClick = { goBack(false) }),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = lightInset()),
            ) {
                LightTextField(
                    label = "Title",
                    value = title,
                    placeholder = "Title",
                    onClick = {
                        enterText("Title", title) { typed ->
                            if (typed.isNotBlank()) title = typed.trim()
                        }
                    },
                )
                LightTextField(
                    label = "Author",
                    value = author,
                    placeholder = "Author",
                    onClick = {
                        enterText("Author", author) { typed ->
                            author = typed.trim()
                        }
                    },
                )
                Spacer(Modifier.height(0.7f.gridUnitsAsDp()))
                LightText(
                    text = "Volumes stack into a series by their titles: \"Name, Vol. 3\", \"Name #3\" " +
                        "or \"Name v03\".",
                    variant = LightTextVariant.Detail,
                    lighten = true,
                )
            }
            LightRule()
            LightBottomBar(
                items = listOf(
                    LightBarItem.Text(text = "CANCEL", lighten = true, onClick = { goBack(false) }),
                    LightBarItem.Text(
                        text = "SAVE",
                        onClick = {
                            BookRepository.rename(bookId, title, author)
                            goBack(true)
                        },
                    ),
                ),
            )
        }
    }
}

/**
 * Text entry on Light's keyboard: the system keyboard where LightOS has one, the SDK's
 * built-in one otherwise. [onText] gets what was submitted; backing out calls nothing.
 *
 * The SDK can hand the result over while its own keyboard screen is still on top, where a
 * navigateTo or goBack would be taken by that screen's closing. So the result is acted on
 * one turn of the main loop later, once that screen is gone.
 */
fun SimpleLightScreen<*>.enterText(
    title: String,
    initial: String = "",
    submitLabel: String = "DONE",
    onText: (String) -> Unit,
) = editText(
    title = title,
    text = initial,
    singleLine = true,
    autoCapitalize = true,
    submitLabel = submitLabel,
) { result ->
    if (result is LightTextEditResult.Submitted) afterKeyboard { onText(result.text) }
}

/** Runs [block] on the next turn of the main loop. */
private fun afterKeyboard(block: () -> Unit) {
    CoroutineScope(Dispatchers.Main).launch { block() }
}

/** What ADD does in the Lite tool: explain the Tool Manager's Books folder, and check it now. */
class AddBooksScreen(sealedActivity: SealedLightActivity) : BooksScreen<Unit>(sealedActivity) {

    @Composable
    override fun Screen() {
        val colors = LightThemeTokens.colors
        val sync by Library.state.collectAsState()
        val scope = rememberCoroutineScope()
        val scroll = rememberScrollState()
        WheelScroll(scroll)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding(),
        ) {
            LightTopBar(
                title = "Add books",
                left = LightBarItem.Icon(LightIcons.Back, onClick = { goBack() }),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scroll)
                    .padding(horizontal = lightInset()),
                verticalArrangement = Arrangement.Top,
            ) {
                Step("1", "On a computer on the same Wi-Fi as this phone, open the Tool Manager.")
                Step("2", "Choose BrightLibrary Lite, then the Books folder.")
                Step("3", "Upload EPUB, MOBI, AZW3 or CBZ files.")
                Step("4", "Come back here. New books are imported when the shelf opens, or straight away if it is already open.")
                Spacer(Modifier.height(1f.gridUnitsAsDp()))
                LightText(
                    text = "Comics (CBZ, or an EPUB of page scans) are converted to greyscale pages " +
                        "for this screen when they are imported, which takes a minute for a long volume.",
                    variant = LightTextVariant.Detail,
                    lighten = true,
                )
                Spacer(Modifier.height(1f.gridUnitsAsDp()))
                LightText(
                    text = "Press and hold a book to rename or delete it.",
                    variant = LightTextVariant.Detail,
                    lighten = true,
                )
                Spacer(Modifier.height(1f.gridUnitsAsDp()))
                if (sync.running) {
                    LightText(text = sync.step ?: "Importing…", variant = LightTextVariant.Detail)
                } else {
                    sync.message?.let { LightText(text = it, variant = LightTextVariant.Copy) }
                    if (sync.failedCount > 0) {
                        Spacer(Modifier.height(6f.designVerticalPxToDp()))
                        LightText(text = Library.failedText(sync.failedCount), variant = LightTextVariant.Copy)
                    }
                }
            }
            LightRule()
            LightBottomBar(
                items = listOf(
                    LightBarItem.Text(
                        text = if (sync.running) "IMPORTING" else "CHECK FOLDER",
                        lighten = sync.running,
                        onClick = { if (!sync.running) scope.launch { Library.sync() } },
                    ),
                ),
            )
        }
    }

    @Composable
    private fun Step(number: String, text: String) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6f.designVerticalPxToDp())) {
            LightText(text = "$number.  $text", variant = LightTextVariant.Copy)
        }
    }
}
