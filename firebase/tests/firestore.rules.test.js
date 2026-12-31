const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require('@firebase/rules-unit-testing');
const {
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  getDocs,
} = require('firebase/firestore');

const PROJECT_ID = 'demo-findit';
const RULES_PATH = path.resolve(__dirname, '..', 'firestore.rules');

let testEnv;

function validReportData(ownerId, overrides = {}) {
  return {
    cloudId: 'report_1',
    title: 'Silver MacBook Air',
    description: '13-inch laptop left near the library study tables.',
    category: 'ELECTRONICS',
    kind: 'LOST',
    status: 'OPEN',
    location: 'Central Library',
    eventDateEpochMillis: 1700000000000,
    identifyingCharacteristics: 'Mountain sticker on lid',
    cloudImagePath: null,
    reward: '$25',
    ownerId,
    reportedAtEpochMillis: 1700000001000,
    updatedAtEpochMillis: 1700000001000,
    isDeleted: false,
    ...overrides,
  };
}

function validRecoveryRequestData(requesterId, reporterId, itemCloudId, overrides = {}) {
  return {
    cloudId: 'req_1',
    itemCloudId,
    requesterId,
    reporterId,
    participants: [requesterId, reporterId],
    message: 'I lost this laptop on the 2nd floor near the windows.',
    privateVerificationDetails: 'Serial ends in 94K and blue mountain sticker.',
    additionalNote: 'Available after 2pm',
    status: 'PENDING',
    reporterConfirmedRecovery: false,
    requesterAcknowledgedRecovery: false,
    createdAtEpochMillis: 1700000002000,
    updatedAtEpochMillis: 1700000002000,
    ...overrides,
  };
}

test.before(async () => {
  const rawHost = process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8080';
  const [host, portStr] = rawHost.split(':');
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: fs.readFileSync(RULES_PATH, 'utf8'),
      host,
      port: Number(portStr),
    },
  });
});

test.after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

test.beforeEach(async () => {
  await testEnv.clearFirestore();
});

// ---------------------------------------------------------------------------
// REPORTS - ALLOWED
// ---------------------------------------------------------------------------

test('Reports [ALLOWED] 1: Authenticated user creates a report with their own UID', async () => {
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  await assertSucceeds(setDoc(doc(aliceDb, 'reports', 'report_1'), validReportData('uid_alice')));
});

test('Reports [ALLOWED] 2: Owner reads their own report', async () => {
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  await assertSucceeds(setDoc(doc(aliceDb, 'reports', 'report_1'), validReportData('uid_alice')));
  const snap = await assertSucceeds(getDoc(doc(aliceDb, 'reports', 'report_1')));
  assert.equal(snap.exists(), true);
});

test('Reports [ALLOWED] 3: Another authenticated user reads a report', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'reports', 'report_1'), validReportData('uid_alice'));
  });
  const bobDb = testEnv.authenticatedContext('uid_bob').firestore();
  const snap = await assertSucceeds(getDoc(doc(bobDb, 'reports', 'report_1')));
  assert.equal(snap.exists(), true);
});

test('Reports [ALLOWED] 4: Owner updates permitted report fields', async () => {
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  const ref = doc(aliceDb, 'reports', 'report_1');
  await assertSucceeds(setDoc(ref, validReportData('uid_alice')));
  await assertSucceeds(
    updateDoc(ref, {
      title: 'Silver MacBook Air M2',
      location: 'Central Library 2nd Floor',
      status: 'RESOLVED',
      updatedAtEpochMillis: 1700000009000,
    }),
  );
});

test('Reports [ALLOWED] 5: Owner deletes their own report', async () => {
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  const ref = doc(aliceDb, 'reports', 'report_1');
  await assertSucceeds(setDoc(ref, validReportData('uid_alice')));
  await assertSucceeds(deleteDoc(ref));
});

// ---------------------------------------------------------------------------
// REPORTS - DENIED
// ---------------------------------------------------------------------------

test('Reports [DENIED] 6: User creates a report with another user ownerId', async () => {
  const malloryDb = testEnv.authenticatedContext('uid_mallory').firestore();
  await assertFails(setDoc(doc(malloryDb, 'reports', 'spoof_1'), validReportData('uid_alice', { cloudId: 'spoof_1' })));
});

test('Reports [DENIED] 7: User changes their report ownerId to another UID', async () => {
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  const ref = doc(aliceDb, 'reports', 'report_1');
  await assertSucceeds(setDoc(ref, validReportData('uid_alice')));
  await assertFails(updateDoc(ref, { ownerId: 'uid_bob' }));
});

test('Reports [DENIED] 8: User edits another user report', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'reports', 'report_alice'), validReportData('uid_alice', { cloudId: 'report_alice' }));
  });
  const malloryDb = testEnv.authenticatedContext('uid_mallory').firestore();
  await assertFails(updateDoc(doc(malloryDb, 'reports', 'report_alice'), { title: 'Hijacked Title' }));
});

