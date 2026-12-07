const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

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

test("Unauthenticated user: cannot read or write user profile", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set({
    userId: ALICE_UID,
    displayName: "Alice",
    email: "alice@example.com",
    createdAt: new Date(),
    updatedAt: new Date()
  }));
});

test("Owner: Alice can create and update her user profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userRef = aliceDb.collection("users").doc(ALICE_UID);

  // Initial creation
  await assertSucceeds(
    userRef.set({
      userId: ALICE_UID,
      displayName: "Alice Tester",
      email: "alice@example.com",
      createdAt: new Date(),
      updatedAt: new Date()
    })
  );

  await assertSucceeds(userRef.get());

  // Subsequent update
  await assertSucceeds(
    userRef.update({
      displayName: "Alice Updated",
      updatedAt: new Date()
    })
  );

  // Set with merge (as done in Android app)
  await assertSucceeds(
    userRef.set({
      userId: ALICE_UID,
      displayName: "Alice Set Merge",
      email: "alice@example.com",
      updatedAt: new Date()
    }, { merge: true })
  );
});

test("Cross-user: Bob cannot write to Alice's profile", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Hacker Bob",
      email: "bob@example.com",
      createdAt: new Date(),
      updatedAt: new Date()
    })
  );
});

test("Unauthenticated user: cannot read messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("messages").get());
});

test("Cross-user: Bob cannot read Alice's messages", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(ALICE_UID).collection("messages").doc("msg1").set({
      id: "msg1",
      threadAddress: "+8801700112233",
      senderAddress: "Me",
      recipientAddress: "+8801700112233",
      body: "Secret SMS",
      isIncoming: false,
      category: "PERSONAL",
      createdAt: new Date(),
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg1").get());
});

test("Owner: Alice can create and read her own message", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const docRef = aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg1");

  await assertSucceeds(
    docRef.set({
      id: "msg1",
      threadAddress: "+8801700112233",
      senderAddress: "Me",
      recipientAddress: "+8801700112233",
      body: "Hello from Alice",
      isIncoming: false,
      category: "PERSONAL",
      createdAt: new Date(),
    })
  );

  await assertSucceeds(docRef.get());
});

test("Owner: Schema rejection on invalid category", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const docRef = aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_bad");

  await assertFails(
    docRef.set({
      id: "msg_bad",
      threadAddress: "+8801700112233",
      senderAddress: "Me",
      recipientAddress: "+8801700112233",
      body: "Bad category",
      isIncoming: false,
      category: "INVALID_CAT",
      createdAt: new Date(),
    })
  );
});

test("Pairing session: paired device and web can write and list real-time session messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const sessionRef = unauthDb.collection("pairing_sessions").doc("pulse_pair_test123");

  await assertSucceeds(
    sessionRef.set({
      sessionId: "pulse_pair_test123",
      status: "CONNECTED",
      deviceName: "Pixel 9",
      userId: "mobile_device_1234",
      createdAt: new Date(),
    })
  );

  const msgRef = sessionRef.collection("messages").doc("sms_1001_ab12");
  await assertSucceeds(
    msgRef.set({
      id: "sms_1001_ab12",
      threadAddress: "bKash",
      senderAddress: "bKash",
      recipientAddress: "Me",
      body: "Your OTP is 492817",
      isIncoming: true,
      category: "OTP",
      createdAt: new Date(),
    })
  );

  await assertSucceeds(sessionRef.collection("messages").get());

  // Invalid category or mismatched id should fail
  await assertFails(
    sessionRef.collection("messages").doc("bad_msg").set({
      id: "wrong_id",
      threadAddress: "bKash",
      senderAddress: "bKash",
      recipientAddress: "Me",
      body: "Test",
      isIncoming: true,
      category: "OTP",
      createdAt: new Date(),
    })
  );
});

test("Pairing session: web can enqueue outgoing SMS request and phone can mark SENT", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const reqRef = unauthDb.collection("pairing_sessions").doc("pulse_pair_test123").collection("outgoing_requests").doc("req_101");

  await assertSucceeds(
    reqRef.set({
      id: "req_101",
      recipient: "+8801711223344",
      body: "Hello from Web!",
      status: "PENDING",
      createdAt: new Date(),
    })
  );

  await assertSucceeds(reqRef.update({ status: "SENT" }));
});

