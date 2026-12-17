# Connecting your Mines demo game to Floating Control

Floating Control sends this broadcast every time the slider moves:

- Action: `com.floatingcontrol.ACTION_SET_OPACITY`
- Extra: `opacity` (Int, 0..100)

Your game listens for it and changes the alpha of its own tiles.

## Kotlin (Android Views), add this to your game's Activity

```kotlin
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build

class GameActivity : Activity() {

    // Put every tile view of your grid in this list when you create them.
    private val tiles = mutableListOf<View>()

    private val opacityReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val value = intent.getIntExtra("opacity", 100).coerceIn(0, 100)
            val alpha = value / 100f
            tiles.forEach { it.alpha = alpha }
        }
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter("com.floatingcontrol.ACTION_SET_OPACITY")
        if (Build.VERSION.SDK_INT >= 33) {
            // EXPORTED is required to receive it from another app.
            registerReceiver(opacityReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(opacityReceiver, filter)
        }
    }

    override fun onStop() {
        unregisterReceiver(opacityReceiver)
        super.onStop()
    }
}
```

Notes:
- Register the receiver in code (as above), not in AndroidManifest.xml.
  Android 8+ does not deliver this kind of broadcast to manifest receivers.
- The game must be open (between onStart and onStop) to receive it.
  Moving the slider while the game is in the background changes nothing.
- If your game uses Jetpack Compose, keep the value in a `mutableStateOf(1f)`
  and use `Modifier.alpha(tileAlpha)` on each tile instead of the list.