test('Reports [DENIED] 9: User deletes another user report', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'reports', 'report_alice'), validReportData('uid_alice', { cloudId: 'report_alice' }));
  });
  const malloryDb = testEnv.authenticatedContext('uid_mallory').firestore();
  await assertFails(deleteDoc(doc(malloryDb, 'reports', 'report_alice')));
});

test('Reports [DENIED] 10: Unauthenticated user cannot read, create, update, or delete reports', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'reports', 'report_alice'), validReportData('uid_alice', { cloudId: 'report_alice' }));
  });
  const anonDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(getDoc(doc(anonDb, 'reports', 'report_alice')));
  await assertFails(setDoc(doc(anonDb, 'reports', 'anon_r'), validReportData('uid_anon', { cloudId: 'anon_r' })));
  await assertFails(updateDoc(doc(anonDb, 'reports', 'report_alice'), { status: 'RESOLVED' }));
  await assertFails(deleteDoc(doc(anonDb, 'reports', 'report_alice')));
});

test('Reports [DENIED] 11: User writes invalid report status or kind', async () => {
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  await assertFails(setDoc(doc(aliceDb, 'reports', 'bad_kind'), validReportData('uid_alice', { cloudId: 'bad_kind', kind: 'STOLEN' })));
  await assertFails(setDoc(doc(aliceDb, 'reports', 'bad_status'), validReportData('uid_alice', { cloudId: 'bad_status', status: 'ARCHIVED' })));
  await assertSucceeds(setDoc(doc(aliceDb, 'reports', 'valid_r'), validReportData('uid_alice', { cloudId: 'valid_r' })));
  await assertFails(updateDoc(doc(aliceDb, 'reports', 'valid_r'), { status: 'DELETED' }));
});

test('Reports [DENIED] 12: User attempts to mutate immutable kind/reportedAtEpochMillis or set invalid title', async () => {
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  const ref = doc(aliceDb, 'reports', 'valid_r');
  await assertSucceeds(setDoc(ref, validReportData('uid_alice', { cloudId: 'valid_r' })));
  await assertFails(updateDoc(ref, { kind: 'FOUND' }));
  await assertFails(updateDoc(ref, { reportedAtEpochMillis: 123456789 }));
  await assertFails(updateDoc(ref, { title: 'ab' }));
});

// ---------------------------------------------------------------------------
// RECOVERY REQUESTS - ALLOWED
// ---------------------------------------------------------------------------

test('RecoveryRequests [ALLOWED] 13: Requester creates valid request for an OPEN report and both participants read it', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'reports', 'found_item'), validReportData('uid_bob', { cloudId: 'found_item', kind: 'FOUND' }));
  });
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  const bobDb = testEnv.authenticatedContext('uid_bob').firestore();
  await assertSucceeds(setDoc(doc(aliceDb, 'recovery_requests', 'req_1'), validRecoveryRequestData('uid_alice', 'uid_bob', 'found_item')));
  assert.equal((await assertSucceeds(getDoc(doc(aliceDb, 'recovery_requests', 'req_1')))).exists(), true);
  assert.equal((await assertSucceeds(getDoc(doc(bobDb, 'recovery_requests', 'req_1')))).exists(), true);
});

test('RecoveryRequests [ALLOWED] 14: Reporter approves and rejects a pending request', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'reports', 'found_item'), validReportData('uid_bob', { cloudId: 'found_item', kind: 'FOUND' }));
    await setDoc(doc(db, 'recovery_requests', 'req_app'), validRecoveryRequestData('uid_alice', 'uid_bob', 'found_item', { cloudId: 'req_app' }));
    await setDoc(doc(db, 'recovery_requests', 'req_rej'), validRecoveryRequestData('uid_alice', 'uid_bob', 'found_item', { cloudId: 'req_rej' }));
  });
  const bobDb = testEnv.authenticatedContext('uid_bob').firestore();
  await assertSucceeds(updateDoc(doc(bobDb, 'recovery_requests', 'req_app'), { status: 'APPROVED', updatedAtEpochMillis: 1700000010000 }));
  await assertSucceeds(updateDoc(doc(bobDb, 'recovery_requests', 'req_rej'), { status: 'REJECTED', updatedAtEpochMillis: 1700000010000 }));
});

