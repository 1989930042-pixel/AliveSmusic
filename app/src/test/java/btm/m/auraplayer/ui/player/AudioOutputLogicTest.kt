package btm.m.auraplayer.ui.player

import android.media.AudioDeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioOutputLogicTest {
    @Test
    fun deviceTypesMapToOutputKinds() {
        assertEquals(AudioOutputKind.Usb, audioOutputKindOf(AudioDeviceInfo.TYPE_USB_HEADSET))
        assertEquals(AudioOutputKind.Usb, audioOutputKindOf(AudioDeviceInfo.TYPE_USB_DEVICE))
        assertEquals(AudioOutputKind.Wired, audioOutputKindOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES))
        assertEquals(AudioOutputKind.Wired, audioOutputKindOf(AudioDeviceInfo.TYPE_WIRED_HEADSET))
        assertEquals(AudioOutputKind.Bluetooth, audioOutputKindOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        assertEquals(AudioOutputKind.Bluetooth, audioOutputKindOf(AudioDeviceInfo.TYPE_BLE_HEADSET))
        assertEquals(AudioOutputKind.Phone, audioOutputKindOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertNull(audioOutputKindOf(AudioDeviceInfo.TYPE_TELEPHONY))
    }

    @Test
    fun activeKindFollowsUsbWiredBluetoothPhonePriority() {
        assertEquals(
            AudioOutputKind.Usb,
            inferActiveAudioOutputKind(listOf(AudioOutputKind.Phone, AudioOutputKind.Bluetooth, AudioOutputKind.Wired, AudioOutputKind.Usb)),
        )
        assertEquals(
            AudioOutputKind.Wired,
            inferActiveAudioOutputKind(listOf(AudioOutputKind.Phone, AudioOutputKind.Bluetooth, AudioOutputKind.Wired)),
        )
        assertEquals(
            AudioOutputKind.Bluetooth,
            inferActiveAudioOutputKind(listOf(AudioOutputKind.Phone, AudioOutputKind.Bluetooth)),
        )
        assertEquals(AudioOutputKind.Phone, inferActiveAudioOutputKind(listOf(AudioOutputKind.Phone)))
        assertEquals(AudioOutputKind.Phone, inferActiveAudioOutputKind(emptyList()))
    }
}