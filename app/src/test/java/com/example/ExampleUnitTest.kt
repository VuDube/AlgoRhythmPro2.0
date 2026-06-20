package com.example

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.URL

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun verifyAssetsAndRecommendations() {
    val userDir = File(System.getProperty("user.dir"))
    println("User dir is: ${userDir.absolutePath}")
    
    val candidatePaths = listOf(
        File(userDir, "src/main/assets"),
        File(userDir, "app/src/main/assets"),
        File("/app/src/main/assets"),
        File("/app/applet/app/src/main/assets")
    )
    
    var assetsDir: File? = null
    for (path in candidatePaths) {
        if (path.exists() && path.isDirectory) {
            assetsDir = path
            break
        }
    }
    
    if (assetsDir == null) {
        assetsDir = File(userDir, "src/main/assets")
    }
    
    val openL3File = File(assetsDir, "openl3_model.tflite")
    val lightFMFile = File(assetsDir, "lightfm_model.tflite")
    
    assertTrue("openl3_model.tflite assets must exist", openL3File.exists())
    assertTrue("lightfm_model.tflite assets must exist", lightFMFile.exists())
    assertTrue("openl3_model.tflite size must be non-zero", openL3File.length() > 0)
    assertTrue("lightfm_model.tflite size must be non-zero", lightFMFile.length() > 0)
    
    println("Assets validated successfully. OpenL3 size: ${openL3File.length()} bytes, LightFM size: ${lightFMFile.length()} bytes.")
  }
}

