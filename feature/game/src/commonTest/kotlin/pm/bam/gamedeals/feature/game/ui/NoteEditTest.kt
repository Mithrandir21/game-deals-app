package pm.bam.gamedeals.feature.game.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class NoteEditTest {

    @Test
    fun saving_text_saves_it_trimmed() {
        assertEquals(NoteEdit.Save("Wait for 80%"), noteEdit("  Wait for 80% ", openedWith = ""))
    }

    @Test
    fun clearing_a_note_the_editor_showed_deletes_it() {
        assertEquals(NoteEdit.Delete, noteEdit(" ", openedWith = "Wait for 80%"))
    }

    @Test
    fun saving_an_editor_that_opened_empty_deletes_nothing() {
        // The note may simply not have loaded yet when the editor opened.
        assertEquals(NoteEdit.Nothing, noteEdit("", openedWith = ""))
    }
}
