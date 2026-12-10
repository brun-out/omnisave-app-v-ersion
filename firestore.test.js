const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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

function buildUnprotectedCreatePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    authorUid: uid,
    title: "Architecture Brief",
    entryType: "MARKDOWN",
    content: "# Hello World\n\nShared from OmniSave.",
    tags: ["brief", "public"],
    passwordProtected: false,
    selfDestructMode: "NONE",
    published: true,
    viewConsumed: false,
    publishedAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user cannot list, create, or delete monographs", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("monographs").get());
  await assertFails(
    unauthDb.collection("monographs").doc("slug123456").set(buildUnprotectedCreatePayload(ALICE_UID))
  );
});

test("Author can create, update, query own list, and delete unprotected & encrypted monographs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const slug = "alpha98765";

  await assertSucceeds(
    aliceDb.collection("monographs").doc(slug).set(
      buildUnprotectedCreatePayload(ALICE_UID, { entryType: "NOTE" })
    )
  );

  // Unsupported entryType is rejected
  await assertFails(
    aliceDb.collection("monographs").doc("badtype123").set(
      buildUnprotectedCreatePayload(ALICE_UID, { entryType: "INVALID_TYPE" })
    )
  );

  // Scoped author list succeeds; unfiltered list fails
  await assertSucceeds(
    aliceDb.collection("monographs").where("authorUid", "==", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("monographs").get());

  // Author updates content & switches to password-protected AES-GCM payload
  await assertSucceeds(
    aliceDb.collection("monographs").doc(slug).update({
      title: "Protected Brief",
      entryType: "DOCUMENT",
      content: "",
      passwordProtected: true,
      encryptedPayload: "ZmFrZUNpcGhlcnRleHQ=",
      encryptionSalt: "ZmFrZVNhbHQxMjM0NTY=",
      encryptionIv: "ZmFrZUl2MTIzNA==",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable publishedAt cannot be mutated
  await assertFails(
    aliceDb.collection("monographs").doc(slug).update({
      publishedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(aliceDb.collection("monographs").doc(slug).delete());
});

test("Anyone with link can get active monograph, but expired or unpublished slugs are denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("monographs").doc("live123456").set(
      buildUnprotectedCreatePayload(ALICE_UID, {
        expiresAt: new Date(Date.now() + 3600_000),
        selfDestructMode: "ONE_HOUR",
      })
    );
    await db.collection("monographs").doc("exp1234567").set(
      buildUnprotectedCreatePayload(ALICE_UID, {
        expiresAt: new Date(Date.now() - 60_000),
        selfDestructMode: "ONE_HOUR",
      })
    );
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauthDb.collection("monographs").doc("live123456").get());
  await assertFails(unauthDb.collection("monographs").doc("exp1234567").get());
});

test("Another signed-in user cannot spoof, update, or delete author's monograph", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("monographs").doc("aliceonly1").set(buildUnprotectedCreatePayload(ALICE_UID))
  );

  await assertFails(
    bobDb.collection("monographs").doc("spoofed123").set(buildUnprotectedCreatePayload(ALICE_UID))
  );
  await assertFails(
    bobDb.collection("monographs").doc("aliceonly1").update({
      title: "Tampered",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("monographs").doc("aliceonly1").delete());
});

test("AFTER_VIEW monograph permits single burn consumption and denies tampering or repeat reads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const slug = "burnonce99";

  await assertSucceeds(
    aliceDb.collection("monographs").doc(slug).set(
      buildUnprotectedCreatePayload(ALICE_UID, {
        selfDestructMode: "AFTER_VIEW",
      })
    )
  );

  await assertSucceeds(unauthDb.collection("monographs").doc(slug).get());

  // Reader cannot modify content during burn update
  await assertFails(
    unauthDb.collection("monographs").doc(slug).update({
      viewConsumed: true,
      title: "Tampered",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reader marks viewConsumed = true
  await assertSucceeds(
    unauthDb.collection("monographs").doc(slug).update({
      viewConsumed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Subsequent anonymous get is rejected
  await assertFails(unauthDb.collection("monographs").doc(slug).get());
});

test("Signed-in user can check non-existent valid slug before creating monograph, unauthenticated user cannot", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertSucceeds(aliceDb.collection("monographs").doc("brandnew99").get());
  await assertFails(unauthDb.collection("monographs").doc("brandnew99").get());
});
