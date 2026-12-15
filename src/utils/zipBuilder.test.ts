import test from 'node:test';
import assert from 'node:assert/strict';
import { buildZipArchive, crc32 } from './zipBuilder';

test('crc32 produces standard IEEE CRC-32 checksum', () => {
  const bytes = new TextEncoder().encode('123456789');
  assert.equal(crc32(bytes), 0xcbf43926);
});

test('buildZipArchive generates valid ZIP local headers and EOCD signature', () => {
  const zip = buildZipArchive([
    { path: 'android/settings.gradle.kts', content: 'rootProject.name = "TikCacheKeeper"' },
    { path: 'android/README.md', content: '# TikCacheKeeper' },
  ]);

  const view = new DataView(zip.buffer);
  // Starts with PK\x03\x04 local file header signature
  assert.equal(view.getUint32(0, true), 0x04034b50);
  // Ends with PK\x05\x06 EOCD signature (22 bytes from end)
  assert.equal(view.getUint32(zip.length - 22, true), 0x06054b50);
  // Total entries in EOCD = 2
  assert.equal(view.getUint16(zip.length - 12, true), 2);
});
