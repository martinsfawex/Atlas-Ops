const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_ops_1";
const BOB_UID = "bob_ops_2";
const CAROL_UID = "carol_ops_3";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function sampleUserProfile(uid, ts) {
  return {
    userId: uid,
    callsign: "PilotAlpha",
    totalScore: 0,
    tagsCount: 0,
    merchFound: 0,
    unlockedMerchIds: ["neon_jacket"],
    equippedSkinId: "neon_jacket",
    equippedAccentHex: 0xFF38BDF8,
    createdAt: ts,
    updatedAt: ts,
  };
}

function sampleRoom(hostUid, code, ts, memberUids = [hostUid]) {
  return {
    hostUid,
    roomCode: code,
    mapId: "miami_bay",
    status: "LOBBY",
    openJoin: true,
    maxPlayers: 6,
    memberUids,
    createdAt: ts,
    updatedAt: ts,
  };
}

function samplePresence(uid, code, memberUids, ts) {
  return {
    playerUid: uid,
    roomCode: code,
    callsign: "PilotAlpha",
    x: 920.5,
    y: 1120.2,
    heading: 1.2,
    mode: "HELI",
    hp: 100,
    shield: 75,
    score: 200,
    accentHex: 0xFF38BDF8,
    emote: "",
    emoteSeq: 0,
    memberUids,
    updatedAt: ts,
  };
}

test("Unauthenticated users cannot access profiles or rooms", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("rooms").doc("MIA427").get());
  await assertFails(db.collection("rooms").doc("MIA427").set(sampleRoom(ALICE_UID, "MIA427", ts)));
});

test("User profile enforces strict owner isolation and rejects ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(sampleUserProfile(ALICE_UID, ts))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      totalScore: 450,
      tagsCount: 3,
      merchFound: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ totalScore: 9999 }));

  // Immutable createdAt cannot be mutated
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Shadow/ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      ...sampleUserProfile(BOB_UID, ts),
      isAdmin: true,
    })
  );

  // Future timestamp rejected
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set(
      sampleUserProfile(BOB_UID, new Date(Date.now() + 60000))
    )
  );
});

test("Rooms: create, join by code, filtered list, host start, and cross-room isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  // Alice creates room MIA427
  await assertSucceeds(
    aliceDb.collection("rooms").doc("MIA427").set(sampleRoom(ALICE_UID, "MIA427", ts))
  );

  // Invalid lowercase room code fails
  await assertFails(
    aliceDb.collection("rooms").doc("mia427").set(sampleRoom(ALICE_UID, "mia427", ts))
  );

  // Bob looks up room by exact code and joins
  await assertSucceeds(bobDb.collection("rooms").doc("MIA427").get());
  await assertSucceeds(
    bobDb.collection("rooms").doc("MIA427").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot hijack room status or mapId
  await assertFails(
    bobDb.collection("rooms").doc("MIA427").update({
      mapId: "tokyo_harbor",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Filtered list query matches memberUids rule; unfiltered fails
  await assertSucceeds(
    aliceDb.collection("rooms").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("rooms").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(carolDb.collection("rooms").get());

  // Host starts and ends room; ended room blocks further mutations
  await assertSucceeds(
    aliceDb.collection("rooms").doc("MIA427").update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 800),
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc("MIA427").update({
      status: "ENDED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    carolDb.collection("rooms").doc("MIA427").update({
      memberUids: [ALICE_UID, BOB_UID, CAROL_UID],
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Player presence and Merch drop claims obey membership and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc("TYO888").set(sampleRoom(ALICE_UID, "TYO888", ts))
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc("TYO888").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Alice writes her presence; Bob reads it via filtered query
  await assertSucceeds(
    aliceDb.collection("rooms").doc("TYO888").collection("players").doc(ALICE_UID).set(
      samplePresence(ALICE_UID, "TYO888", [ALICE_UID, BOB_UID], new Date(Date.now() - 1000))
    )
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc("TYO888").collection("players")
      .where("memberUids", "array-contains", BOB_UID).get()
  );

  // Bob cannot overwrite Alice's presence doc
  await assertFails(
    bobDb.collection("rooms").doc("TYO888").collection("players").doc(ALICE_UID).update({
      hp: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Carol (non-member) cannot create presence doc
  await assertFails(
    carolDb.collection("rooms").doc("TYO888").collection("players").doc(CAROL_UID).set(
      samplePresence(CAROL_UID, "TYO888", [CAROL_UID], new Date(Date.now() - 500))
    )
  );

  // Alice claims a Merch drop; immutable afterward
  await assertSucceeds(
    aliceDb.collection("rooms").doc("TYO888").collection("drops").doc("drop_1").set({
      roomCode: "TYO888",
      merchId: "tokyo_holo_pack",
      claimedByUid: ALICE_UID,
      claimedByCallsign: "PilotAlpha",
      memberUids: [ALICE_UID, BOB_UID],
      claimedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("TYO888").collection("drops").doc("drop_1").update({
      claimedByUid: BOB_UID,
    })
  );
  await assertFails(
    aliceDb.collection("rooms").doc("TYO888").collection("drops").doc("drop_1").delete()
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc("TYO888").collection("drops")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
});