test('RecoveryRequests [ALLOWED] 15: Reporter confirms handover, requester acknowledges, both complete recovery', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'reports', 'found_item'), validReportData('uid_bob', { cloudId: 'found_item', kind: 'FOUND' }));
    await setDoc(doc(db, 'recovery_requests', 'req_1'), validRecoveryRequestData('uid_alice', 'uid_bob', 'found_item', { status: 'APPROVED' }));
    await setDoc(doc(db, 'recovery_requests', 'req_2'), validRecoveryRequestData('uid_alice', 'uid_bob', 'found_item', { cloudId: 'req_2', status: 'APPROVED' }));
  });
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  const bobDb = testEnv.authenticatedContext('uid_bob').firestore();

  // Order A: Reporter first, requester second -> COMPLETED
  await assertSucceeds(updateDoc(doc(bobDb, 'recovery_requests', 'req_1'), { reporterConfirmedRecovery: true }));
  await assertSucceeds(updateDoc(doc(aliceDb, 'recovery_requests', 'req_1'), { requesterAcknowledgedRecovery: true, status: 'COMPLETED' }));

  // Order B: Requester first, reporter second -> COMPLETED
  await assertSucceeds(updateDoc(doc(aliceDb, 'recovery_requests', 'req_2'), { requesterAcknowledgedRecovery: true }));
  await assertSucceeds(updateDoc(doc(bobDb, 'recovery_requests', 'req_2'), { reporterConfirmedRecovery: true, status: 'COMPLETED' }));
});

// ---------------------------------------------------------------------------
// RECOVERY REQUESTS - DENIED
// ---------------------------------------------------------------------------

test('RecoveryRequests [DENIED] 16: Requester targets missing, resolved, or deleted report', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'reports', 'resolved_item'), validReportData('uid_bob', { cloudId: 'resolved_item', kind: 'FOUND', status: 'RESOLVED' }));
    await setDoc(doc(db, 'reports', 'deleted_item'), validReportData('uid_bob', { cloudId: 'deleted_item', kind: 'FOUND', isDeleted: true }));
  });
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  await assertFails(setDoc(doc(aliceDb, 'recovery_requests', 'bad_missing'), validRecoveryRequestData('uid_alice', 'uid_bob', 'missing_item')));
  await assertFails(setDoc(doc(aliceDb, 'recovery_requests', 'bad_resolved'), validRecoveryRequestData('uid_alice', 'uid_bob', 'resolved_item')));
  await assertFails(setDoc(doc(aliceDb, 'recovery_requests', 'bad_deleted'), validRecoveryRequestData('uid_alice', 'uid_bob', 'deleted_item')));
});

test('RecoveryRequests [DENIED] 17: Requester impersonates reporter or spoofs requesterId', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'reports', 'open_item'), validReportData('uid_bob', { cloudId: 'open_item', kind: 'FOUND' }));
  });
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  const bobDb = testEnv.authenticatedContext('uid_bob').firestore();
  const malloryDb = testEnv.authenticatedContext('uid_mallory').firestore();
  await assertFails(setDoc(doc(bobDb, 'recovery_requests', 'self_req'), validRecoveryRequestData('uid_bob', 'uid_bob', 'open_item')));
  await assertFails(setDoc(doc(aliceDb, 'recovery_requests', 'wrong_rep'), validRecoveryRequestData('uid_alice', 'uid_mallory', 'open_item')));
  await assertFails(setDoc(doc(malloryDb, 'recovery_requests', 'spoof_req'), validRecoveryRequestData('uid_alice', 'uid_bob', 'open_item')));
});

test('RecoveryRequests [DENIED] 18: Nonparticipant cannot read or modify recovery request', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'reports', 'open_item'), validReportData('uid_bob', { cloudId: 'open_item', kind: 'FOUND' }));
    await setDoc(doc(db, 'recovery_requests', 'req_1'), validRecoveryRequestData('uid_alice', 'uid_bob', 'open_item'));
  });
  const malloryDb = testEnv.authenticatedContext('uid_mallory').firestore();
  await assertFails(getDoc(doc(malloryDb, 'recovery_requests', 'req_1')));
  await assertFails(updateDoc(doc(malloryDb, 'recovery_requests', 'req_1'), { status: 'APPROVED' }));
});

test('RecoveryRequests [DENIED] 19: Requester cannot approve or reject their own request', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'reports', 'open_item'), validReportData('uid_bob', { cloudId: 'open_item', kind: 'FOUND' }));
    await setDoc(doc(db, 'recovery_requests', 'req_1'), validRecoveryRequestData('uid_alice', 'uid_bob', 'open_item'));
  });
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  await assertFails(updateDoc(doc(aliceDb, 'recovery_requests', 'req_1'), { status: 'APPROVED' }));
  await assertFails(updateDoc(doc(aliceDb, 'recovery_requests', 'req_1'), { status: 'REJECTED' }));
});

