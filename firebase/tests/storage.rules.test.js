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
  ref,
  uploadBytes,
  getBytes,
  deleteObject,
} = require('firebase/storage');

const PROJECT_ID = 'demo-findit';
const STORAGE_RULES_PATH = path.resolve(__dirname, '..', 'storage.rules');

let testEnv;

test.before(async () => {
  const rawHost = process.env.FIREBASE_STORAGE_EMULATOR_HOST || '127.0.0.1:9199';
  const [host, portStr] = rawHost.split(':');
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    storage: {
      rules: fs.readFileSync(STORAGE_RULES_PATH, 'utf8'),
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
  await testEnv.clearStorage();
});

test('Storage [ALLOWED] 1: Owner uploads JPEG image to report_images/{ownerId}/{file}', async () => {
  const aliceStorage = testEnv.authenticatedContext('uid_alice').storage();
  const imageRef = ref(aliceStorage, 'report_images/uid_alice/report_1.jpg');
  const smallJpeg = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10]);
  await assertSucceeds(uploadBytes(imageRef, smallJpeg, { contentType: 'image/jpeg' }));
});

test('Storage [ALLOWED] 2: Owner and signed-in user read report image', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await uploadBytes(ref(ctx.storage(), 'report_images/uid_alice/report_1.jpg'), new Uint8Array([1, 2, 3, 4]), {
      contentType: 'image/jpeg',
    });
  });
  const aliceStorage = testEnv.authenticatedContext('uid_alice').storage();
  const bobStorage = testEnv.authenticatedContext('uid_bob').storage();
  const ownerBytes = await assertSucceeds(getBytes(ref(aliceStorage, 'report_images/uid_alice/report_1.jpg')));
  const bobBytes = await assertSucceeds(getBytes(ref(bobStorage, 'report_images/uid_alice/report_1.jpg')));
  assert.equal(ownerBytes.byteLength, 4);
  assert.equal(bobBytes.byteLength, 4);
});

test('Storage [ALLOWED] 3: Owner updates and deletes their own image', async () => {
  const aliceStorage = testEnv.authenticatedContext('uid_alice').storage();
  const imageRef = ref(aliceStorage, 'report_images/uid_alice/report_1.jpg');
  await assertSucceeds(uploadBytes(imageRef, new Uint8Array([1, 2, 3]), { contentType: 'image/jpeg' }));
  await assertSucceeds(uploadBytes(imageRef, new Uint8Array([4, 5, 6, 7]), { contentType: 'image/jpeg' }));
  await assertSucceeds(deleteObject(imageRef));
});

test('Storage [DENIED] 4: User uploads to another user image path', async () => {
  const malloryStorage = testEnv.authenticatedContext('uid_mallory').storage();
  await assertFails(
    uploadBytes(ref(malloryStorage, 'report_images/uid_alice/evil.jpg'), new Uint8Array([1, 2, 3]), {
      contentType: 'image/jpeg',
    }),
  );
});

test('Storage [DENIED] 5: User overwrites another user image', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await uploadBytes(ref(ctx.storage(), 'report_images/uid_alice/existing.jpg'), new Uint8Array([1, 2, 3]), {
      contentType: 'image/jpeg',
    });
  });
  const malloryStorage = testEnv.authenticatedContext('uid_mallory').storage();
  await assertFails(
    uploadBytes(ref(malloryStorage, 'report_images/uid_alice/existing.jpg'), new Uint8Array([9, 9, 9]), {
      contentType: 'image/jpeg',
    }),
  );
});

test('Storage [DENIED] 6: User deletes another user image', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await uploadBytes(ref(ctx.storage(), 'report_images/uid_alice/existing.jpg'), new Uint8Array([1, 2, 3]), {
      contentType: 'image/jpeg',
    });
  });
  const malloryStorage = testEnv.authenticatedContext('uid_mallory').storage();
  await assertFails(deleteObject(ref(malloryStorage, 'report_images/uid_alice/existing.jpg')));
});

test('Storage [DENIED] 7: Unauthenticated upload, read, and deletion', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await uploadBytes(ref(ctx.storage(), 'report_images/uid_alice/existing.jpg'), new Uint8Array([1, 2, 3]), {
      contentType: 'image/jpeg',
    });
  });
  const anonStorage = testEnv.unauthenticatedContext().storage();
  await assertFails(getBytes(ref(anonStorage, 'report_images/uid_alice/existing.jpg')));
  await assertFails(
    uploadBytes(ref(anonStorage, 'report_images/uid_anon/anon.jpg'), new Uint8Array([1, 2, 3]), {
      contentType: 'image/jpeg',
    }),
  );
  await assertFails(deleteObject(ref(anonStorage, 'report_images/uid_alice/existing.jpg')));
});

test('Storage [DENIED] 8: Oversized upload exceeding 5 MB limit', async () => {
  const aliceStorage = testEnv.authenticatedContext('uid_alice').storage();
  const oversized = new Uint8Array(5 * 1024 * 1024 + 10);
  await assertFails(
    uploadBytes(ref(aliceStorage, 'report_images/uid_alice/huge.jpg'), oversized, {
      contentType: 'image/jpeg',
    }),
  );
});

test('Storage [DENIED] 9: Invalid content types (SVG, plain text, PDF)', async () => {
  const aliceStorage = testEnv.authenticatedContext('uid_alice').storage();
  await assertFails(
    uploadBytes(ref(aliceStorage, 'report_images/uid_alice/xss.svg'), new Uint8Array([60, 115, 118, 103, 62]), {
      contentType: 'image/svg+xml',
    }),
  );
  await assertFails(
    uploadBytes(ref(aliceStorage, 'report_images/uid_alice/notes.txt'), new Uint8Array([65, 66]), {
      contentType: 'text/plain',
    }),
  );
  await assertFails(
    uploadBytes(ref(aliceStorage, 'report_images/uid_alice/doc.pdf'), new Uint8Array([37, 80, 68, 70]), {
      contentType: 'application/pdf',
    }),
  );
});

test('Storage [DENIED] 10: Upload to path outside report_images/{ownerId}/{file}', async () => {
  const aliceStorage = testEnv.authenticatedContext('uid_alice').storage();
  const sample = new Uint8Array([0xff, 0xd8, 0xff, 0xe0]);
  await assertFails(uploadBytes(ref(aliceStorage, 'public_uploads/uid_alice/photo.jpg'), sample, { contentType: 'image/jpeg' }));
  await assertFails(uploadBytes(ref(aliceStorage, 'report_images/uid_alice/nested/photo.jpg'), sample, { contentType: 'image/jpeg' }));
});
