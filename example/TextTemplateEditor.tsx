import { useCallback, useMemo, useRef, useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import {
  TokenField,
  type Segment,
  type TokenFieldHandle,
  type TokenFieldProps,
  type TokenFieldRect,
} from 'react-native-token-field';

export interface TemplateField {
  key: string;
  label: string;
}

export interface TextTemplateEditorProps extends TokenFieldProps {
  fields: readonly TemplateField[];
  selectedLabel?: string;
}

let tokenCounter = 1;

export function nextTokenId(): string {
  return `t${tokenCounter++}`;
}

export function toTemplateString(value: readonly Segment[]): string {
  let out = '';
  for (const segment of value) {
    out += segment.type === 'text' ? segment.text : `{{${segment.data ?? ''}}}`;
  }
  return out;
}

export function TextTemplateEditor({
  fields,
  style,
  selectedLabel,
  onTokenSelect,
  ref,
  ...tokenFieldProps
}: TextTemplateEditorProps) {
  const localRef = useRef<TokenFieldHandle | null>(null);
  const [selectedTokenId, setSelectedTokenId] = useState<string | undefined>(undefined);

  const setMergedRef = useCallback(
    (instance: TokenFieldHandle | null) => {
      localRef.current = instance;
      if (typeof ref === 'function') {
        ref(instance);
      } else if (ref && typeof ref === 'object') {
        ref.current = instance;
      }
    },
    [ref],
  );

  const handleTokenSelect = useCallback(
    (tokenId: string | undefined, rect?: TokenFieldRect) => {
      setSelectedTokenId(tokenId);
      onTokenSelect?.(tokenId, rect);
    },
    [onTokenSelect],
  );

  const fieldStyle = useMemo(() => [styles.field, style], [style]);

  return (
    <View style={styles.container}>
      <TokenField
        {...tokenFieldProps}
        ref={setMergedRef}
        style={fieldStyle}
        onTokenSelect={handleTokenSelect}
      />

      {selectedTokenId === undefined ? (
        <View style={styles.toolbar}>
          {fields.map((field) => (
            <Pressable
              key={field.key}
              style={styles.button}
              onPress={() =>
                localRef.current?.insertToken({
                  id: nextTokenId(),
                  label: field.label,
                  data: field.key,
                })
              }
            >
              <Text style={styles.buttonText}>+ {field.label}</Text>
            </Pressable>
          ))}
        </View>
      ) : (
        <View style={styles.toolbar}>
          <Text style={styles.selectedLabel}>
            Selected: {selectedLabel ?? selectedTokenId}
          </Text>
          {fields.map((field) => (
            <Pressable
              key={field.key}
              style={styles.button}
              onPress={() =>
                localRef.current?.updateToken({
                  id: selectedTokenId,
                  label: field.label,
                  data: field.key,
                })
              }
            >
              <Text style={styles.buttonText}>{field.label}</Text>
            </Pressable>
          ))}
          <Pressable
            style={[styles.button, styles.removeButton]}
            onPress={() => localRef.current?.removeToken(selectedTokenId)}
          >
            <Text style={styles.removeText}>Remove</Text>
          </Pressable>
          <Pressable
            style={[styles.button, styles.doneButton]}
            onPress={() => localRef.current?.clearTokenSelection()}
          >
            <Text style={styles.buttonText}>Done</Text>
          </Pressable>
        </View>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    gap: 8,
  },
  field: {
    borderWidth: 1,
    borderColor: '#CBD5E1',
    borderRadius: 8,
    paddingHorizontal: 10,
    paddingVertical: 8,
    backgroundColor: '#FFFFFF',
  },
  toolbar: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: 6,
  },
  selectedLabel: {
    fontSize: 13,
    fontWeight: '600',
    color: '#1E293B',
    marginRight: 4,
  },
  button: {
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 6,
    backgroundColor: '#EFF6FF',
    borderWidth: 1,
    borderColor: '#BFDBFE',
  },
  buttonText: {
    fontSize: 13,
    color: '#1D4ED8',
    fontWeight: '500',
  },
  removeButton: {
    backgroundColor: '#FEF2F2',
    borderColor: '#FECACA',
  },
  removeText: {
    fontSize: 13,
    color: '#DC2626',
    fontWeight: '500',
  },
  doneButton: {
    backgroundColor: '#F1F5F9',
    borderColor: '#CBD5E1',
  },
});