test('RecoveryRequests [DENIED] 20: Wrong party cannot flip confirmation flags or tamper with verification details', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'reports', 'open_item'), validReportData('uid_bob', { cloudId: 'open_item', kind: 'FOUND' }));
    await setDoc(doc(db, 'recovery_requests', 'req_1'), validRecoveryRequestData('uid_alice', 'uid_bob', 'open_item', { status: 'APPROVED' }));
  });
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  const bobDb = testEnv.authenticatedContext('uid_bob').firestore();
  await assertFails(updateDoc(doc(aliceDb, 'recovery_requests', 'req_1'), { reporterConfirmedRecovery: true }));
  await assertFails(updateDoc(doc(bobDb, 'recovery_requests', 'req_1'), { requesterAcknowledgedRecovery: true }));
  await assertFails(updateDoc(doc(aliceDb, 'recovery_requests', 'req_1'), { privateVerificationDetails: 'Tampered', requesterAcknowledgedRecovery: true }));
});

test('RecoveryRequests [DENIED] 21: Request cannot become COMPLETED without both confirmations or move backward / delete', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'reports', 'open_item'), validReportData('uid_bob', { cloudId: 'open_item', kind: 'FOUND' }));
    await setDoc(doc(db, 'recovery_requests', 'req_pend'), validRecoveryRequestData('uid_alice', 'uid_bob', 'open_item', { cloudId: 'req_pend' }));
    await setDoc(doc(db, 'recovery_requests', 'req_app'), validRecoveryRequestData('uid_alice', 'uid_bob', 'open_item', { cloudId: 'req_app', status: 'APPROVED' }));
    await setDoc(doc(db, 'recovery_requests', 'req_done'), validRecoveryRequestData('uid_alice', 'uid_bob', 'open_item', { cloudId: 'req_done', status: 'COMPLETED', reporterConfirmedRecovery: true, requesterAcknowledgedRecovery: true }));
  });
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  const bobDb = testEnv.authenticatedContext('uid_bob').firestore();

  await assertFails(updateDoc(doc(bobDb, 'recovery_requests', 'req_pend'), { status: 'COMPLETED', reporterConfirmedRecovery: true, requesterAcknowledgedRecovery: true }));
  await assertFails(updateDoc(doc(bobDb, 'recovery_requests', 'req_app'), { reporterConfirmedRecovery: true, status: 'COMPLETED' }));
  await assertFails(updateDoc(doc(bobDb, 'recovery_requests', 'req_done'), { status: 'APPROVED' }));
  await assertFails(deleteDoc(doc(bobDb, 'recovery_requests', 'req_done')));
  await assertFails(deleteDoc(doc(aliceDb, 'recovery_requests', 'req_done')));
});

// ---------------------------------------------------------------------------
// NOTIFICATIONS
// ---------------------------------------------------------------------------

test('Notifications [ALLOWED] 22: Recovery participant delivers linked alert; recipient reads and marks read', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'reports', 'item_bob'), validReportData('uid_bob', { cloudId: 'item_bob', kind: 'FOUND' }));
    await setDoc(doc(db, 'recovery_requests', 'req_ab'), validRecoveryRequestData('uid_alice', 'uid_bob', 'item_bob', { cloudId: 'req_ab' }));
  });
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  const bobDb = testEnv.authenticatedContext('uid_bob').firestore();

  await assertSucceeds(
    setDoc(doc(aliceDb, 'users', 'uid_bob', 'notifications', 'notif_1'), {
      cloudId: 'notif_1',
      recipientId: 'uid_bob',
      relatedReportCloudId: 'item_bob',
      relatedRequestCloudId: 'req_ab',
      type: 'NEW_RECOVERY_REQUEST',
      title: 'New recovery request',
      message: 'Alice submitted a claim for your found item.',
      isUnread: true,
      createdAtEpochMillis: 1700000005000,
    }),
  );
  // Reporter notifies active requester when report status changes
  await assertSucceeds(
    setDoc(doc(bobDb, 'users', 'uid_alice', 'notifications', 'notif_status_ab'), {
      cloudId: 'notif_status_ab',
      recipientId: 'uid_alice',
      relatedReportCloudId: 'item_bob',
      relatedRequestCloudId: 'req_ab',
      type: 'REPORT_STATUS_CHANGED',
      title: 'Report resolved',
      message: '"Black Leather Wallet" was marked as Resolved by its reporter.',
      isUnread: true,
      createdAtEpochMillis: 1700000005500,
    }),
  );
  // User stores their own locally computed POTENTIAL_MATCH alert
  await assertSucceeds(
    setDoc(doc(aliceDb, 'users', 'uid_alice', 'notifications', 'notif_match_self'), {
      cloudId: 'notif_match_self',
      recipientId: 'uid_alice',
      relatedReportCloudId: 'item_bob',
      type: 'POTENTIAL_MATCH',
      title: 'High match found',
      message: 'A matching report was found.',
      isUnread: true,
      createdAtEpochMillis: 1700000005600,
    }),
  );
  const snap = await assertSucceeds(getDocs(collection(bobDb, 'users', 'uid_bob', 'notifications')));
  assert.equal(snap.size, 1);
  await assertSucceeds(updateDoc(doc(bobDb, 'users', 'uid_bob', 'notifications', 'notif_1'), { isUnread: false }));
});

