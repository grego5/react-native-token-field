import type { TokenFieldSegment, TokenFieldToken } from './TokenField.nitro';

export interface Token {
  /** Unique within one field. */
  id: string;
  /** Text drawn inside the pill. */
  label: string;
  /** Opaque app data, preserved through edits, copy, and paste. */
  data?: string;
}

export type Segment = { type: 'text'; text: string } | ({ type: 'token' } & Token);

export function validateToken(token: Token): TokenFieldToken {
  if (typeof token.id !== 'string' || token.id.length === 0) {
    throw new Error('Token id must be a nonempty string');
  }
  if (typeof token.label !== 'string' || token.label.length === 0) {
    throw new Error('Token label must be a nonempty string');
  }
  const out: TokenFieldToken = {
    id: token.id,
    label: token.label,
  };
  if (token.data !== undefined) {
    out.data = token.data;
  }
  return out;
}

export function toNativeSegments(value: readonly Segment[]): TokenFieldSegment[] {
  const seenIds = new Set<string>();
  const out: TokenFieldSegment[] = [];

  for (const segment of value) {
    if (segment.type === 'text') {
      if (segment.text.includes('\uFFFC')) {
        throw new Error('Text segments cannot contain U+FFFC');
      }
      if (segment.text.length === 0) {
        continue;
      }
      const prev = out[out.length - 1];
      if (prev !== undefined && prev.text !== undefined) {
        prev.text += segment.text;
      } else {
        out.push({ text: segment.text });
      }
    } else {
      const token = validateToken(segment);
      if (seenIds.has(token.id)) {
        throw new Error(`Duplicate token id: ${token.id}`);
      }
      seenIds.add(token.id);
      out.push({ token });
    }
  }

  return out;
}

export function fromNativeSegments(value: readonly TokenFieldSegment[]): Segment[] {
  return value.map((segment) => {
    const hasText = segment.text !== undefined;
    const hasToken = segment.token !== undefined;
    if (hasText === hasToken) {
      throw new Error('Invalid native segment');
    }
    if (hasText) {
      return { type: 'text', text: segment.text! };
    }
    const token = segment.token!;
    const out: Segment = {
      type: 'token',
      id: token.id,
      label: token.label,
    };
    if (token.data !== undefined) {
      out.data = token.data;
    }
    return out;
  });
}
