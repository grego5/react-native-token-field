import assert from 'node:assert/strict';
import { fromNativeSegments, toNativeSegments, validateToken, type Segment } from '../../src/segments.ts';

// 1. Merges adjacent text, drops empty text, and maps tokens.
{
  const input: Segment[] = [
    { type: 'text', text: 'a' },
    { type: 'text', text: 'b' },
    { type: 'text', text: '' },
    { type: 'token', id: 't1', label: 'L' },
  ];
  const native = toNativeSegments(input);
  assert.deepEqual(native, [
    { text: 'ab' },
    { token: { id: 't1', label: 'L' } },
  ]);
}

// 2. Token data is preserved when defined and omitted as a key when undefined.
{
  const withData = validateToken({ id: 't1', label: 'One', data: '{"key":"name"}' });
  assert.deepEqual(withData, { id: 't1', label: 'One', data: '{"key":"name"}' });
  assert.equal('data' in withData, true);

  const withoutData = validateToken({ id: 't2', label: 'Two' });
  assert.deepEqual(withoutData, { id: 't2', label: 'Two' });
  assert.equal('data' in withoutData, false);

  const withUndefinedData = validateToken({ id: 't3', label: 'Three', data: undefined });
  assert.equal('data' in withUndefinedData, false);

  const mapped = fromNativeSegments([
    { token: { id: 't1', label: 'One', data: 'payload' } },
    { token: { id: 't2', label: 'Two' } },
  ]);
  assert.deepEqual(mapped, [
    { type: 'token', id: 't1', label: 'One', data: 'payload' },
    { type: 'token', id: 't2', label: 'Two' },
  ]);
  assert.equal('data' in mapped[0]!, true);
  assert.equal('data' in mapped[1]!, false);
}

// 3. Duplicate IDs throw; exact UTF-16 code-unit comparison keeps U+00E9 and e+U+0301 distinct.
{
  assert.throws(
    () =>
      toNativeSegments([
        { type: 'token', id: 't1', label: 'First' },
        { type: 'token', id: 't1', label: 'Second' },
      ]),
    { message: 'Duplicate token id: t1' },
  );

  const distinct = toNativeSegments([
    { type: 'token', id: '\u00E9', label: 'Precomposed' },
    { type: 'token', id: 'e\u0301', label: 'Decomposed' },
  ]);
  assert.equal(distinct.length, 2);
  assert.equal(distinct[0]?.token?.id, '\u00E9');
  assert.equal(distinct[1]?.token?.id, 'e\u0301');
}

// 4. Text containing U+FFFC throws.
{
  assert.throws(
    () => toNativeSegments([{ type: 'text', text: 'hello\uFFFCworld' }]),
    { message: 'Text segments cannot contain U+FFFC' },
  );
}

// 5. Empty id or label throws the documented messages.
{
  assert.throws(
    () => validateToken({ id: '', label: 'L' }),
    { message: 'Token id must be a nonempty string' },
  );
  assert.throws(
    () => validateToken({ id: 't1', label: '' }),
    { message: 'Token label must be a nonempty string' },
  );
}

// 6. fromNativeSegments round-trips case 1 and rejects invalid native segments.
{
  const native = toNativeSegments([
    { type: 'text', text: 'a' },
    { type: 'text', text: 'b' },
    { type: 'text', text: '' },
    { type: 'token', id: 't1', label: 'L' },
  ]);
  assert.deepEqual(fromNativeSegments(native), [
    { type: 'text', text: 'ab' },
    { type: 'token', id: 't1', label: 'L' },
  ]);

  assert.throws(
    () => fromNativeSegments([{}]),
    { message: 'Invalid native segment' },
  );
  assert.throws(
    () => fromNativeSegments([{ text: 'a', token: { id: 't1', label: 'L' } }]),
    { message: 'Invalid native segment' },
  );
}

console.log('segments: all cases passed');
