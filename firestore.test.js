const { describe, it, before, after, beforeEach } = require('node:test');
const fs = require('node:fs');
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require('@firebase/rules-unit-testing');

const PROJECT_ID = 'demo-no-project';
const HOST_UID = 'user_host_001';
const PLAYER2_UID = 'user_p2_002';
const PLAYER3_UID = 'user_p3_003';
const PLAYER4_UID = 'user_p4_004';
const PLAYER5_UID = 'user_p5_005';
const OUTSIDER_UID = 'user_outsider_999';

const pastTs = () => new Date(Date.now() - 1500);

function validProfile(uid, name = 'Trail Host', code = 'OD-1A2B') {
  return {
    uid,
    displayName: name,
    avatarSeed: 2,
    friendCode: code,
    online: true,
    currentRoomCode: '',
    selectedVehicleId: 'trailblazer_4x4',
    selectedPaintId: 'ochre',
    lastSeenAt: pastTs(),
    createdAt: pastTs(),
    updatedAt: pastTs(),
  };
}

function validRoom(hostUid, roomCode = 'OFF472', overrides = {}) {
  return {
    roomCode,
    roomName: 'Mountain Explorers',
    hostUid,
    maxPlayers: 4,
    mapId: 'green_valley',
    weather: 'SUNNY',
    timeOfDay: 'GOLDEN_HOUR',
    gameMode: 'FREE_ROAM',
    publicRoom: true,
    passwordProtected: false,
    passwordHash: '',
    vehicleRestriction: 'ALL',
    status: 'WAITING',
    memberUids: [hostUid],
    activeCheckpointId: '',
    challengeWinnerUid: '',
    challengeWinnerName: '',
    createdAt: pastTs(),
    updatedAt: pastTs(),
    ...overrides,
  };
}

function validMember(uid, name = 'Trail Driver', overrides = {}) {
  return {
    uid,
    displayName: name,
    avatarSeed: 1,
    vehicleId: 'trailblazer_4x4',
    paintId: 'ochre',
    wheelStyleId: 'alloy',
    ready: false,
    connected: true,
    helpRequested: false,
    joinedAt: pastTs(),
    lastHeartbeatAt: pastTs(),
    ...overrides,
  };
}

function validVehicleState(uid, overrides = {}) {
  return {
    uid,
    x: 12.5,
    y: 4.2,
    z: -8.1,
    qx: 0.0,
    qy: 0.0,
    qz: 0.0,
    qw: 1.0,
    vx: 3.1,
    vy: 0.0,
    vz: 1.2,
    avx: 0.0,
    avy: 0.05,
    avz: 0.0,
    steerAngle: 0.12,
    wheelSpin: 14.5,
    compFL: 0.35,
    compFR: 0.36,
    compRL: 0.34,
    compRR: 0.33,
    throttle: 0.7,
    brake: 0.0,
    speedKmh: 28.4,
    headlightsOn: true,
    awd: true,
    terrainType: 'GRAVEL',
    seq: 1,
    updatedAt: pastTs(),
    ...overrides,
  };
}

let testEnv;