test('Notifications [DENIED] 23: Cross-user read, update, delete, recipientId mismatch, and pre-read injection', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'reports', 'item_bob'), validReportData('uid_bob', { cloudId: 'item_bob', kind: 'FOUND' }));
    await setDoc(doc(db, 'recovery_requests', 'req_ab'), validRecoveryRequestData('uid_alice', 'uid_bob', 'item_bob', { cloudId: 'req_ab' }));
    await setDoc(doc(db, 'users', 'uid_bob', 'notifications', 'existing_n'), {
      cloudId: 'existing_n',
      recipientId: 'uid_bob',
      type: 'NEW_RECOVERY_REQUEST',
      title: 'Existing',
      message: 'Private notification',
      isUnread: true,
      createdAtEpochMillis: 1700000005000,
    });
  });

  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  const bobDb = testEnv.authenticatedContext('uid_bob').firestore();
  const malloryDb = testEnv.authenticatedContext('uid_mallory').firestore();

  await assertFails(getDoc(doc(malloryDb, 'users', 'uid_bob', 'notifications', 'existing_n')));
  await assertFails(getDocs(collection(malloryDb, 'users', 'uid_bob', 'notifications')));
  await assertFails(updateDoc(doc(malloryDb, 'users', 'uid_bob', 'notifications', 'existing_n'), { isUnread: false }));
  await assertFails(deleteDoc(doc(malloryDb, 'users', 'uid_bob', 'notifications', 'existing_n')));

  await assertFails(
    setDoc(doc(malloryDb, 'users', 'uid_bob', 'notifications', 'bad_rec'), {
      recipientId: 'uid_alice',
      relatedRequestCloudId: 'req_ab',
      type: 'NEW_RECOVERY_REQUEST',
      title: 'Spoof',
      message: 'Recipient mismatch',
      isUnread: true,
      createdAtEpochMillis: 1700000006000,
    }),
  );

  await assertFails(
    setDoc(doc(aliceDb, 'users', 'uid_bob', 'notifications', 'preread'), {
      recipientId: 'uid_bob',
      relatedRequestCloudId: 'req_ab',
      type: 'NEW_RECOVERY_REQUEST',
      title: 'Silent',
      message: 'Pre-marked read',
      isUnread: false,
      createdAtEpochMillis: 1700000006000,
    }),
  );

  // Owner cannot tamper with immutable recipientId/type on update
  await assertFails(updateDoc(doc(bobDb, 'users', 'uid_bob', 'notifications', 'existing_n'), { recipientId: 'uid_alice' }));
  await assertFails(updateDoc(doc(bobDb, 'users', 'uid_bob', 'notifications', 'existing_n'), { type: 'ITEM_RECOVERED' }));
});

test('Notifications [DENIED] 24: Bogus report/request link and non-participant recovery request link', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'reports', 'item_bob'), validReportData('uid_bob', { cloudId: 'item_bob', kind: 'FOUND' }));
    await setDoc(doc(db, 'recovery_requests', 'req_ab'), validRecoveryRequestData('uid_alice', 'uid_bob', 'item_bob', { cloudId: 'req_ab' }));
  });
  const malloryDb = testEnv.authenticatedContext('uid_mallory').firestore();

  await assertFails(
    setDoc(doc(malloryDb, 'users', 'uid_bob', 'notifications', 'fake_report'), {
      recipientId: 'uid_bob',
      relatedReportCloudId: 'nonexistent_report',
      type: 'POTENTIAL_MATCH',
      title: 'Fake Match',
      message: 'Nonexistent report link',
      isUnread: true,
      createdAtEpochMillis: 1700000006000,
    }),
  );

  await assertFails(
    setDoc(doc(malloryDb, 'users', 'uid_bob', 'notifications', 'non_part'), {
      recipientId: 'uid_bob',
      relatedRequestCloudId: 'req_ab',
      type: 'REQUEST_APPROVED',
      title: 'Forged Approval',
      message: 'Mallory is not a participant',
      isUnread: true,
      createdAtEpochMillis: 1700000006000,
    }),
  );
});

