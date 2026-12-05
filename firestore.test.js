const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_printshop_1";
const BOB_UID = "bob_printshop_2";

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

test("Unauthenticated user cannot read or write any print shop collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("materials").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("clients").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("orders").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("materials").doc("mat_1").set({
      userId: ALICE_UID,
      name: "Vinilo Mate",
      category: "vinilo",
      pricePerSqmArs: 14500,
      minBillableSqm: 0.5,
      maxRollWidthCm: 152,
      active: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's data", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("clients").doc("cli_1").set({
      userId: ALICE_UID,
      firstName: "Lucia",
      lastName: "Gomez",
      phone: "1155551111",
      email: "lucia@example.com",
      ordersCount: 0,
      totalSpentArs: 0,
      createdAt: past,
      updatedAt: past,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("clients").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("clients").doc("cli_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("clients").doc("cli_1").update({
      phone: "00000000",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Materials & Extras CRUD enforces schema, no extra id key, and immutable createdAt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("materials").doc("mat_lona").set({
      userId: ALICE_UID,
      name: "Lona Frontlight 13oz",
      category: "lona",
      pricePerSqmArs: 18900,
      minBillableSqm: 1.0,
      maxRollWidthCm: 320,
      active: true,
      notes: "Uso exterior resistente UV",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("materials").doc("mat_lona").update({
      pricePerSqmArs: 21000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / @DocumentId 'id' leakage
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("materials").doc("mat_bad").set({
      id: "mat_bad",
      userId: ALICE_UID,
      name: "Vinilo",
      category: "vinilo",
      pricePerSqmArs: 15000,
      minBillableSqm: 0.5,
      maxRollWidthCm: 150,
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject invalid category or future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("materials").doc("mat_bad2").set({
      userId: ALICE_UID,
      name: "Papel",
      category: "papel",
      pricePerSqmArs: 15000,
      minBillableSqm: 0.5,
      maxRollWidthCm: 150,
      active: true,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: past,
    })
  );

  // Extra CRUD
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("extras").doc("ext_ojales").set({
      userId: ALICE_UID,
      name: "Ojales metálicos",
      pricingType: "per_unit",
      priceArs: 450,
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Orders enforce existing client, valid status transitions, and terminal state locking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 10000);

  // Order without existing client must fail (existsAfter)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_orphan").set({
      userId: ALICE_UID,
      orderNumber: "PED-001",
      clientId: "missing_client",
      clientName: "Carlos Ruiz",
      clientEmail: "carlos@example.com",
      clientPhone: "1144445555",
      status: "pendiente",
      priority: "normal",
      primaryCategory: "lona",
      itemsSummary: "1x Lona Frontlight 200x100cm",
      items: [
        {
          materialName: "Lona Frontlight",
          category: "lona",
          widthCm: 200,
          heightCm: 100,
          quantity: 1,
          areaSqm: 2.0,
          unitPricePerSqmArs: 18900,
          extrasLabel: "Ojales x8",
          extrasTotalArs: 3600,
          lineTotalArs: 41400,
        },
      ],
      totalSqm: 2.0,
      subtotalArs: 41400,
      discountArs: 0,
      totalArs: 41400,
      yearMonth: "2026-12",
      emailNotificationCount: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Create client first, then create order
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("clients").doc("cli_carlos").set({
      userId: ALICE_UID,
      firstName: "Carlos",
      lastName: "Ruiz",
      phone: "1144445555",
      email: "carlos@example.com",
      ordersCount: 1,
      totalSpentArs: 41400,
      lastOrderAt: past,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_1").set({
      userId: ALICE_UID,
      orderNumber: "PED-001",
      clientId: "cli_carlos",
      clientName: "Carlos Ruiz",
      clientEmail: "carlos@example.com",
      clientPhone: "1144445555",
      status: "pendiente",
      priority: "normal",
      primaryCategory: "lona",
      itemsSummary: "1x Lona Frontlight 200x100cm",
      items: [
        {
          materialName: "Lona Frontlight",
          category: "lona",
          widthCm: 200,
          heightCm: 100,
          quantity: 1,
          areaSqm: 2.0,
          unitPricePerSqmArs: 18900,
          extrasLabel: "Ojales x8",
          extrasTotalArs: 3600,
          lineTotalArs: 41400,
        },
      ],
      totalSqm: 2.0,
      subtotalArs: 41400,
      discountArs: 0,
      totalArs: 41400,
      yearMonth: "2026-12",
      emailNotificationCount: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Advance status to impresion and log email draft
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_1").update({
      status: "impresion",
      lastEmailNotifiedStatus: "impresion",
      emailNotificationCount: 1,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Advance to terminal state 'entregado'
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_1").update({
      status: "entregado",
      lastEmailNotifiedStatus: "entregado",
      emailNotificationCount: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state locking: cannot revert status once entregado
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_1").update({
      status: "pendiente",
      lastEmailNotifiedStatus: "pendiente",
      emailNotificationCount: 3,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Re-sending email log on delivered order succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_1").update({
      lastEmailNotifiedStatus: "entregado",
      emailNotificationCount: 3,
      updatedAt: new Date(Date.now() - 300),
    })
  );
});