describe('Offroad Odyssey Multiplayer Firestore Security Rules', () => {
  before(async () => {
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        host: '127.0.0.1',
        port: 8085,
        rules: fs.readFileSync('firestore.rules', 'utf8'),
      },
    });
  });

  after(async () => {
    await testEnv.cleanup();
  });

  beforeEach(async () => {
    await testEnv.clearFirestore();
  });

  it('denies all unauthenticated reads and writes across collections', async () => {
    const anonDb = testEnv.unauthenticatedContext().firestore();
    await assertFails(anonDb.collection('users').doc(HOST_UID).get());
    await assertFails(anonDb.collection('users').doc(HOST_UID).set(validProfile(HOST_UID)));
    await assertFails(anonDb.collection('rooms').doc('room_1').get());
    await assertFails(anonDb.collection('room_codes').doc('OFF472').get());
    await assertFails(anonDb.collection('friend_codes').doc('OD-1A2B').get());
  });

  it('enforces owner-scoped user profiles, friend codes, friends, and reports', async () => {
    const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
    const p2Db = testEnv.authenticatedContext(PLAYER2_UID).firestore();

    // Create own profile & friend code
    await assertSucceeds(hostDb.collection('users').doc(HOST_UID).set(validProfile(HOST_UID)));
    await assertSucceeds(
      hostDb.collection('friend_codes').doc('OD-1A2B').set({
        uid: HOST_UID,
        displayName: 'Trail Host',
        avatarSeed: 2,
        createdAt: pastTs(),
      })
    );

    // Reject shadow field injection on profile
    await assertFails(
      p2Db.collection('users').doc(PLAYER2_UID).set({
        ...validProfile(PLAYER2_UID, 'Player Two', 'OD-2B3C'),
        email: 'leak@example.com',
      })
    );

    // Cross-user profile write denied; exact-doc get allowed for friend presence; blind list denied
    await assertFails(p2Db.collection('users').doc(HOST_UID).update({ displayName: 'Hacked' }));
    await assertSucceeds(p2Db.collection('users').doc(HOST_UID).get());
    await assertFails(p2Db.collection('users').get());
    await assertFails(p2Db.collection('friend_codes').get());

    // Friends list is strictly owner-scoped & blocks self-friending
    await assertSucceeds(
      p2Db.collection('users').doc(PLAYER2_UID).collection('friends').doc(HOST_UID).set({
        friendUid: HOST_UID,
        friendName: 'Trail Host',
        friendCode: 'OD-1A2B',
        avatarSeed: 2,
        addedAt: pastTs(),
      })
    );
    await assertFails(
      p2Db.collection('users').doc(PLAYER2_UID).collection('friends').doc(PLAYER2_UID).set({
        friendUid: PLAYER2_UID,
        friendName: 'Self',
        friendCode: 'OD-2B3C',
        avatarSeed: 1,
        addedAt: pastTs(),
      })
    );
    await assertFails(hostDb.collection('users').doc(PLAYER2_UID).collection('friends').get());

    // Reports are append-only by reporter
    const repRef = p2Db.collection('users').doc(PLAYER2_UID).collection('reports').doc('rep_1');
    await assertSucceeds(
      repRef.set({
        reporterUid: PLAYER2_UID,
        reportedUid: OUTSIDER_UID,
        reportedName: 'BadDriver',
        roomId: 'room_1',
        reason: 'Spamming chat',
        createdAt: pastTs(),
      })
    );
    await assertFails(repRef.delete());
  });

  it('supports room creation, unique room codes, 4-player joins, capacity cap, and playing/closed locks', async () => {
    const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
    const p2Db = testEnv.authenticatedContext(PLAYER2_UID).firestore();
    const p3Db = testEnv.authenticatedContext(PLAYER3_UID).firestore();
    const p4Db = testEnv.authenticatedContext(PLAYER4_UID).firestore();
    const p5Db = testEnv.authenticatedContext(PLAYER5_UID).firestore();

    // Reserve room code and create room
    await assertSucceeds(
      hostDb.collection('room_codes').doc('OFF472').set({
        roomId: 'room_001',
        hostUid: HOST_UID,
        publicRoom: true,
        createdAt: pastTs(),
      })
    );
    // Another player cannot overwrite an existing room code
    await assertFails(
      p2Db.collection('room_codes').doc('OFF472').set({
        roomId: 'room_evil',
        hostUid: PLAYER2_UID,
        publicRoom: true,
        createdAt: pastTs(),
      })
    );

    const roomRef = hostDb.collection('rooms').doc('room_001');
    await assertSucceeds(roomRef.set(validRoom(HOST_UID, 'OFF472')));
    await assertSucceeds(roomRef.collection('members').doc(HOST_UID).set(validMember(HOST_UID, 'Host')));

    // Filtered Quick Join query succeeds; unfiltered query fails
    await assertSucceeds(
      p2Db.collection('rooms').where('publicRoom', '==', true).where('status', '==', 'WAITING').get()
    );
    await assertFails(p2Db.collection('rooms').get());

    // Players 2, 3, and 4 join cleanly (up to maxPlayers=4)
    await assertSucceeds(
      p2Db.collection('rooms').doc('room_001').update({
        memberUids: [HOST_UID, PLAYER2_UID],
        updatedAt: pastTs(),
      })
    );
    await assertSucceeds(
      p2Db.collection('rooms').doc('room_001').collection('members').doc(PLAYER2_UID)
        .set(validMember(PLAYER2_UID, 'Driver 2'))
    );

    await assertSucceeds(
      p3Db.collection('rooms').doc('room_001').update({
        memberUids: [HOST_UID, PLAYER2_UID, PLAYER3_UID],
        updatedAt: pastTs(),
      })
    );
    await assertSucceeds(
      p4Db.collection('rooms').doc('room_001').update({
        memberUids: [HOST_UID, PLAYER2_UID, PLAYER3_UID, PLAYER4_UID],
        updatedAt: pastTs(),
      })
    );

    // 5th player rejected because room is full (4/4)
    await assertFails(
      p5Db.collection('rooms').doc('room_001').update({
        memberUids: [HOST_UID, PLAYER2_UID, PLAYER3_UID, PLAYER4_UID, PLAYER5_UID],
        updatedAt: pastTs(),
      })
    );

    // Non-host cannot modify room weather or start the game
    await assertFails(
      p2Db.collection('rooms').doc('room_001').update({
        weather: 'RAIN',
        updatedAt: pastTs(),
      })
    );

    // Host kicks Player 4 and starts session -> PLAYING
    await assertSucceeds(
      roomRef.update({
        memberUids: [HOST_UID, PLAYER2_UID, PLAYER3_UID],
        updatedAt: pastTs(),
      })
    );
    await assertSucceeds(
      roomRef.update({
        status: 'PLAYING',
        activeCheckpointId: 'vp_snow_pass',
        updatedAt: pastTs(),
      })
    );

    // New player cannot join once status == PLAYING even though room has 3/4 slots
    await assertFails(
      p5Db.collection('rooms').doc('room_001').update({
        memberUids: [HOST_UID, PLAYER2_UID, PLAYER3_UID, PLAYER5_UID],
        updatedAt: pastTs(),
      })
    );

    // Host closes room -> terminal CLOSED lock prevents further updates
    await assertSucceeds(
      roomRef.update({
        status: 'CLOSED',
        memberUids: [],
        updatedAt: pastTs(),
      })
    );
    await assertFails(
      roomRef.update({
        status: 'WAITING',
        updatedAt: pastTs(),
      })
    );
  });

  it('enforces Parent Gate on members, vehicle_states, and denormalized chat queries + graceful host migration', async () => {
    const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
    const p2Db = testEnv.authenticatedContext(PLAYER2_UID).firestore();
    const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();

    await assertSucceeds(
      hostDb.collection('room_codes').doc('OFF888').set({
        roomId: 'room_sync',
        hostUid: HOST_UID,
        publicRoom: false,
        createdAt: pastTs(),
      })
    );
    await assertSucceeds(
      hostDb.collection('rooms').doc('room_sync').set(validRoom(HOST_UID, 'OFF888', { publicRoom: false }))
    );
    await assertSucceeds(
      p2Db.collection('rooms').doc('room_sync').update({
        memberUids: [HOST_UID, PLAYER2_UID],
        updatedAt: pastTs(),
      })
    );

    // Members publish their own vehicle telemetry & read each other; outsider is blocked
    await assertSucceeds(
      hostDb.collection('rooms').doc('room_sync').collection('vehicle_states').doc(HOST_UID)
        .set(validVehicleState(HOST_UID))
    );
    await assertSucceeds(
      p2Db.collection('rooms').doc('room_sync').collection('vehicle_states').doc(HOST_UID).get()
    );
    await assertFails(
      outsiderDb.collection('rooms').doc('room_sync').collection('vehicle_states').doc(HOST_UID).get()
    );
    // Player 2 cannot spoof Host's vehicle state
    await assertFails(
      p2Db.collection('rooms').doc('room_sync').collection('vehicle_states').doc(HOST_UID)
        .set(validVehicleState(HOST_UID))
    );

    // Chat create + filtered list query succeeds for members; unfiltered list & outsider fail
    await assertSucceeds(
      p2Db.collection('rooms').doc('room_sync').collection('chat').doc('msg_1').set({
        senderUid: PLAYER2_UID,
        senderName: 'Driver 2',
        text: 'Follow me!',
        quickMessage: true,
        systemNotice: false,
        memberUids: [HOST_UID, PLAYER2_UID],
        createdAt: pastTs(),
      })
    );
    await assertSucceeds(
      hostDb.collection('rooms').doc('room_sync').collection('chat')
        .where('memberUids', 'array-contains', HOST_UID).get()
    );
    await assertFails(
      hostDb.collection('rooms').doc('room_sync').collection('chat').get()
    );
    await assertFails(
      outsiderDb.collection('rooms').doc('room_sync').collection('chat').doc('msg_1').get()
    );
    await assertFails(
      outsiderDb.collection('rooms').doc('room_sync').collection('chat')
        .where('memberUids', 'array-contains', HOST_UID).get()
    );
    const outsiderEmpty = await assertSucceeds(
      outsiderDb.collection('rooms').doc('room_sync').collection('chat')
        .where('memberUids', 'array-contains', OUTSIDER_UID).get()
    );
    if (outsiderEmpty.size !== 0) {
      throw new Error(`Expected 0 chat docs for outsider, got ${outsiderEmpty.size}`);
    }

    // Graceful host migration when host disconnects: Player 2 claims host & updates room_code
    await assertSucceeds(
      p2Db.collection('rooms').doc('room_sync').update({
        hostUid: PLAYER2_UID,
        memberUids: [PLAYER2_UID],
        updatedAt: pastTs(),
      })
    );
    await assertSucceeds(
      p2Db.collection('room_codes').doc('OFF888').update({
        hostUid: PLAYER2_UID,
      })
    );
  });
});