test('Notifications [DENIED] 25: Forged cross-user POTENTIAL_MATCH injection (via victim report or recovery request) is denied', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'reports', 'victim_public_report'), validReportData('uid_victim', { cloudId: 'victim_public_report' }));
    await setDoc(doc(db, 'reports', 'item_bob'), validReportData('uid_bob', { cloudId: 'item_bob', kind: 'FOUND' }));
    await setDoc(doc(db, 'recovery_requests', 'req_ab'), validRecoveryRequestData('uid_alice', 'uid_bob', 'item_bob', { cloudId: 'req_ab' }));
  });
  const malloryDb = testEnv.authenticatedContext('uid_mallory').firestore();
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();

  // Direct injection pointing at victim's public report is denied
  await assertFails(
    setDoc(doc(malloryDb, 'users', 'uid_victim', 'notifications', 'probe_match_spam'), {
      recipientId: 'uid_victim',
      relatedReportCloudId: 'victim_public_report',
      type: 'POTENTIAL_MATCH',
      title: 'Forged Match Alert',
      message: 'Injected by unrelated user pointing at victim public report',
      isUnread: true,
      createdAtEpochMillis: 1700000007000,
    }),
  );

  // Even a participant in a shared recovery request cannot inject cross-user POTENTIAL_MATCH
  await assertFails(
    setDoc(doc(aliceDb, 'users', 'uid_bob', 'notifications', 'probe_match_via_req'), {
      recipientId: 'uid_bob',
      relatedReportCloudId: 'item_bob',
      relatedRequestCloudId: 'req_ab',
      type: 'POTENTIAL_MATCH',
      title: 'Smuggled Match Alert',
      message: 'Attempted cross-user POTENTIAL_MATCH via recovery request link',
      isUnread: true,
      createdAtEpochMillis: 1700000007500,
    }),
  );
});

test('Notifications [DENIED] 26: Forged REPORT_STATUS_CHANGED injection (attacker report, requester-to-reporter, or mismatched report) is denied', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'reports', 'mallory_own_report'), validReportData('uid_mallory', { cloudId: 'mallory_own_report' }));
    await setDoc(doc(db, 'reports', 'item_bob'), validReportData('uid_bob', { cloudId: 'item_bob', kind: 'FOUND' }));
    await setDoc(doc(db, 'reports', 'other_bob_report'), validReportData('uid_bob', { cloudId: 'other_bob_report', kind: 'LOST' }));
    await setDoc(doc(db, 'recovery_requests', 'req_ab'), validRecoveryRequestData('uid_alice', 'uid_bob', 'item_bob', { cloudId: 'req_ab' }));
  });
  const malloryDb = testEnv.authenticatedContext('uid_mallory').firestore();
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  const bobDb = testEnv.authenticatedContext('uid_bob').firestore();

  // Attacker cannot spam unrelated victim using attacker's own report
  await assertFails(
    setDoc(doc(malloryDb, 'users', 'uid_victim', 'notifications', 'probe_status_spam'), {
      recipientId: 'uid_victim',
      relatedReportCloudId: 'mallory_own_report',
      type: 'REPORT_STATUS_CHANGED',
      title: 'Forged Status Alert',
      message: 'Victim never submitted a recovery request on this report',
      isUnread: true,
      createdAtEpochMillis: 1700000008000,
    }),
  );

  // Requester cannot spoof REPORT_STATUS_CHANGED into reporter's inbox
  await assertFails(
    setDoc(doc(aliceDb, 'users', 'uid_bob', 'notifications', 'probe_req_to_rep_status'), {
      recipientId: 'uid_bob',
      relatedReportCloudId: 'item_bob',
      relatedRequestCloudId: 'req_ab',
      type: 'REPORT_STATUS_CHANGED',
      title: 'Forged Status Alert',
      message: 'Requester cannot notify reporter of report status change',
      isUnread: true,
      createdAtEpochMillis: 1700000008100,
    }),
  );

  // Reporter cannot attach an unrelated relatedReportCloudId to a valid recovery request
  await assertFails(
    setDoc(doc(bobDb, 'users', 'uid_alice', 'notifications', 'probe_mismatched_report_status'), {
      recipientId: 'uid_alice',
      relatedReportCloudId: 'other_bob_report',
      relatedRequestCloudId: 'req_ab',
      type: 'REPORT_STATUS_CHANGED',
      title: 'Mismatched Report Status',
      message: 'Mismatched report link',
      isUnread: true,
      createdAtEpochMillis: 1700000008200,
    }),
  );
});

// ---------------------------------------------------------------------------
// USER PREFERENCES & DEVICES
// ---------------------------------------------------------------------------

test('UserPreferences & Devices [ALLOWED] 27: User reads and updates own Match Alerts, device tokens, and match dismissals', async () => {
  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  await assertSucceeds(
    setDoc(doc(aliceDb, 'users', 'uid_alice'), {
      uid: 'uid_alice',
      fullName: 'Alice Walker',
      email: 'alice@univ.edu',
      matchAlertsEnabled: true,
      createdAtEpochMillis: 1700000000000,
      updatedAtEpochMillis: 1700000000000,
    }),
  );
  await assertSucceeds(updateDoc(doc(aliceDb, 'users', 'uid_alice'), { matchAlertsEnabled: false }));
  assert.equal((await assertSucceeds(getDoc(doc(aliceDb, 'users', 'uid_alice')))).data().matchAlertsEnabled, false);

  await assertSucceeds(
    setDoc(doc(aliceDb, 'users', 'uid_alice', 'devices', 'dev_1'), {
      token: 'fcm_token_alice_1',
      platform: 'android',
      updatedAtEpochMillis: 1700000001000,
    }),
  );
  await assertSucceeds(
    setDoc(doc(aliceDb, 'users', 'uid_alice', 'match_preferences', 'r1_r2'), {
      pairKey: 'r1_r2',
      dismissed: true,
      updatedAtEpochMillis: 1700000002000,
    }),
  );
  await assertSucceeds(deleteDoc(doc(aliceDb, 'users', 'uid_alice', 'devices', 'dev_1')));
});

