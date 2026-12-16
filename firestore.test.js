const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_omni_123";
const BOB_UID = "bob_omni_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

let testEnv;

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

test("Unauthenticated user: denied all reads and writes across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Unauthorized",
      activeComboId: "combo-free-waterfall",
      compressionEnabled: true,
      simulate429: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("providers").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("combos").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("telemetryLogs").get()
  );
});

test("UserProfile: owner create/get/update succeeds; enumeration, immutable mutation, extra keys, and cross-user access fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const profileRef = aliceDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(
    profileRef.set({
      userId: ALICE_UID,
      displayName: "Alice Operator",
      email: "alice@example.com",
      activeComboId: "combo-free-waterfall",
      compressionEnabled: true,
      simulate429: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(profileRef.get());

  // Valid partial update
  await assertSucceeds(
    profileRef.update({
      activeComboId: "combo-auto-smart",
      simulate429: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable userId / createdAt change blocked
  await assertFails(
    profileRef.update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    profileRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Unexpected field injection blocked
  await assertFails(
    profileRef.update({
      role: "admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Top-level listing blocked (no user enumeration)
  await assertFails(aliceDb.collection("users").get());

  // Cross-user access blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Providers subcollection: owner CRUD succeeds; invalid enum/latency and cross-user access fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const provRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("providers")
    .doc("gemini");

  await assertSucceeds(
    provRef.set({
      userId: ALICE_UID,
      providerId: "gemini",
      name: "Google Gemini",
      category: "FREE_TIER",
      description: "Free 1M context window",
      configured: true,
      keyMask: "AIza••••9x2Q",
      circuitState: "CLOSED",
      latencyMs: 178,
      freeTokensQuota: "60M tok/mo",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("providers").get()
  );

  await assertSucceeds(
    provRef.update({
      circuitState: "OPEN",
      latencyMs: 245,
      rpmLimit: 120,
      tpmLimit: 1000000,
      dailyTokenCap: 15000000,
      burstThresholdPercent: 80,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Out-of-bounds rate-limit thresholds rejected
  await assertFails(
    provRef.update({
      rpmLimit: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    provRef.update({
      burstThresholdPercent: 150,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid circuitState rejected
  await assertFails(
    provRef.update({
      circuitState: "CRASHED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Out-of-bounds latency rejected
  await assertFails(
    provRef.update({
      latencyMs: -5,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user access rejected
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("providers").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("providers").doc("gemini").delete()
  );
});

test("Combos subcollection: owner CRUD succeeds; empty targets and cross-user access fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const comboRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("combos")
    .doc("combo-free-waterfall");

  await assertSucceeds(
    comboRef.set({
      userId: ALICE_UID,
      name: "Free Tier Waterfall",
      description: "Zero-cost priority failover",
      strategy: "PRIORITY",
      targets: [
        { providerId: "gemini", providerName: "Google Gemini", modelId: "gemini-2.5-flash", priority: 1 },
        { providerId: "groq", providerName: "Groq LPU", modelId: "llama-3.3-70b-versatile", priority: 2 },
      ],
      retryCount: 3,
      timeoutMs: 15000,
      defaultCombo: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("combos").get()
  );

  // Empty targets list rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("combos")
      .doc("combo-invalid")
      .set({
        userId: ALICE_UID,
        name: "Invalid",
        description: "Empty targets",
        strategy: "AUTO",
        targets: [],
        retryCount: 1,
        timeoutMs: 5000,
        defaultCombo: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Cross-user read rejected
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("combos").get()
  );
});

test("TelemetryLogs subcollection: owner append/orderBy query/delete succeeds; updates, future timestamps, and cross-user reads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 3000);

  const logsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("telemetryLogs");

  const logRef = logsCol.doc("log_001");
  await assertSucceeds(
    logRef.set({
      userId: ALICE_UID,
      endpoint: "/v1/chat/completions",
      model: "gemini-2.5-flash",
      provider: "Google Gemini",
      strategy: "Priority Fallback",
      statusCode: 200,
      latencyMs: 148,
      promptTokens: 64,
      completionTokens: 210,
      savedTokens: 512,
      circuitBreaker: "CLOSED",
      fallbackTriggered: false,
      clientAgent: "OmniRoute-Android/1.0",
      createdAt: created,
    })
  );

  // Exact query mirrored from Android & Web repositories
  await assertSucceeds(logsCol.orderBy("createdAt", "desc").limit(50).get());

  // Append-only: updates rejected
  await assertFails(logRef.update({ statusCode: 500 }));

  // Forged future timestamp rejected
  await assertFails(
    logsCol.doc("log_future").set({
      userId: ALICE_UID,
      endpoint: "/v1/chat/completions",
      model: "gemini-2.5-flash",
      provider: "Google Gemini",
      strategy: "Priority Fallback",
      statusCode: 200,
      latencyMs: 120,
      promptTokens: 32,
      completionTokens: 96,
      savedTokens: 128,
      circuitBreaker: "CLOSED",
      fallbackTriggered: false,
      clientAgent: "OmniRoute-Web/1.0",
      createdAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user read rejected
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("telemetryLogs").get()
  );

  // Owner delete allowed
  await assertSucceeds(logRef.delete());
});
