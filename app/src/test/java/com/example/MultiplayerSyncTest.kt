package com.example

import com.example.game.multiplayer.MultiplayerCrypto
import com.example.game.multiplayer.RemoteVehicleInterpolator
import com.example.game.multiplayer.RoomMemberDoc
import com.example.game.multiplayer.VehicleSyncStateDoc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiplayerSyncTest {

    @Test
    fun roomCodeAndFriendCodeGenerationAndNormalizationWork() {
        val code = MultiplayerCrypto.generateRoomCode()
        assertTrue("Expected OFF prefix, got $code", code.startsWith("OFF"))
        assertEquals(6, code.length)

        val friendCode1 = MultiplayerCrypto.deriveFriendCode("uid_alpha_123")
        val friendCode2 = MultiplayerCrypto.deriveFriendCode("uid_alpha_123")
        val friendCode3 = MultiplayerCrypto.deriveFriendCode("uid_beta_456")
        assertEquals(friendCode1, friendCode2)
        assertNotEquals(friendCode1, friendCode3)
        assertTrue(friendCode1.startsWith("OD-"))

        assertEquals("OFF472", MultiplayerCrypto.normalizeRoomCode(" off-472! "))
        assertEquals(
            "OFF472",
            MultiplayerCrypto.parseRoomCodeFromUri("offroadodyssey://join?code=off472")
        )
    }

    @Test
    fun passwordHashingIsSaltedByRoomCode() {
        val h1 = MultiplayerCrypto.hashRoomPassword("OFF472", "trail4x4")
        val h2 = MultiplayerCrypto.hashRoomPassword("off472", "trail4x4")
        val h3 = MultiplayerCrypto.hashRoomPassword("OFF999", "trail4x4")
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
        assertEquals("", MultiplayerCrypto.hashRoomPassword("OFF472", "   "))
    }

    @Test
    fun remoteVehicleInterpolatorSmoothsMotionAndPreventsTeleports() {
        val interp = RemoteVehicleInterpolator()
        interp.updateMemberRoster(
            mapOf(
                "peer_1" to RoomMemberDoc(
                    uid = "peer_1",
                    displayName = "Alex",
                    vehicleId = "ridge_runner",
                    paintId = "cobalt",
                    wheelStyleId = "beadlock"
                )
            ),
            currentHostUid = "peer_1"
        )

        // Initial packet spawns cleanly at (10, 2, 5)
        interp.onRemotePacket(
            VehicleSyncStateDoc(
                uid = "peer_1",
                x = 10.0, y = 2.0, z = 5.0,
                vx = 10.0, vy = 0.0, vz = 0.0,
                steerAngle = 0.2,
                speedKmh = 36.0,
                seq = 1
            )
        )
        var list = interp.stepAndBuildRenderList(localUid = "local_me", dt = 0.016f)
        assertEquals(1, list.size)
        assertEquals("Alex", list[0].displayName)
        assertTrue(list[0].isHost)
        assertEquals("ridge_runner", list[0].vehicleSpec.id)

        // Advance smoothly toward a new target 2m ahead (no instant snap)
        interp.onRemotePacket(
            VehicleSyncStateDoc(
                uid = "peer_1",
                x = 12.0, y = 2.0, z = 5.0,
                vx = 10.0, vy = 0.0, vz = 0.0,
                steerAngle = 0.25,
                speedKmh = 36.0,
                seq = 2
            )
        )
        list = interp.stepAndBuildRenderList(localUid = "local_me", dt = 0.05f)
        assertTrue("Expected smooth interpolation between 10 and 12.5, got ${list[0].position.x}", list[0].position.x > 10.0f && list[0].position.x < 12.5f)

        // Out-of-order older seq packet must be ignored
        interp.onRemotePacket(
            VehicleSyncStateDoc(uid = "peer_1", x = 0.0, y = 2.0, z = 0.0, seq = 1)
        )
        val afterStale = interp.stepAndBuildRenderList(localUid = "local_me", dt = 0.016f)
        assertTrue("Older sequence packet should be ignored", afterStale[0].position.x > 10.0f)

        // Huge >25m reset snaps cleanly instead of streaking across the map
        interp.onRemotePacket(
            VehicleSyncStateDoc(uid = "peer_1", x = 80.0, y = 5.0, z = 40.0, seq = 3)
        )
        val afterRespawn = interp.stepAndBuildRenderList(localUid = "local_me", dt = 0.016f)
        assertEquals(80.0f, afterRespawn[0].position.x, 1.0f)
    }
}