test('UserPreferences & Devices [DENIED] 28: Other user cannot read or modify preferences, device tokens, or match dismissals', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'users', 'uid_alice'), { uid: 'uid_alice', matchAlertsEnabled: true });
    await setDoc(doc(db, 'users', 'uid_alice', 'devices', 'dev_1'), { token: 'tok_1', platform: 'android' });
  });
  const malloryDb = testEnv.authenticatedContext('uid_mallory').firestore();
  await assertFails(getDoc(doc(malloryDb, 'users', 'uid_alice')));
  await assertFails(updateDoc(doc(malloryDb, 'users', 'uid_alice'), { matchAlertsEnabled: false }));
  await assertFails(getDoc(doc(malloryDb, 'users', 'uid_alice', 'devices', 'dev_1')));
  await assertFails(setDoc(doc(malloryDb, 'users', 'uid_alice', 'devices', 'dev_2'), { token: 'hijack', platform: 'android' }));
  await assertFails(deleteDoc(doc(malloryDb, 'users', 'uid_alice', 'devices', 'dev_1')));
  await assertFails(setDoc(doc(malloryDb, 'users', 'uid_alice', 'match_preferences', 'r3_r4'), { dismissed: true }));
});

test('Notifications [ALLOWED] 29: Valid role and status combinations for recovery notifications and self-notifications', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'reports', 'item_bob'), validReportData('uid_bob', { cloudId: 'item_bob', kind: 'FOUND' }));
    await setDoc(
      doc(db, 'recovery_requests', 'req_approved'),
      validRecoveryRequestData('uid_alice', 'uid_bob', 'item_bob', { cloudId: 'req_approved', status: 'APPROVED' }),
    );
    await setDoc(
      doc(db, 'recovery_requests', 'req_rejected'),
      validRecoveryRequestData('uid_alice', 'uid_bob', 'item_bob', { cloudId: 'req_rejected', status: 'REJECTED' }),
    );
    await setDoc(
      doc(db, 'recovery_requests', 'req_handover_rep'),
      validRecoveryRequestData('uid_alice', 'uid_bob', 'item_bob', {
        cloudId: 'req_handover_rep',
        status: 'APPROVED',
        reporterConfirmedRecovery: true,
        requesterAcknowledgedRecovery: false,
      }),
    );
    await setDoc(
      doc(db, 'recovery_requests', 'req_handover_req'),
      validRecoveryRequestData('uid_alice', 'uid_bob', 'item_bob', {
        cloudId: 'req_handover_req',
        status: 'APPROVED',
        reporterConfirmedRecovery: false,
        requesterAcknowledgedRecovery: true,
      }),
    );
    await setDoc(
      doc(db, 'recovery_requests', 'req_completed'),
      validRecoveryRequestData('uid_alice', 'uid_bob', 'item_bob', {
        cloudId: 'req_completed',
        status: 'COMPLETED',
        reporterConfirmedRecovery: true,
        requesterAcknowledgedRecovery: true,
      }),
    );
  });

  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  const bobDb = testEnv.authenticatedContext('uid_bob').firestore();

  const notif = (id, recipientId, relatedRequestCloudId, type) => ({
    cloudId: id,
    recipientId,
    relatedReportCloudId: 'item_bob',
    relatedRequestCloudId,
    type,
    title: `Notification ${type}`,
    message: `Valid ${type} update`,
    isUnread: true,
    createdAtEpochMillis: 1700000010000,
  });

  await assertSucceeds(setDoc(doc(bobDb, 'users', 'uid_alice', 'notifications', 'ok_approved'), notif('ok_approved', 'uid_alice', 'req_approved', 'REQUEST_APPROVED')));
  await assertSucceeds(setDoc(doc(bobDb, 'users', 'uid_alice', 'notifications', 'ok_rejected'), notif('ok_rejected', 'uid_alice', 'req_rejected', 'REQUEST_REJECTED')));
  await assertSucceeds(setDoc(doc(bobDb, 'users', 'uid_alice', 'notifications', 'ok_handover_rep'), notif('ok_handover_rep', 'uid_alice', 'req_handover_rep', 'HANDOVER_CONFIRMED')));
  await assertSucceeds(setDoc(doc(aliceDb, 'users', 'uid_bob', 'notifications', 'ok_handover_req'), notif('ok_handover_req', 'uid_bob', 'req_handover_req', 'HANDOVER_CONFIRMED')));
  await assertSucceeds(setDoc(doc(aliceDb, 'users', 'uid_bob', 'notifications', 'ok_recovered_cross'), notif('ok_recovered_cross', 'uid_bob', 'req_completed', 'ITEM_RECOVERED')));
  await assertSucceeds(setDoc(doc(aliceDb, 'users', 'uid_alice', 'notifications', 'ok_recovered_self'), notif('ok_recovered_self', 'uid_alice', 'req_completed', 'ITEM_RECOVERED')));
});

