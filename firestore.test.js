const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_biz_001";
const BOB_UID = "bob_biz_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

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

test("Unauthenticated user cannot read or write any workspace collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      companyName: "Hack Corp",
      industry: "Retail",
      businessScale: "UMKM",
      currencyCode: "IDR",
      activeMode: "FULL",
      monthlyRevenueTarget: 100000000,
      monthlyProfitTarget: 25000000,
      darkMode: false,
      reducedMotion: false,
      demoDataActive: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("WorkspaceProfile create, partial update, shadow field rejection, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      companyName: "PT Nusantara Maju",
      industry: "Retail & Distribusi",
      businessScale: "MENENGAH",
      currencyCode: "IDR",
      activeMode: "FULL",
      monthlyRevenueTarget: 250000000,
      monthlyProfitTarget: 60000000,
      darkMode: false,
      reducedMotion: false,
      demoDataActive: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      activeMode: "UMKM",
      darkMode: true,
      updatedAt: pastDate(1000),
    })
  );

  // Reject ghost/shadow field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      companyName: "Future Corp",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      companyName: "Hijacked",
      updatedAt: pastDate(500),
    })
  );
});

test("Transactions CRUD, optional fields, negative amount rejection, and empty list query", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const txCol = aliceDb.collection("users").doc(ALICE_UID).collection("transactions");

  // Empty subcollection list must succeed
  await assertSucceeds(txCol.get());

  const created = pastDate(8000);
  await assertSucceeds(
    txCol.doc("tx_001").set({
      userId: ALICE_UID,
      title: "Penjualan Grosir Q1",
      type: "REVENUE",
      category: "Penjualan Produk",
      cashFlowCategory: "OPERATING",
      amount: 45000000,
      dateEpochMs: Date.now() - 86400000,
      productName: "Kopi Arabika 1kg",
      notes: "Pembayaran lunas transfer bank",
      settled: true,
      demoRecord: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update
  await assertSucceeds(
    txCol.doc("tx_001").update({
      amount: 48000000,
      updatedAt: pastDate(1000),
    })
  );

  // Reject negative amount
  await assertFails(
    txCol.doc("tx_bad").set({
      userId: ALICE_UID,
      title: "Bad Tx",
      type: "OPEX",
      category: "Operasional",
      cashFlowCategory: "OPERATING",
      amount: -5000,
      dateEpochMs: Date.now(),
      settled: true,
      demoRecord: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject extra @DocumentId 'id' field in payload
  await assertFails(
    txCol.doc("tx_id_trap").set({
      id: "tx_id_trap",
      userId: ALICE_UID,
      title: "With ID",
      type: "REVENUE",
      category: "Sales",
      cashFlowCategory: "OPERATING",
      amount: 100000,
      dateEpochMs: Date.now(),
      settled: true,
      demoRecord: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user list denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );

  // Owner delete allowed
  await assertSucceeds(txCol.doc("tx_001").delete());
});

test("ActionPlanItem enforces terminal state locking when SELESAI", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const planCol = aliceDb.collection("users").doc(ALICE_UID).collection("actionPlans");
  const created = pastDate(10000);

  await assertSucceeds(
    planCol.doc("plan_1").set({
      userId: ALICE_UID,
      title: "Negosiasi Ulang Supplier Kemasan",
      description: "Turunkan biaya HPP kemasan sebesar 12%",
      priority: "TINGGI",
      ownerName: "Budi Santoso",
      deadlineEpochMs: Date.now() + 86400000 * 14,
      estimatedCost: 2500000,
      successTarget: "HPP turun dari 62% ke 54%",
      status: "BERJALAN",
      progressPercent: 50,
      evaluationNotes: "Tahap negosiasi 3 vendor",
      baselineRevenue: 150000000,
      baselineMargin: 18.5,
      postRevenue: 150000000,
      postMargin: 18.5,
      sourceModule: "AI Consultant",
      demoRecord: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Transition to SELESAI allowed
  await assertSucceeds(
    planCol.doc("plan_1").update({
      status: "SELESAI",
      progressPercent: 100,
      updatedAt: pastDate(2000),
    })
  );

  // Post-completion evaluation update allowed
  await assertSucceeds(
    planCol.doc("plan_1").update({
      evaluationNotes: "Margin naik 5.2% pasca implementasi",
      postRevenue: 165000000,
      postMargin: 23.7,
      updatedAt: pastDate(1000),
    })
  );

  // Core title / status tampering after SELESAI must fail
  await assertFails(
    planCol.doc("plan_1").update({
      title: "Changed After Complete",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    planCol.doc("plan_1").update({
      status: "BERJALAN",
      updatedAt: pastDate(500),
    })
  );
});

test("Inventory, Documents, Analyses, ChatSessions, TeamMembers, and append-only ActivityLogs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("inventory").doc("inv_1").set({
      userId: ALICE_UID,
      name: "Kopi House Blend 500g",
      sku: "KHB-500",
      category: "Beverage",
      costPrice: 55000,
      sellingPrice: 95000,
      stockQty: 14,
      minStockAlert: 20,
      monthlyUnitsSold: 120,
      demoRecord: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_1").set({
      userId: ALICE_UID,
      fileName: "Laporan_Penjualan_2026.xlsx",
      fileFormat: "XLSX",
      fileSizeBytes: 42800,
      documentCategory: "Laporan Penjualan",
      sheetOrPageCount: 2,
      rowOrParagraphCount: 48,
      extractedPreview: "Sheet1 | Bulan | Pendapatan",
      qualitySummary: "Data lengkap, 0 baris kosong",
      anomalySummary: "Lonjakan biaya di bulan Juni (+28%)",
      executiveSummary: "Pendapatan tumbuh 14% YoY",
      analysisReport: "Laporan lengkap 11 bagian...",
      sourceCitations: "Sheet1!B2:D13",
      status: "COMPLETED",
      demoRecord: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("analyses").doc("an_1").set({
      userId: ALICE_UID,
      method: "SWOT",
      title: "Analisis SWOT Ekspansi Cabang",
      problemContext: "Evaluasi pembukaan cabang kedua",
      evidenceSummary: "Margin bersih 22%, kas tersedia Rp 320jt",
      fullAnalysis: "Strengths, Weaknesses, Opportunities, Threats...",
      recommendations: "Buka cabang satelit dengan model sewa fleksibel",
      limitations: "Belum mencakup survei lalu lintas lokasi",
      demoRecord: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chatSessions").doc("chat_1").set({
      userId: ALICE_UID,
      title: "Strategi Efisiensi Arus Kas",
      persona: "CFO Financial Advisor",
      attachedDocNames: ["Laporan_Penjualan_2026.xlsx"],
      messagesSummary: "User: Bagaimana perbaiki cash flow? AI: ...",
      saved: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("teamMembers").doc("tm_1").set({
      userId: ALICE_UID,
      name: "Siti Rahma",
      roleTitle: "Finance Manager",
      department: "Keuangan",
      accessLevel: "MANAGER",
      createdAt: created,
      updatedAt: created,
    })
  );

  const logRef = aliceDb.collection("users").doc(ALICE_UID).collection("activityLogs").doc("log_1");
  await assertSucceeds(
    logRef.set({
      userId: ALICE_UID,
      action: "Analisis Dokumen Selesai",
      module: "Document Intelligence",
      details: "Menganalisis Laporan_Penjualan_2026.xlsx",
      createdAt: created,
    })
  );

  // ActivityLogs must be append-only (no updates)
  await assertFails(logRef.update({ action: "Tampered" }));
});
