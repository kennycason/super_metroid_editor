import assert from 'node:assert/strict';
import test from 'node:test';
import { resolvePatchOptions } from '../src/patchOptions.ts';

const options = [{ id: 'fanfares' }, { id: 'bombs' }, { id: 'fast_doors' }];
const metadata = [
  { id: 'fanfares', headlessSupported: true, supportsPatchOnly: false },
  { id: 'bombs', headlessSupported: false },
];

test('keep unavailable saved selections visible and block generation until cleared', () => {
  const enabled = { bombs: true, fast_doors: true };
  assert.deepEqual(resolvePatchOptions(options, enabled, metadata), {
    available: options.slice(0, 1),
    visible: options,
    unsupported: options.slice(1),
  });
  assert.deepEqual(resolvePatchOptions(options, {}, metadata).visible, options.slice(0, 1));
});

test('before metadata loads keep the curated controls and request intact', () => {
  assert.deepEqual(resolvePatchOptions(options, { fanfares: true }), {
    available: options, visible: options, unsupported: [],
  });
});