test("Pairing session: mobile and web can write and list real-time mirrored notifications", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const notifCol = unauthDb.collection("pairing_sessions").doc("pulse_pair_test123").collection("notifications");

  await assertSucceeds(
    notifCol.doc("mobnotif_1001_ab12").set({
      id: "mobnotif_1001_ab12",
      title: "WhatsApp • Rahim",
      body: "ভাই, মিটিং কখন?",
      appName: "WhatsApp",
      packageName: "com.whatsapp",
      sourceDevice: "MOBILE",
      category: "APP",
      isTest: false,
      createdAt: new Date(),
    })
  );

  await assertSucceeds(
    notifCol.doc("webnotif_1002_cd34").set({
      id: "webnotif_1002_cd34",
      title: "Web Test Ping",
      body: "Simultaneous browser -> mobile notification",
      appName: "Pulse Web",
      packageName: "web.pulse.companion",
      sourceDevice: "WEB",
      category: "TEST",
      isTest: true,
      createdAt: new Date(),
    })
  );

  await assertSucceeds(notifCol.get());

  // Invalid sourceDevice must fail
  await assertFails(
    notifCol.doc("bad_notif_1").set({
      id: "bad_notif_1",
      title: "Bad Source",
      body: "Should reject",
      appName: "Unknown",
      packageName: "com.unknown",
      sourceDevice: "SERVER",
      category: "TEST",
      isTest: true,
      createdAt: new Date(),
    })
  );
});

test("Pairing session: web can issue camera commands and mobile can stream live camera frames", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const camDocRef = unauthDb.collection("pairing_sessions").doc("pulse_pair_test123").collection("camera").doc("live");

  await assertSucceeds(
    camDocRef.set({
      id: "live",
      command: "START_BACK",
      commandSeq: 1,
      status: "STARTING",
      updatedAt: new Date(),
    }, { merge: true })
  );

  await assertSucceeds(
    camDocRef.set({
      status: "ACTIVE",
      lens: "BACK",
      torchOn: false,
      frameBase64: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      frameSeq: 1,
      width: 480,
      height: 640,
      deviceName: "Pixel 9",
      updatedAt: new Date(),
    }, { merge: true })
  );

  await assertSucceeds(camDocRef.get());

  // Invalid command should be rejected
  await assertFails(
    camDocRef.set({
      command: "HACK_DEVICE",
      updatedAt: new Date(),
    }, { merge: true })
  );
});

test("Pairing session: mobile can sync call logs and web can list/delete call history", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const callCol = unauthDb.collection("pairing_sessions").doc("pulse_pair_test123").collection("call_logs");

  await assertSucceeds(
    callCol.doc("call_1700000_ab12").set({
      id: "call_1700000_ab12",
      number: "+8801711223344",
      contactName: "Karim Vai",
      callType: "INCOMING",
      durationSec: 135,
      simLabel: "SIM 1",
      createdAt: new Date(),
    })
  );

  await assertSucceeds(callCol.get());

  // Invalid callType should fail
  await assertFails(
    callCol.doc("call_bad_1").set({
      id: "call_bad_1",
      number: "+8801711223344",
      callType: "INVALID_TYPE",
      durationSec: 10,
      createdAt: new Date(),
    })
  );
});

test("Pairing session: web can issue microphone commands and mobile can stream live audio chunks", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const micDocRef = unauthDb.collection("pairing_sessions").doc("pulse_pair_test123").collection("microphone").doc("live");

  await assertSucceeds(
    micDocRef.set({
      id: "live",
      command: "START",
      commandSeq: 1,
      status: "STARTING",
      updatedAt: new Date(),
    }, { merge: true })
  );

  await assertSucceeds(
    micDocRef.set({
      status: "ACTIVE",
      audioBase64: "AAAAAQACAA==",
      chunkSeq: 1,
      sampleRate: 16000,
      audioLevel: 42,
      deviceName: "Pixel 9",
      updatedAt: new Date(),
    }, { merge: true })
  );

  await assertSucceeds(micDocRef.get());

  // Invalid command should fail
  await assertFails(
    micDocRef.set({
      command: "WIRE_TAP",
      updatedAt: new Date(),
    }, { merge: true })
  );
});

test("Pairing session: mobile can upload call recording mapped with number & GPS location, and web can list/delete", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const recCol = unauthDb.collection("pairing_sessions").doc("pulse_pair_test123").collection("call_recordings");

  await assertSucceeds(
    recCol.doc("rec_1700000_ab12").set({
      id: "rec_1700000_ab12",
      phoneNumber: "+8801711223344",
      contactName: "Rahim Telecom",
      callType: "INCOMING",
      durationSec: 42,
      audioBase64: "data:audio/mp4;base64,AAAAIGZ0eXBpc29t",
      mimeType: "audio/mp4",
      latitude: 23.8103,
      longitude: 90.4125,
      locationLabel: "Gulshan, Dhaka",
      deviceName: "Pixel 9",
      createdAt: new Date(),
    })
  );

  await assertSucceeds(recCol.get());

  // Invalid coordinates (> 90 latitude) should fail
  await assertFails(
    recCol.doc("rec_bad_loc").set({
      id: "rec_bad_loc",
      phoneNumber: "+8801711223344",
      callType: "OUTGOING",
      durationSec: 12,
      audioBase64: "data:audio/mp4;base64,AAAAIGZ0eXBpc29t",
      mimeType: "audio/mp4",
      latitude: 120.5,
      longitude: 90.4125,
      createdAt: new Date(),
    })
  );
});

