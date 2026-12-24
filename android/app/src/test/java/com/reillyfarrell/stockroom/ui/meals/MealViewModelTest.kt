package com.reillyfarrell.stockroom.ui.meals

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.StockroomRule
import com.reillyfarrell.stockroom.TEST_CLOCK
import com.reillyfarrell.stockroom.TODAY
import com.reillyfarrell.stockroom.await
import com.reillyfarrell.stockroom.data.document.CameraPhoto
import com.reillyfarrell.stockroom.data.document.OpenDocument
import com.reillyfarrell.stockroom.data.document.PagePart
import com.reillyfarrell.stockroom.data.meal.Macros
import com.reillyfarrell.stockroom.data.meal.Meal
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MealViewModelTest {
    @get:Rule
    val rule = StockroomRule()
    private val meals by lazy { rule.database.mealDao() }
    private val camera = FakeCamera()

    /** Any other file can't be opened. */
    private val picture = "content://pictures/lunch.jpg".toUri()

    private fun open(id: String? = null, day: LocalDate? = null, savedState: SavedStateHandle? = null) = runBlocking {
        MealViewModel(
            savedState ?: SavedStateHandle(mapOf("id" to id, "day" to day?.toString())),
            meals,
            { uri -> if (uri == picture || uri == camera.uri) FakePicture() else throw IOException("Missing") },
            camera,
            TEST_CLOCK,
        ).also { model -> model.state.await { !it.loading } }
    }

    private suspend fun MealViewModel.finishPhoto() = state.await { !it.readingPhoto }

    private suspend fun on(day: LocalDate) = meals.observeDay(day).first()

    @Test
    fun `records a meal once, on the chosen day`() = runBlocking {
        val yesterday = TODAY.minusDays(1)
        val viewModel = open(day = yesterday)
        assertFalse(viewModel.state.value.canSave)
        viewModel.setName(" Pasta ")
        viewModel.setCalories("6a5.0")
        viewModel.setProtein("22")
        viewModel.setCarbs("80")
        viewModel.setFat("15")
        viewModel.setFiber("6")
        repeat(2) { viewModel.save() }
        viewModel.state.await { it.done }

        val meal = on(yesterday).single()
        assertEquals(listOf("Pasta", 650, Macros(22, 80, 15, 6)), listOf(meal.name, meal.calories, meal.macros))
        assertTrue(on(TODAY).isEmpty())
    }

    @Test
    fun `a photo is enough, and is kept small`() = runBlocking {
        val viewModel = open()
        viewModel.preparePhoto()
        viewModel.onPhoto(taken = true)
        viewModel.finishPhoto()
        assertFalse(camera.exists)
        viewModel.save()
        viewModel.state.await { it.done }

        val meal = on(TODAY).single()
        assertNull(meal.calories)
        val photo = meal.photo!!
        val kept = BitmapFactory.decodeByteArray(photo, 0, photo.size)
        assertEquals(800 to 600, kept.width to kept.height)
    }

    @Test
    fun `backing out of the camera keeps the photo that was there`() = runBlocking {
        val viewModel = open()
        viewModel.usePicture(picture)
        val photo = viewModel.finishPhoto().photo
        assertNotNull(photo)

        viewModel.preparePhoto()
        viewModel.onPhoto(taken = false)
        assertFalse(camera.exists)
        viewModel.usePicture("content://pictures/broken".toUri())
        assertEquals(R.string.meal_cant_open, viewModel.finishPhoto().problem)
        assertArrayEquals(photo, viewModel.state.value.photo)

        viewModel.removePhoto()
        assertFalse(viewModel.state.value.canSave)
    }

    @Test
    fun `editing changes the same meal and keeps its place`() = runBlocking {
        val added = TEST_CLOCK.instant().minusSeconds(60)
        val day = TODAY.minusDays(3)
        meals.save(Meal("m", day, added, "Soup", null, Macros(10, 20, 5, 3), byteArrayOf(1, 2)))
        val viewModel = open("m")
        assertEquals("Soup", viewModel.state.value.name)
        viewModel.setCalories("300")
        viewModel.save()
        viewModel.state.await { it.done }

        val meal = on(day).single()
        assertEquals(listOf("m", added, 300, Macros(10, 20, 5, 3)), listOf(meal.id, meal.addedAt, meal.calories, meal.macros))
        assertArrayEquals(byteArrayOf(1, 2), meal.photo)
    }

    @Test
    fun `deletes a meal, and closes if it's already gone`() = runBlocking {
        meals.save(Meal("m", TODAY, TEST_CLOCK.instant(), "Soup", 300, Macros(), null))
        val viewModel = open("m")
        viewModel.delete()
        viewModel.state.await { it.done }
        assertTrue(on(TODAY).isEmpty())
        assertTrue(open("m").state.value.done)
    }

    @Test
    fun `what was typed survives Android closing the app`() = runBlocking {
        val savedState = SavedStateHandle(mapOf("id" to null, "day" to TODAY.toString()))
        open(savedState = savedState).apply {
            setName("Curry")
            setCalories("700")
            setFat("30")
        }
        val reopened = open(savedState = savedState).state.value
        assertEquals(listOf("Curry", "700", "30"), listOf(reopened.name, reopened.calories, reopened.fat))
    }

    private class FakeCamera : CameraPhoto {
        var exists = false
        override val uri = "content://photos/photo.jpg".toUri()
        override fun prepare(): Uri = uri.also { exists = true }
        override fun delete() {
            exists = false
        }
    }

    private class FakePicture : OpenDocument {
        override val pageCount = 1
        override suspend fun picture(part: PagePart): Bitmap = Bitmap.createBitmap(4000, 3000, Bitmap.Config.ARGB_8888)
        override suspend fun read(parts: List<PagePart>) = error("Not needed")
        override fun close() = Unit
    }
}
