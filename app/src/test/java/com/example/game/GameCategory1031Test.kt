package com.example.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GameCategory1031Test {

    @Test
    fun `R3 CATEGORY_GAME classifies Bounty Rush as a game`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val gamePackage = "com.bandainamcoent.opbrww"
        val shadowPm = Shadows.shadowOf(context.packageManager)
        val appInfo = android.content.pm.ApplicationInfo().apply {
            this.packageName = gamePackage
            this.name = "ONE PIECE Bounty Rush"
            this.nonLocalizedLabel = "ONE PIECE Bounty Rush"
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                this.category = android.content.pm.ApplicationInfo.CATEGORY_GAME
            }
        }
        val pkgInfo = android.content.pm.PackageInfo().apply {
            this.packageName = gamePackage
            this.applicationInfo = appInfo
        }
        shadowPm.installPackage(pkgInfo)
        assertTrue(GameAccessGate.isGameApp(context, gamePackage, "ONE PIECE Bounty Rush"))
    }
}