test("Pairing session: web can issue call_recorder commands with targetNumber", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const recStateRef = unauthDb.collection("pairing_sessions").doc("pulse_pair_test123").collection("call_recorder").doc("live");

  await assertSucceeds(
    recStateRef.set({
      id: "live",
      command: "START",
      commandSeq: 1,
      targetNumber: "+8801811002233",
      status: "STARTING",
      updatedAt: new Date(),
    }, { merge: true })
  );

  await assertSucceeds(recStateRef.get());
});

test("Pairing session: device presence supports live location coordinates and rejects invalid latitude", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const devRef = unauthDb.collection("pairing_sessions").doc("pulse_pair_instant_one_shot").collection("devices").doc("dev_abc123");

  await assertSucceeds(
    devRef.set({
      deviceId: "dev_abc123",
      deviceName: "Samsung Galaxy S24",
      sessionId: "pulse_pair_dev_abc123",
      platform: "ANDROID",
      batteryLevel: 85,
      isCharging: false,
      isOnline: true,
      appVersion: "1.0.5",
      latitude: 23.8103,
      longitude: 90.4125,
      locationLabel: "Dhaka, Bangladesh",
      locationEnabled: true,
      locationAccuracyM: 32.5,
      updatedAt: new Date(),
    }, { merge: true })
  );

  await assertSucceeds(devRef.get());

  // Web requesting fresh location ping
  await assertSucceeds(
    devRef.set({
      deviceId: "dev_abc123",
      deviceName: "Samsung Galaxy S24",
      sessionId: "pulse_pair_dev_abc123",
      locationRequestSeq: 1700000123,
      updatedAt: new Date(),
    }, { merge: true })
  );

  // Invalid latitude (> 90) must be rejected
  await assertFails(
    devRef.set({
      deviceId: "dev_abc123",
      deviceName: "Samsung Galaxy S24",
      sessionId: "pulse_pair_dev_abc123",
      latitude: 123.45,
      longitude: 90.4125,
      updatedAt: new Date(),
    }, { merge: true })
  );
});

test("Pairing session: remote file manager live listing & transfer docs work cleanly", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const fmCol = unauthDb.collection("pairing_sessions").doc("pulse_pair_test123").collection("file_manager");

  await assertSucceeds(
    fmCol.doc("live").set({
      id: "live",
      command: "LIST_ROOTS",
      commandSeq: 1700000200,
      status: "READY",
      hasFolderAccess: true,
      currentRootId: "app_files",
      currentRootName: "App Files",
      currentPath: "",
      rootsJson: "[]",
      breadcrumbsJson: "[]",
      entriesJson: "[]",
      totalFolders: 1,
      totalFiles: 3,
      totalBytes: 2048,
      deviceName: "Samsung Galaxy S24",
      updatedAt: new Date(),
    }, { merge: true })
  );

  await assertSucceeds(
    fmCol.doc("transfer").set({
      id: "transfer",
      command: "FETCH_FILE",
      commandSeq: 1700000201,
      direction: "PHONE_TO_WEB",
      targetRootId: "app_files",
      targetFileId: "sample.txt",
      fileName: "sample.txt",
      mimeType: "text/plain",
      sizeBytes: 12,
      base64Data: "SGVsbG8gd29ybGQ=",
      transferSeq: 1700000201,
      status: "READY",
      isPreviewImage: false,
      deviceName: "Samsung Galaxy S24",
      updatedAt: new Date(),
    }, { merge: true })
  );

  await assertSucceeds(fmCol.doc("live").get());
  await assertSucceeds(fmCol.doc("transfer").get());

  // Invalid command should fail
  await assertFails(
    fmCol.doc("live").set({
      id: "live",
      command: "EXEC_SHELL",
      commandSeq: 1700000202,
      updatedAt: new Date(),
    }, { merge: true })
  );
});