test('Notifications [DENIED] 30: Wrong actor, mismatched status, unrelated user, and missing recovery request', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'reports', 'item_bob'), validReportData('uid_bob', { cloudId: 'item_bob', kind: 'FOUND' }));
    await setDoc(
      doc(db, 'recovery_requests', 'req_pending'),
      validRecoveryRequestData('uid_alice', 'uid_bob', 'item_bob', { cloudId: 'req_pending', status: 'PENDING' }),
    );
    await setDoc(
      doc(db, 'recovery_requests', 'req_approved'),
      validRecoveryRequestData('uid_alice', 'uid_bob', 'item_bob', {
        cloudId: 'req_approved',
        status: 'APPROVED',
        reporterConfirmedRecovery: false,
        requesterAcknowledgedRecovery: true,
      }),
    );
    await setDoc(
      doc(db, 'recovery_requests', 'req_completed'),
      validRecoveryRequestData('uid_alice', 'uid_bob', 'item_bob', {
        cloudId: 'req_completed',
        status: 'COMPLETED',
        reporterConfirmedRecovery: true,
        requesterAcknowledgedRecovery: true,
      }),
    );
  });

  const aliceDb = testEnv.authenticatedContext('uid_alice').firestore();
  const bobDb = testEnv.authenticatedContext('uid_bob').firestore();
  const malloryDb = testEnv.authenticatedContext('uid_mallory').firestore();

  const notif = (id, recipientId, relatedRequestCloudId, type) => ({
    cloudId: id,
    recipientId,
    relatedReportCloudId: 'item_bob',
    relatedRequestCloudId,
    type,
    title: `Invalid ${type}`,
    message: 'Should be rejected by rules',
    isUnread: true,
    createdAtEpochMillis: 1700000020000,
  });

  // Wrong actor
  await assertFails(setDoc(doc(bobDb, 'users', 'uid_alice', 'notifications', 'wrong_actor_new'), notif('wrong_actor_new', 'uid_alice', 'req_pending', 'NEW_RECOVERY_REQUEST')));
  await assertFails(setDoc(doc(aliceDb, 'users', 'uid_bob', 'notifications', 'wrong_actor_app'), notif('wrong_actor_app', 'uid_bob', 'req_approved', 'REQUEST_APPROVED')));
  await assertFails(setDoc(doc(bobDb, 'users', 'uid_alice', 'notifications', 'wrong_flag_handover'), notif('wrong_flag_handover', 'uid_alice', 'req_approved', 'HANDOVER_CONFIRMED')));

  // Status mismatch
  await assertFails(setDoc(doc(aliceDb, 'users', 'uid_bob', 'notifications', 'bad_status_new'), notif('bad_status_new', 'uid_bob', 'req_approved', 'NEW_RECOVERY_REQUEST')));
  await assertFails(setDoc(doc(bobDb, 'users', 'uid_alice', 'notifications', 'bad_status_app'), notif('bad_status_app', 'uid_alice', 'req_pending', 'REQUEST_APPROVED')));
  await assertFails(setDoc(doc(bobDb, 'users', 'uid_alice', 'notifications', 'bad_status_rej'), notif('bad_status_rej', 'uid_alice', 'req_pending', 'REQUEST_REJECTED')));
  await assertFails(setDoc(doc(bobDb, 'users', 'uid_alice', 'notifications', 'bad_status_handover'), notif('bad_status_handover', 'uid_alice', 'req_pending', 'HANDOVER_CONFIRMED')));
  await assertFails(setDoc(doc(aliceDb, 'users', 'uid_bob', 'notifications', 'bad_status_rec'), notif('bad_status_rec', 'uid_bob', 'req_approved', 'ITEM_RECOVERED')));

  // Unrelated user & missing recovery request
  await assertFails(setDoc(doc(malloryDb, 'users', 'uid_alice', 'notifications', 'unrelated_rec'), notif('unrelated_rec', 'uid_alice', 'req_completed', 'ITEM_RECOVERED')));
  await assertFails(setDoc(doc(aliceDb, 'users', 'uid_bob', 'notifications', 'missing_req'), notif('missing_req', 'uid_bob', 'nonexistent_req', 'NEW_RECOVERY_REQUEST')));
});
