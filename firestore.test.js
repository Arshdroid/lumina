const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_photographer_1";
const BOB_UID = "bob_visitor_2";
const CHARLIE_UID = "charlie_stranger_3";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("events").where("visibility", "==", "public").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("event_invites").doc("LUM-1024").get());
});

test("User profile isolation and partial update bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Rivera",
      email: "alice@studio.dev",
      role: "photographer",
      biometricConsentGranted: true,
      autoDeleteSelfie: true,
      defaultThreshold: 70,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user read/write must fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: now })
  );

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultThreshold: 80,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject out-of-range threshold or ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultThreshold: 10,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Event creation, visibility queries, invite code lookup, and photo indexing", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  const eventId = "evt_wedding_01";
  const privateEventId = "evt_private_02";

  // Create public event
  await assertSucceeds(
    aliceDb.collection("events").doc(eventId).set({
      organizerId: ALICE_UID,
      organizerName: "Alice Rivera",
      title: "Twilight Garden Wedding",
      description: "Evening ceremony and reception.",
      eventDate: "Dec 12, 2026",
      location: "Napa Valley",
      eventCode: "LUM-2026",
      visibility: "public",
      coverKey: "img_event_wedding",
      albums: ["Ceremony", "Reception"],
      photoCount: 1,
      facesDetectedCount: 4,
      matchRequestsCount: 0,
      allowDownloads: true,
      allowedUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Create invite lookup
  await assertSucceeds(
    aliceDb.collection("event_invites").doc("LUM-2026").set({
      eventId,
      organizerId: ALICE_UID,
      eventTitle: "Twilight Garden Wedding",
      visibility: "public",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Create private event
  await assertSucceeds(
    aliceDb.collection("events").doc(privateEventId).set({
      organizerId: ALICE_UID,
      organizerName: "Alice Rivera",
      title: "Private Studio Shoot",
      eventDate: "Dec 12, 2026",
      eventCode: "PRIV-99",
      visibility: "private",
      albums: ["Portraits"],
      photoCount: 0,
      facesDetectedCount: 0,
      matchRequestsCount: 0,
      allowDownloads: false,
      allowedUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Add photo to public event
  await assertSucceeds(
    aliceDb.collection("events").doc(eventId).collection("photos").doc("photo_01").set({
      eventId,
      organizerId: ALICE_UID,
      visibility: "public",
      allowedUids: [ALICE_UID],
      albumName: "Reception",
      caption: "Champagne toast under string lights",
      drawableKey: "img_event_wedding",
      processingStatus: "indexed",
      faceCount: 4,
      aiSceneTags: ["wedding", "toast", "lights"],
      aiFaceSummary: "Four guests smiling and raising champagne glasses.",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can list public events and public photos with aligned queries
  await assertSucceeds(bobDb.collection("events").where("visibility", "==", "public").get());
  await assertSucceeds(
    bobDb.collection("events").doc(eventId).collection("photos").where("visibility", "==", "public").get()
  );

  // Bob cannot run unfiltered query or read Alice's private event
  await assertFails(bobDb.collection("events").get());
  await assertFails(bobDb.collection("events").doc(privateEventId).get());

  // Bob cannot list event_invites (only exact get allowed)
  await assertFails(bobDb.collection("event_invites").get());
  await assertSucceeds(bobDb.collection("event_invites").doc("LUM-2026").get());

  // Bob can join/unlock the public event and increment matchRequestsCount
  await assertSucceeds(
    bobDb.collection("events").doc(eventId).update({
      allowedUids: [ALICE_UID, BOB_UID],
      matchRequestsCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot edit event title or delete Alice's photo
  await assertFails(
    bobDb.collection("events").doc(eventId).update({
      title: "Hijacked Title",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("events").doc(eventId).collection("photos").doc("photo_01").delete()
  );
});

test("Visitor scan_results and recent_events are strictly user-isolated", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("scan_results").doc("match_1").set({
      userId: BOB_UID,
      eventId: "evt_wedding_01",
      eventTitle: "Twilight Garden Wedding",
      photoId: "photo_01",
      albumName: "Reception",
      drawableKey: "img_event_wedding",
      confidence: 92,
      matchReason: "Strong match on facial structure and smile.",
      favorited: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("recent_events").doc("evt_wedding_01").set({
      userId: BOB_UID,
      eventId: "evt_wedding_01",
      eventTitle: "Twilight Garden Wedding",
      eventCode: "LUM-2026",
      eventDate: "Dec 12, 2026",
      coverKey: "img_event_wedding",
      matchedCount: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(charlieDb.collection("users").doc(BOB_UID).collection("scan_results").get());
  await assertFails(charlieDb.collection("users").doc(BOB_UID).collection("recent_events").get());
});

test("Same-batch seeding of event, invite, and initial photo succeeds and handles missing lookups", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  // Exact pattern used in LuminaRepository.seedSampleGalleriesIfEmpty
  const batch = aliceDb.batch();
  const eventRef = aliceDb.collection("events").doc("evt_seed_wedding");
  const inviteRef = aliceDb.collection("event_invites").doc("LUM-2026");
  const photoRef = eventRef.collection("photos").doc("seed_photo_1");

  batch.set(eventRef, {
    organizerId: ALICE_UID,
    organizerName: "Alice Rivera",
    title: "Twilight Garden Wedding",
    description: "Evening vows.",
    eventDate: "Dec 12, 2026",
    location: "Napa",
    eventCode: "LUM-2026",
    visibility: "public",
    coverKey: "img_event_wedding",
    albums: ["Ceremony", "Reception"],
    photoCount: 1,
    facesDetectedCount: 6,
    matchRequestsCount: 0,
    allowDownloads: true,
    allowedUids: [ALICE_UID],
    createdAt: now,
    updatedAt: now,
  });
  batch.set(inviteRef, {
    eventId: "evt_seed_wedding",
    organizerId: ALICE_UID,
    eventTitle: "Twilight Garden Wedding",
    visibility: "public",
    createdAt: now,
    updatedAt: now,
  });
  batch.set(photoRef, {
    eventId: "evt_seed_wedding",
    organizerId: ALICE_UID,
    visibility: "public",
    allowedUids: [ALICE_UID],
    albumName: "Ceremony",
    caption: "Champagne toast",
    drawableKey: "img_event_wedding",
    processingStatus: "indexed",
    faceCount: 6,
    aiSceneTags: ["wedding", "toast"],
    aiFaceSummary: "Six guests smiling.",
    createdAt: now,
    updatedAt: now,
  });

  await assertSucceeds(batch.commit());

  // Missing invite or event lookup returns !exists cleanly instead of PERMISSION_DENIED
  const missingInviteSnap = await assertSucceeds(
    bobDb.collection("event_invites").doc("NOPE-999").get()
  );
  if (missingInviteSnap.exists) {
    throw new Error("Expected missing invite to not exist");
  }
  const missingEventSnap = await assertSucceeds(
    bobDb.collection("events").doc("evt_does_not_exist").get()
  );
  if (missingEventSnap.exists) {
    throw new Error("Expected missing event to not exist");
  }

  // Repeat scan updates existing scan_results doc + joins allowedUids safely
  const scanDocRef = bobDb.collection("users").doc(BOB_UID).collection("scan_results").doc("evt_seed_wedding_seed_photo_1");
  await assertSucceeds(
    scanDocRef.set({
      userId: BOB_UID,
      eventId: "evt_seed_wedding",
      eventTitle: "Twilight Garden Wedding",
      photoId: "seed_photo_1",
      albumName: "Ceremony",
      drawableKey: "img_event_wedding",
      confidence: 84,
      matchReason: "Initial match",
      favorited: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    scanDocRef.update({
      confidence: 91,
      matchReason: "Stronger lighting match on second scan",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Invite-only gallery unlock via code grants access to pre-uploaded photos", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 3000);
  const eventId = "evt_invite_only_1";

  await assertSucceeds(
    aliceDb.collection("events").doc(eventId).set({
      organizerId: ALICE_UID,
      organizerName: "Alice Rivera",
      title: "Secret Rooftop Party",
      eventDate: "Dec 20, 2026",
      eventCode: "INV-7777",
      visibility: "invite_only",
      coverKey: "img_event_gala",
      albums: ["Highlights"],
      photoCount: 1,
      facesDetectedCount: 2,
      matchRequestsCount: 0,
      allowDownloads: true,
      allowedUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("event_invites").doc("INV-7777").set({
      eventId,
      organizerId: ALICE_UID,
      eventTitle: "Secret Rooftop Party",
      visibility: "invite_only",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Photo uploaded BEFORE Bob joins (only ALICE_UID in photo.allowedUids)
  await assertSucceeds(
    aliceDb.collection("events").doc(eventId).collection("photos").doc("p_before_join").set({
      eventId,
      organizerId: ALICE_UID,
      visibility: "invite_only",
      allowedUids: [ALICE_UID],
      albumName: "Highlights",
      processingStatus: "indexed",
      faceCount: 2,
      aiSceneTags: ["party"],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Charlie (not joined) cannot list photos in invite_only gallery
  await assertFails(
    charlieDb.collection("events").doc(eventId).collection("photos").where("eventId", "==", eventId).get()
  );

  // Bob looks up INV-7777 and unlocks by adding himself to event.allowedUids
  await assertSucceeds(bobDb.collection("event_invites").doc("INV-7777").get());
  await assertSucceeds(
    bobDb.collection("events").doc(eventId).update({
      allowedUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Now Bob CAN list all photos in the gallery, even though p_before_join was uploaded before Bob joined
  const snap = await assertSucceeds(
    bobDb.collection("events").doc(eventId).collection("photos").where("eventId", "==", eventId).get()
  );
  if (snap.size !== 1) {
    throw new Error(`Expected 1 photo for joined guest, got ${snap.size}`);
  }
});