test("Pairing session: remote device apps listing and control commands work cleanly", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const appsDoc = unauthDb.collection("pairing_sessions").doc("pulse_pair_test123").collection("apps").doc("live");

  await assertSucceeds(
    appsDoc.set({
      id: "live",
      command: "REFRESH_APPS",
      commandSeq: 1700000300,
      status: "READY",
      appsJson: "[]",
      lockedPackagesJson: "[]",
      totalApps: 24,
      userAppsCount: 18,
      systemAppsCount: 6,
      lockedCount: 1,
      deviceName: "Samsung Galaxy S24",
      updatedAt: new Date(),
    }, { merge: true })
  );

  await assertSucceeds(
    appsDoc.set({
      id: "live",
      command: "LAUNCH_APP",
      commandSeq: 1700000301,
      targetPackage: "com.whatsapp",
      status: "LOADING",
      updatedAt: new Date(),
    }, { merge: true })
  );

  await assertSucceeds(appsDoc.get());

  // Disallowed command must fail
  await assertFails(
    appsDoc.set({
      id: "live",
      command: "SILENT_WIPE",
      commandSeq: 1700000302,
      updatedAt: new Date(),
    }, { merge: true })
  );
});

test("Pairing session: live screen monitor state and frame sync work under rules", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const screenDoc = unauthDb.collection("pairing_sessions").doc("pulse_pair_test123").collection("screen_monitor").doc("live");

  await assertSucceeds(
    screenDoc.set({
      id: "live",
      command: "START",
      commandSeq: 1700000400,
      status: "STARTING",
      quality: "SD",
      updatedAt: new Date(),
    }, { merge: true })
  );

  await assertSucceeds(
    screenDoc.set({
      id: "live",
      status: "ACTIVE",
      permissionGranted: true,
      quality: "HD",
      frameBase64: "data:image/jpeg;base64,dGVzdA==",
      frameSeq: 1,
      width: 540,
      height: 1170,
      deviceName: "OPPO CPH2387",
      updatedAt: new Date(),
    }, { merge: true })
  );

  await assertSucceeds(screenDoc.get());

  // Invalid quality or status must fail
  await assertFails(
    screenDoc.set({
      id: "live",
      status: "HACKED",
      updatedAt: new Date(),
    }, { merge: true })
  );
});

test("Pairing session: remote screen control gestures and accessibility status work under rules", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ctrlDoc = unauthDb.collection("pairing_sessions").doc("pulse_pair_test123").collection("screen_control").doc("live");

  await assertSucceeds(
    ctrlDoc.set({
      id: "live",
      action: "TAP",
      actionSeq: 1700000500,
      xNorm: 0.5,
      yNorm: 0.72,
      durationMs: 55,
      status: "EXECUTING",
      updatedAt: new Date(),
    }, { merge: true })
  );

  await assertSucceeds(
    ctrlDoc.set({
      id: "live",
      controlEnabled: true,
      screenWidth: 1080,
      screenHeight: 2400,
      status: "OK",
      lastExecutedSeq: 1700000500,
      lastActionResult: "ট্যাপ সম্পন্ন (540, 1728)",
      deviceName: "OPPO CPH2387",
      updatedAt: new Date(),
    }, { merge: true })
  );

  // Out-of-range coordinates must fail
  await assertFails(
    ctrlDoc.set({
      id: "live",
      action: "TAP",
      xNorm: 1.5,
      yNorm: 0.5,
      updatedAt: new Date(),
    }, { merge: true })
  );
});

test("Pairing session: WebRTC offer/answer SDP and ICE candidate signaling pass rules", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const rtcDoc = unauthDb.collection("pairing_sessions").doc("pulse_pair_test123").collection("webrtc").doc("camera");

  await assertSucceeds(
    rtcDoc.set({
      id: "camera",
      channel: "camera",
      command: "START_OFFER",
      commandSeq: 1700000600,
      lens: "BACK",
      withAudio: true,
      status: "OFFERING",
      offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\ns=-\r\n",
      offerSeq: 1700000600,
      iceState: "checking",
      deviceName: "OPPO CPH2387",
      updatedAt: new Date(),
    }, { merge: true })
  );

  await assertSucceeds(
    rtcDoc.set({
      id: "camera",
      status: "CONNECTED",
      answerSdp: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\ns=-\r\n",
      answerSeq: 1700000600,
      iceState: "connected",
      updatedAt: new Date(),
    }, { merge: true })
  );

  const iceRef = rtcDoc.collection("ice_candidates").doc("ice_mob_1");
  await assertSucceeds(
    iceRef.set({
      id: "ice_mob_1",
      sender: "MOBILE",
      channel: "camera",
      offerSeq: 1700000600,
      candidate: "candidate:1 1 UDP 2122252543 192.168.1.2 54321 typ host",
      sdpMid: "0",
      sdpMLineIndex: 0,
      createdAt: new Date(),
    })
  );

  // Disallowed channel name must fail
  await assertFails(
    unauthDb.collection("pairing_sessions").doc("pulse_pair_test123").collection("webrtc").doc("invalid_channel").set({
      id: "camera",
      updatedAt: new Date(),
    })
  );
});



