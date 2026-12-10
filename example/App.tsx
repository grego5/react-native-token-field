import { Activity, useCallback, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaProvider, SafeAreaView } from 'react-native-safe-area-context';
import {
  TokenField,
  type Segment,
  type TokenFieldContentSize,
  type TokenFieldHandle,
  type TokenFieldRect,
  type TokenFieldReturnKeyType,
  type TokenFieldSubmitBehavior,
  type TokenFieldTextStyle,
  type TokenFieldTokenStyle,
} from 'react-native-token-field';
import { nextTokenId, TextTemplateEditor, toTemplateString, type TemplateField } from './TextTemplateEditor';

const FIELDS: readonly TemplateField[] = [
  { key: 'customer.name', label: 'Customer Name' },
  { key: 'order.number', label: 'Order #' },
  { key: 'visit.date', label: 'Visit Date' },
];

const DEFAULT_VALUE: Segment[] = [
  { type: 'text', text: 'Hi ' },
  { type: 'token', id: 'init-1', label: 'Customer Name', data: 'customer.name' },
  { type: 'text', text: ', your order ' },
  { type: 'token', id: 'init-2', label: 'Order #', data: 'order.number' },
  { type: 'text', text: ' is confirmed.' },
];

const FIXED_TWO_LINE_VALUE: Segment[] = [
  { type: 'text', text: 'Hello ' },
  { type: 'token', id: 'set-1', label: 'Customer Name', data: 'customer.name' },
  { type: 'text', text: ',\nOrder ' },
  { type: 'token', id: 'set-2', label: 'Order #', data: 'order.number' },
  { type: 'text', text: ' is scheduled for ' },
  { type: 'token', id: 'set-3', label: 'Visit Date', data: 'visit.date' },
  { type: 'text', text: '.' },
];

// Match the demo's light field backgrounds in either system appearance.
const FIELD_TEXT_STYLE: TokenFieldTextStyle = {
  color: '#111827',
  placeholderColor: '#475569',
};

const ALT_TEXT_STYLE: TokenFieldTextStyle = {
  ...FIELD_TEXT_STYLE,
  fontSize: 20,
  fontWeight: '600',
  lineHeight: 28,
};

const ALT_TOKEN_STYLE: TokenFieldTokenStyle = {
  textColor: '#7C2D12',
  backgroundColor: '#FFEDD5',
  selectedTextColor: '#FFFFFF',
  selectedBackgroundColor: '#C2410C',
  cornerRadius: 12,
  paddingHorizontal: 10,
};

function buildLargeDocument(): Segment[] {
  const segments: Segment[] = [];
  let tokenIndex = 1;
  for (let line = 1; line <= 200; line++) {
    const fieldA = FIELDS[(line - 1) % FIELDS.length]!;
    const linePrefix = `Line ${String(line).padStart(3, '0')}: This is a sample message template paragraph for performance measurement `;
    segments.push({ type: 'text', text: linePrefix });
    segments.push({
      type: 'token',
      id: `large-${tokenIndex++}`,
      label: fieldA.label,
      data: fieldA.key,
    });
    if (line % 2 === 0) {
      const fieldB = FIELDS[line % FIELDS.length]!;
      segments.push({ type: 'text', text: ' and follow-up ' });
      segments.push({
        type: 'token',
        id: `large-${tokenIndex++}`,
        label: fieldB.label,
        data: fieldB.key,
      });
    }
    segments.push({ type: 'text', text: line < 200 ? '.\n' : '.' });
  }
  return segments;
}

const SUBMIT_BEHAVIORS: readonly TokenFieldSubmitBehavior[] = ['newline', 'submit', 'blurAndSubmit'];
const RETURN_KEY_TYPES: readonly TokenFieldReturnKeyType[] = ['default', 'done', 'send'];

function formatRect(rect: TokenFieldRect | undefined): string {
  if (!rect) return 'no rect';
  return `${Math.round(rect.x)},${Math.round(rect.y)} ${Math.round(rect.width)}x${Math.round(rect.height)}`;
}

function ControlButton({
  label,
  active,
  onPress,
}: {
  label: string;
  active?: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable style={[styles.control, active && styles.controlActive]} onPress={onPress}>
      <Text style={[styles.controlText, active && styles.controlTextActive]}>{label}</Text>
    </Pressable>
  );
}

