package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.CUBE_3X3_CODE
import com.example.data.PenaltyType
import com.example.data.SolveRecord
import com.example.domain.BackupManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun backupManager_jsonRoundTripAndCsvExport() {
    val original = listOf(
      SolveRecord(
        id = 1,
        cubeType = CUBE_3X3_CODE,
        rawDurationMillis = 14_235L,
        rawDurationNanos = 14_235_000_000L,
        penalty = PenaltyType.NONE.code,
        scramble = "R U R' U' F' U F",
        timestampMillis = 1_735_000_001_000L,
        solveNumber = 1,
        notes = "F2L mượt",
        videoTitle = "PB 3x3 #1",
        videoPath = "/tmp/pb1.mp4",
      ),
      SolveRecord(
        id = 2,
        cubeType = CUBE_3X3_CODE,
        rawDurationMillis = 16_800L,
        rawDurationNanos = 16_800_000_000L,
        penalty = PenaltyType.PLUS_TWO.code,
        scramble = "R U R' U' F' U F",
        timestampMillis = 1_735_000_002_000L,
        solveNumber = 2,
        notes = "Lệch U",
      ),
    )

    val json = BackupManager.exportToJson(original)
    val parsed = BackupManager.parseJsonBackup(json).getOrThrow()
    assertEquals(2, parsed.size)
    assertEquals("F2L mượt", parsed[0].notes)
    assertEquals("/tmp/pb1.mp4", parsed[0].videoPath)
    assertEquals(PenaltyType.PLUS_TWO, parsed[1].penaltyEnum)

    val csv = BackupManager.exportToCsv(original)
    assertTrue(csv.contains("14.235"))
    assertTrue(csv.contains("F2L mượt"))
  }
}