function ExampleScreen() {
  const editorRef = useRef<TokenFieldHandle | null>(null);
  const [mountNumber, setMountNumber] = useState(1);
  const [mounted, setMounted] = useState(true);
  const [activityHidden, setActivityHidden] = useState(false);
  const pendingRemountInsert = useRef<number | null>(null);

  const [preview, setPreview] = useState<Segment[]>(DEFAULT_VALUE);
  const [selectedTokenId, setSelectedTokenId] = useState<string | undefined>(undefined);
  const [editable, setEditable] = useState(true);
  const [altStyle, setAltStyle] = useState(false);
  const [listenersEnabled, setListenersEnabled] = useState(true);
  const [fixedHeight, setFixedHeight] = useState(false);
  const [scrollEnabled, setScrollEnabled] = useState(true);
  const [submitBehaviorIndex, setSubmitBehaviorIndex] = useState(0);
  const [returnKeyIndex, setReturnKeyIndex] = useState(0);
  const submitBehavior = SUBMIT_BEHAVIORS[submitBehaviorIndex]!;
  const returnKeyType = RETURN_KEY_TYPES[returnKeyIndex]!;

  const [readOnlyKey, setReadOnlyKey] = useState(1);
  const [readOnlyDefaultValue, setReadOnlyDefaultValue] = useState<Segment[]>(DEFAULT_VALUE);

  const [events, setEvents] = useState<string[]>([]);
  const logEvent = useCallback((line: string) => {
    setEvents((prev) => [line, ...prev].slice(0, 20));
  }, []);

  useLayoutEffect(() => {
    if (mounted && pendingRemountInsert.current === mountNumber) {
      pendingRemountInsert.current = null;
      editorRef.current?.insertToken({
        id: `remount-${mountNumber}`,
        label: `Remount ${mountNumber}`,
        data: 'remount',
      });
    }
  }, [mounted, mountNumber]);

  const firstToken = useMemo(
    () => preview.find((segment): segment is Extract<Segment, { type: 'token' }> => segment.type === 'token'),
    [preview],
  );

  const selectedLabel = useMemo(() => {
    if (selectedTokenId === undefined) return undefined;
    const match = preview.find(
      (segment): segment is Extract<Segment, { type: 'token' }> =>
        segment.type === 'token' && segment.id === selectedTokenId,
    );
    return match?.label;
  }, [preview, selectedTokenId]);

  const handleEditorChange = useCallback(
    (value: Segment[]) => {
      setPreview(value);
      logEvent(`[m${mountNumber}] onChange (${value.length} segments)`);
    },
    [logEvent, mountNumber],
  );

  const handleEditorTokenSelect = useCallback(
    (tokenId: string | undefined, rect?: TokenFieldRect) => {
      setSelectedTokenId(tokenId);
      logEvent(
        `[m${mountNumber}] onTokenSelect (${tokenId ?? 'none'}${tokenId ? ` @ ${formatRect(rect)}` : ''})`,
      );
    },
    [logEvent, mountNumber],
  );

  const handleEditorFocus = useCallback(() => {
    logEvent(`[m${mountNumber}] onFocus`);
  }, [logEvent, mountNumber]);

  const handleEditorBlur = useCallback(() => {
    logEvent(`[m${mountNumber}] onBlur`);
  }, [logEvent, mountNumber]);

  const handleEditorSubmitEditing = useCallback(() => {
    logEvent(`[m${mountNumber}] onSubmitEditing`);
  }, [logEvent, mountNumber]);

  const handleEditorContentSizeChange = useCallback(
    (size: TokenFieldContentSize) => {
      logEvent(`[m${mountNumber}] onContentSizeChange (${Math.round(size.width)}x${Math.round(size.height)})`);
    },
    [logEvent, mountNumber],
  );

  const editorStyle = useMemo(
    () => (fixedHeight ? styles.fixedHeight : styles.autoHeight),
    [fixedHeight],
  );

  return (
    <SafeAreaView style={styles.safeArea}>
      <ScrollView contentContainerStyle={styles.scrollContent} keyboardShouldPersistTaps="handled">
        <Text style={styles.title}>React Native Token Field</Text>

        <View style={styles.section}>
          <Text style={styles.sectionTitle}>Editor (mount #{mountNumber})</Text>
          {mounted ? (
            <Activity mode={activityHidden ? 'hidden' : 'visible'}>
              <TextTemplateEditor
                key={mountNumber}
                ref={editorRef}
                fields={FIELDS}
                defaultValue={DEFAULT_VALUE}
                placeholder="Write a message template..."
                editable={editable}
                scrollEnabled={scrollEnabled}
                submitBehavior={submitBehavior}
                returnKeyType={returnKeyType}
                allowFontScaling={!altStyle}
                cursorColor={altStyle ? '#C2410C' : undefined}
                selectionColor={altStyle ? '#FDBA74' : undefined}
                textStyle={altStyle ? ALT_TEXT_STYLE : FIELD_TEXT_STYLE}
                tokenStyle={altStyle ? ALT_TOKEN_STYLE : undefined}
                style={editorStyle}
                selectedLabel={selectedLabel}
                onChange={listenersEnabled ? handleEditorChange : undefined}
                onTokenSelect={handleEditorTokenSelect}
                onFocus={handleEditorFocus}
                onBlur={handleEditorBlur}
                onSubmitEditing={handleEditorSubmitEditing}
                onContentSizeChange={listenersEnabled ? handleEditorContentSizeChange : undefined}
              />
            </Activity>
          ) : (
            <View style={styles.unmountedBox}>
              <Text style={styles.unmountedText}>Editor is unmounted.</Text>
            </View>
          )}
        </View>

        <View style={styles.section}>
          <Text style={styles.sectionTitle}>Test controls</Text>
          <View style={styles.controlsGrid}>
            <ControlButton
              label="Set value"
              onPress={() => {
                editorRef.current?.setValue(FIXED_TWO_LINE_VALUE);
                setReadOnlyDefaultValue(FIXED_TWO_LINE_VALUE);
                setReadOnlyKey((k) => k + 1);
              }}
            />
            <ControlButton
              label="Clear"
              onPress={() => {
                editorRef.current?.setValue([]);
              }}
            />
            <ControlButton
              label="Select first token"
              onPress={() => {
                if (firstToken) {
                  editorRef.current?.selectToken(firstToken.id);
                }
              }}
            />
            <ControlButton label="Focus" onPress={() => editorRef.current?.focus()} />
            <ControlButton label="Blur" onPress={() => editorRef.current?.blur()} />
            <ControlButton
              label="Get value"
              onPress={() => {
                void editorRef.current?.getValue().then(
                  (value) => logEvent(`[m${mountNumber}] getValue (${value.length} segments)`),
                  (err) => logEvent(`[m${mountNumber}] getValue error: ${String(err)}`),
                );
              }}
            />
            <ControlButton
              label="Measure first token"
              onPress={() => {
                if (!firstToken) return;
                void editorRef.current?.measureToken(firstToken.id).then(
                  (rect) => logEvent(`[m${mountNumber}] measureToken (${firstToken.id}: ${formatRect(rect)})`),
                  (err) => logEvent(`[m${mountNumber}] measureToken error: ${String(err)}`),
                );
              }}
            />
            <ControlButton
              label={`Scroll: ${scrollEnabled ? 'On' : 'Off'}`}
              active={!scrollEnabled}
              onPress={() => setScrollEnabled((prev) => !prev)}
            />
            <ControlButton
              label={`Submit: ${submitBehavior}`}
              active={submitBehavior !== 'newline'}
              onPress={() => setSubmitBehaviorIndex((i) => (i + 1) % SUBMIT_BEHAVIORS.length)}
            />
            <ControlButton
              label={`Return: ${returnKeyType}`}
              active={returnKeyType !== 'default'}
              onPress={() => setReturnKeyIndex((i) => (i + 1) % RETURN_KEY_TYPES.length)}
            />
            <ControlButton
              label={`Editable: ${editable ? 'On' : 'Off'}`}
              active={editable}
              onPress={() => setEditable((prev) => !prev)}
            />
            <ControlButton
              label={`Alt style: ${altStyle ? 'On' : 'Off'}`}
              active={altStyle}
              onPress={() => setAltStyle((prev) => !prev)}
            />
            <ControlButton
              label="Insert duplicate ID"
              onPress={() => {
                const duplicateId = firstToken?.id ?? 'init-1';
                editorRef.current?.insertToken({
                  id: duplicateId,
                  label: 'Duplicate',
                  data: 'duplicate',
                });
              }}
            />
            <ControlButton
              label="Remove and reinsert"
              onPress={() => {
                const target = firstToken ?? { id: 'init-1', label: 'Customer Name', data: 'customer.name' };
                editorRef.current?.removeToken(target.id);
                editorRef.current?.insertToken({
                  id: target.id,
                  label: target.label,
                  data: target.data,
                });
              }}
            />
            {mounted ? (
              <ControlButton
                label="Unmount after command"
                onPress={() => {
                  editorRef.current?.insertToken({
                    id: nextTokenId(),
                    label: 'Before Unmount',
                    data: 'unmount',
                  });
                  setMounted(false);
                }}
              />
            ) : (
              <ControlButton
                label="Mount"
                active
                onPress={() => {
                  setSelectedTokenId(undefined);
                  setPreview(DEFAULT_VALUE);
                  setMountNumber((n) => n + 1);
                  setMounted(true);
                }}
              />
            )}
            <ControlButton
              label="Remount and insert"
              onPress={() => {
                const nextMount = mountNumber + 1;
                pendingRemountInsert.current = nextMount;
                setSelectedTokenId(undefined);
                setPreview(DEFAULT_VALUE);
                setMountNumber(nextMount);
                setMounted(true);
              }}
            />
            <ControlButton
              label={`Activity: ${activityHidden ? 'Hidden' : 'Visible'}`}
              active={activityHidden}
              onPress={() => setActivityHidden((prev) => !prev)}
            />
            <ControlButton
              label={`Listeners: ${listenersEnabled ? 'On' : 'Off'}`}
              active={listenersEnabled}
              onPress={() => setListenersEnabled((prev) => !prev)}
            />
            <ControlButton
              label={`Fixed height: ${fixedHeight ? 'On' : 'Off'}`}
              active={fixedHeight}
              onPress={() => setFixedHeight((prev) => !prev)}
            />
            <ControlButton
              label="Large document"
              onPress={() => {
                editorRef.current?.setValue(buildLargeDocument());
              }}
            />
          </View>
        </View>

        <View style={styles.section}>
          <Text style={styles.sectionTitle}>Read-only TokenField</Text>
          <TokenField
            key={readOnlyKey}
            defaultValue={readOnlyDefaultValue}
            editable={false}
            textStyle={FIELD_TEXT_STYLE}
            style={styles.readOnlyField}
            onTokenSelect={(tokenId) => logEvent(`[ro] onTokenSelect (${tokenId ?? 'none'})`)}
          />
        </View>

        <View style={styles.section}>
          <Text style={styles.sectionTitle}>Template preview</Text>
          <View style={styles.codeBox}>
            <Text style={styles.codeText}>{toTemplateString(preview) || '(empty)'}</Text>
          </View>
          <Text style={styles.sectionSubTitle}>Segments JSON</Text>
          <View style={styles.codeBox}>
            <Text style={styles.codeText}>{JSON.stringify(preview, null, 2)}</Text>
          </View>
        </View>

        <View style={styles.section}>
          <Text style={styles.sectionTitle}>Events log (last 20)</Text>
          <View style={styles.codeBox}>
            {events.length === 0 ? (
              <Text style={styles.codeText}>(no events yet)</Text>
            ) : (
              events.map((line, index) => (
                <Text key={`${index}-${line}`} style={styles.codeText}>
                  {line}
                </Text>
              ))
            )}
          </View>
        </View>
      </ScrollView>
    </SafeAreaView>
  );
}

export default function App() {
  return (
    <SafeAreaProvider>
      <ExampleScreen />
    </SafeAreaProvider>
  );
}

const styles = StyleSheet.create({
  safeArea: {
    flex: 1,
    backgroundColor: '#F8FAFC',
  },
  scrollContent: {
    padding: 16,
    gap: 16,
  },
  title: {
    fontSize: 22,
    fontWeight: '700',
    color: '#0F172A',
  },
  section: {
    gap: 8,
  },
  sectionTitle: {
    fontSize: 15,
    fontWeight: '600',
    color: '#334155',
  },
  sectionSubTitle: {
    fontSize: 13,
    fontWeight: '600',
    color: '#475569',
    marginTop: 4,
  },
  autoHeight: {
    minHeight: 44,
    maxHeight: 160,
  },
  fixedHeight: {
    height: 120,
  },
  readOnlyField: {
    minHeight: 44,
    maxHeight: 140,
    borderWidth: 1,
    borderColor: '#CBD5E1',
    borderRadius: 8,
    paddingHorizontal: 10,
    paddingVertical: 8,
    backgroundColor: '#F1F5F9',
  },
  unmountedBox: {
    padding: 16,
    borderRadius: 8,
    borderWidth: 1,
    borderStyle: 'dashed',
    borderColor: '#94A3B8',
    backgroundColor: '#F1F5F9',
  },
  unmountedText: {
    fontSize: 14,
    color: '#475569',
  },
  controlsGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
  },
  control: {
    paddingHorizontal: 10,
    paddingVertical: 7,
    borderRadius: 6,
    backgroundColor: '#FFFFFF',
    borderWidth: 1,
    borderColor: '#CBD5E1',
  },
  controlActive: {
    backgroundColor: '#1D4ED8',
    borderColor: '#1D4ED8',
  },
  controlText: {
    fontSize: 13,
    color: '#0F172A',
    fontWeight: '500',
  },
  controlTextActive: {
    color: '#FFFFFF',
  },
  codeBox: {
    padding: 10,
    borderRadius: 8,
    backgroundColor: '#0F172A',
    gap: 2,
  },
  codeText: {
    fontSize: 12,
    color: '#E2E8F0',
    fontFamily: 'monospace',
  },
});
